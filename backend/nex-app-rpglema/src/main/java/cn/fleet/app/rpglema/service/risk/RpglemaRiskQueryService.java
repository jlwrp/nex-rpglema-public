package cn.fleet.app.rpglema.service.risk;

import cn.fleet.app.rpglema.controller.admin.risk.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.dataobject.risk.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.risk.*;
import cn.fleet.app.rpglema.dal.mysql.rule.RpglemaBusinessRuleDecisionMapper;
import cn.fleet.app.rpglema.enums.analysis.RpglemaAnalysisTaskStatus;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.pojo.PageResult;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
public class RpglemaRiskQueryService {
    private static final Set<String> USABLE = Set.of(RpglemaAnalysisTaskStatus.SUCCESS, RpglemaAnalysisTaskStatus.PARTIAL);
    private static final Set<String> CATEGORIES = Set.of("PARSE_COMPLETENESS","DEPENDENCY","DYNAMIC","DATA","LINEAGE","RULE","MIGRATION","TEST");
    private static final Set<String> LEVELS = Set.of("CRITICAL","HIGH","MEDIUM","LOW");
    private static final Set<String> STATUSES = Set.of("PENDING","CONFIRMED","IGNORED","RESOLVED");
    @Resource private RpglemaProjectService projectService;
    @Resource private RpglemaProjectMapper projectMapper;
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaRiskProjectionManifestMapper manifestMapper;
    @Resource private RpglemaRiskCandidateMapper candidateMapper;
    @Resource private RpglemaRiskDecisionMapper decisionMapper;
    @Resource private RpglemaBusinessRuleDecisionMapper ruleDecisionMapper;

    public RpglemaRiskSummaryRespVO summary(Long projectId, Long taskId, Long userId) {
        projectService.getProject(projectId, userId); RpglemaAnalysisTaskDO task = task(projectId, taskId);
        RpglemaRiskSummaryRespVO result = new RpglemaRiskSummaryRespVO(); result.setTaskId(taskId); result.setTaskStatus(task.getTaskStatus());
        if (!USABLE.contains(task.getTaskStatus())) { result.setState("TASK_NOT_USABLE"); return result; }
        RpglemaRiskProjectionManifestDO manifest = manifestMapper.selectByTaskId(taskId);
        if (manifest == null) { result.setState("NOT_PUBLISHED"); return result; }
        if (!Set.of("RISK-1", "RISK-2").contains(manifest.getProjectionVersion())) { result.setState("UNSUPPORTED_VERSION"); return result; }
        List<RpglemaRiskCandidateDO> candidates = candidateMapper.selectListByTaskId(taskId);
        Map<Long, RpglemaRiskDecisionDO> decisions = effectiveDecisions(taskId, candidates);
        result.setState("AVAILABLE"); result.setProjectionVersion(manifest.getProjectionVersion()); result.setRiskCount(candidates.size());
        result.setRiskScore(RpglemaRiskScoreCalculator.calculate(candidates, new ArrayList<>(decisions.values()))); result.setRiskDigest(manifest.getRiskDigest());
        result.setCriticalCount(countLevel(candidates, decisions, "CRITICAL")); result.setHighCount(countLevel(candidates, decisions, "HIGH"));
        result.setMediumCount(countLevel(candidates, decisions, "MEDIUM")); result.setLowCount(countLevel(candidates, decisions, "LOW"));
        result.setPendingCount((int) candidates.stream().filter(item -> !decisions.containsKey(item.getId())).count());
        result.setConfirmedCount(countStatus(decisions, "CONFIRMED")); result.setIgnoredCount(countStatus(decisions, "IGNORED"));
        result.setResolvedCount(countStatus(decisions, "RESOLVED")); return result;
    }

    public PageResult<RpglemaRiskRespVO> page(Long projectId, RpglemaRiskPageReqVO request, Long userId) {
        normalize(request); validate(request); requirePublished(projectId, request.getTaskId(), userId);
        List<RpglemaRiskCandidateDO> all = candidateMapper.selectListByTaskId(request.getTaskId());
        Map<Long, RpglemaRiskDecisionDO> allDecisions = effectiveDecisions(request.getTaskId(), all);
        Collection<Long> ids = null;
        if (request.getDecisionStatus() != null) ids = all.stream().filter(item -> request.getDecisionStatus().equals(status(allDecisions.get(item.getId()))))
                .map(RpglemaRiskCandidateDO::getId).toList();
        PageResult<RpglemaRiskCandidateDO> page = candidateMapper.selectPageByTask(projectId, request, ids);
        return new PageResult<>(page.getList().stream().map(item -> response(item, allDecisions.get(item.getId()))).toList(), page.getTotal());
    }

    public RpglemaRiskDetailRespVO detail(Long projectId, Long taskId, Long candidateId, Long userId) {
        requirePublished(projectId, taskId, userId); RpglemaRiskCandidateDO item = candidateMapper.selectByTaskAndId(taskId, candidateId);
        if (item == null || !projectId.equals(item.getProjectId())) throw exception(RISK_CANDIDATE_NOT_EXISTS);
        RpglemaRiskDetailRespVO result = new RpglemaRiskDetailRespVO(); copy(item,
                effectiveDecisions(taskId, List.of(item)).get(candidateId), result);
        result.setProjectId(projectId); result.setStatementText(item.getStatementText()); return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public BigDecimal handle(Long projectId, Long taskId, Long candidateId, RpglemaRiskDecisionReqVO request, Long userId) {
        requireOwner(projectId, userId); validateDecision(request); requirePublished(projectId, taskId, userId);
        RpglemaRiskCandidateDO candidate = candidateMapper.selectByTaskAndId(taskId, candidateId);
        if (candidate == null || !projectId.equals(candidate.getProjectId())) throw exception(RISK_CANDIDATE_NOT_EXISTS);
        RpglemaRiskDecisionDO decision = decisionMapper.selectByCandidateId(candidateId);
        if (decision == null) { decision = new RpglemaRiskDecisionDO(); decision.setProjectId(projectId); decision.setTaskId(taskId);
            decision.setCandidateId(candidateId); apply(decision, request, userId); decisionMapper.insert(decision); }
        else { apply(decision, request, userId); decisionMapper.updateById(decision); }
        return refreshScore(projectId, taskId);
    }

    @Transactional(rollbackFor = Exception.class)
    public BigDecimal recalculate(Long projectId, Long taskId, Long userId) {
        requireOwner(projectId, userId); requirePublished(projectId, taskId, userId); return refreshScore(projectId, taskId);
    }
    private BigDecimal refreshScore(Long projectId, Long taskId) {
        List<RpglemaRiskCandidateDO> candidates = candidateMapper.selectListByTaskId(taskId);
        BigDecimal score = RpglemaRiskScoreCalculator.calculate(candidates,
                new ArrayList<>(effectiveDecisions(taskId, candidates).values()));
        RpglemaRiskProjectionManifestDO manifest = manifestMapper.selectByTaskId(taskId); manifest.setRiskScore(score); manifestMapper.updateById(manifest);
        RpglemaProjectDO current = projectMapper.selectById(projectId);
        if (current != null && taskId.equals(current.getLatestTaskId())) { RpglemaProjectDO update = new RpglemaProjectDO(); update.setId(projectId);
            update.setRiskScore(score); projectMapper.updateById(update); }
        return score;
    }
    private void requireOwner(Long projectId, Long userId) { if (!projectService.isProjectOwnerOrAdmin(projectId, userId)) throw exception(PROJECT_ACCESS_DENIED); }
    private RpglemaRiskProjectionManifestDO requirePublished(Long projectId, Long taskId, Long userId) {
        projectService.getProject(projectId, userId); RpglemaAnalysisTaskDO task = task(projectId, taskId);
        if (!USABLE.contains(task.getTaskStatus())) throw exception(RISK_RESULT_UNAVAILABLE);
        RpglemaRiskProjectionManifestDO manifest = manifestMapper.selectByTaskId(taskId);
        if (manifest == null || !Set.of("RISK-1", "RISK-2").contains(manifest.getProjectionVersion())) throw exception(RISK_RESULT_UNAVAILABLE);
        return manifest;
    }
    private RpglemaAnalysisTaskDO task(Long projectId, Long taskId) { RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        if (task == null || !projectId.equals(task.getProjectId())) throw exception(ANALYSIS_TASK_NOT_EXISTS); return task; }
    private void normalize(RpglemaRiskPageReqVO request) { request.setRiskCategory(trim(request.getRiskCategory())); request.setRiskLevel(trim(request.getRiskLevel()));
        request.setDecisionStatus(trim(request.getDecisionStatus())); request.setKeyword(trim(request.getKeyword())); }
    private void validate(RpglemaRiskPageReqVO request) { if ((request.getRiskCategory() != null && !CATEGORIES.contains(request.getRiskCategory()))
            || (request.getRiskLevel() != null && !LEVELS.contains(request.getRiskLevel()))
            || (request.getDecisionStatus() != null && !STATUSES.contains(request.getDecisionStatus()))) throw exception(RISK_QUERY_INVALID); }
    private void validateDecision(RpglemaRiskDecisionReqVO request) { if (!Set.of("CONFIRMED","IGNORED","RESOLVED").contains(request.getDecisionStatus())
            || (request.getManualLevel() != null && !request.getManualLevel().isBlank() && !LEVELS.contains(request.getManualLevel()))) throw exception(RISK_DECISION_INVALID); }
    private void apply(RpglemaRiskDecisionDO item, RpglemaRiskDecisionReqVO request, Long userId) { item.setDecisionStatus(request.getDecisionStatus());
        item.setManualLevel(trim(request.getManualLevel())); item.setManualRemark(trim(request.getManualRemark())); item.setHandledBy(userId); item.setHandledTime(LocalDateTime.now()); }
    private RpglemaRiskRespVO response(RpglemaRiskCandidateDO item, RpglemaRiskDecisionDO decision) { RpglemaRiskRespVO result = new RpglemaRiskRespVO(); copy(item, decision, result); return result; }
    private void copy(RpglemaRiskCandidateDO i, RpglemaRiskDecisionDO d, RpglemaRiskRespVO r) { r.setId(i.getId()); r.setTaskId(i.getTaskId()); r.setSourceFileId(i.getSourceFileId()); r.setOwnerProgramId(i.getOwnerProgramId());
        r.setRiskOrdinal(i.getRiskOrdinal()); r.setRiskNo(i.getRiskNo()); r.setRiskCategory(i.getRiskCategory()); r.setRiskLevel(i.getRiskLevel()); r.setRiskTitle(i.getRiskTitle());
        r.setRiskDescription(i.getRiskDescription()); r.setImpact(i.getImpact()); r.setSuggestion(i.getSuggestion()); r.setEvidenceType(i.getEvidenceType()); r.setEvidenceId(i.getEvidenceId());
        r.setSourceLine(i.getSourceLine()); r.setConfidence(i.getConfidence()); r.setDecisionStatus(status(d)); r.setEffectiveLevel(d != null && d.getManualLevel() != null ? d.getManualLevel() : i.getRiskLevel());
        if (d != null) { r.setManualLevel(d.getManualLevel()); r.setManualRemark(d.getManualRemark()); r.setHandledBy(d.getHandledBy()); r.setHandledTime(d.getHandledTime()); } }
    private static int countLevel(List<RpglemaRiskCandidateDO> candidates, Map<Long, RpglemaRiskDecisionDO> decisions, String level) { return (int) candidates.stream().filter(item -> {
        RpglemaRiskDecisionDO d = decisions.get(item.getId()); if (d != null && Set.of("IGNORED","RESOLVED").contains(d.getDecisionStatus())) return false;
        return level.equals(d != null && d.getManualLevel() != null ? d.getManualLevel() : item.getRiskLevel()); }).count(); }
    private static int countStatus(Map<Long, RpglemaRiskDecisionDO> decisions, String status) { return (int) decisions.values().stream().filter(item -> status.equals(item.getDecisionStatus())).count(); }
    private static String status(RpglemaRiskDecisionDO decision) { return decision == null ? "PENDING" : decision.getDecisionStatus(); }
    private Map<Long, RpglemaRiskDecisionDO> effectiveDecisions(Long taskId, List<RpglemaRiskCandidateDO> candidates) {
        Map<Long, RpglemaRiskDecisionDO> result = decisionMapper.selectByTaskId(taskId).stream()
                .collect(Collectors.toMap(RpglemaRiskDecisionDO::getCandidateId, Function.identity()));
        Set<Long> confirmedRules = ruleDecisionMapper.selectByTaskAndStatus(taskId, "CONFIRMED").stream()
                .map(item -> item.getCandidateId()).collect(Collectors.toSet());
        candidates.stream().filter(item -> "RULE_CANDIDATE".equals(item.getEvidenceType())
                        && confirmedRules.contains(item.getEvidenceId()) && !result.containsKey(item.getId()))
                .forEach(item -> { RpglemaRiskDecisionDO resolved = new RpglemaRiskDecisionDO();
                    resolved.setCandidateId(item.getId()); resolved.setDecisionStatus("RESOLVED"); result.put(item.getId(), resolved); });
        return result;
    }
    private static String trim(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
