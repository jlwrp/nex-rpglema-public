package cn.fleet.app.rpglema.service.rule;

import cn.fleet.app.rpglema.controller.admin.rule.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.rule.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.rule.*;
import cn.fleet.app.rpglema.enums.analysis.RpglemaAnalysisTaskStatus;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.pojo.PageResult;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
public class RpglemaBusinessRuleQueryService {
    private static final Set<String> USABLE = Set.of(RpglemaAnalysisTaskStatus.SUCCESS,
            RpglemaAnalysisTaskStatus.PARTIAL);
    private static final Set<String> TYPES = Set.of("VALIDATION", "CALCULATION", "STATUS", "EXCEPTION",
            "CONDITION", "DATA_WRITE");
    private static final Set<String> CERTAINTIES = Set.of("HIGH", "MEDIUM", "LOW");
    private static final Set<String> DECISIONS = Set.of("CONFIRMED", "REJECTED");

    @Resource private RpglemaProjectService projectService;
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaBusinessRuleProjectionManifestMapper manifestMapper;
    @Resource private RpglemaBusinessRuleCandidateMapper candidateMapper;
    @Resource private RpglemaBusinessRuleDecisionMapper decisionMapper;

    public RpglemaBusinessRuleSummaryRespVO summary(Long projectId, Long taskId, Long userId) {
        projectService.getProject(projectId, userId);
        RpglemaAnalysisTaskDO task = task(projectId, taskId);
        RpglemaBusinessRuleSummaryRespVO result = new RpglemaBusinessRuleSummaryRespVO();
        result.setTaskId(taskId); result.setTaskStatus(task.getTaskStatus());
        if (!USABLE.contains(task.getTaskStatus())) { result.setState("TASK_NOT_USABLE"); return result; }
        RpglemaBusinessRuleProjectionManifestDO manifest = manifestMapper.selectByTaskId(taskId);
        if (manifest == null) { result.setState("NOT_PUBLISHED"); return result; }
        if (!RpglemaBusinessRuleProjectionService.VERSION.equals(manifest.getProjectionVersion())) {
            result.setState("UNSUPPORTED_VERSION"); return result;
        }
        var decisions = decisionMapper.selectByTaskAndStatus(taskId, null);
        int confirmed = (int) decisions.stream().filter(item -> "CONFIRMED".equals(item.getDecisionStatus())).count();
        int rejected = (int) decisions.stream().filter(item -> "REJECTED".equals(item.getDecisionStatus())).count();
        result.setState("AVAILABLE"); result.setProjectionVersion(manifest.getProjectionVersion());
        result.setCandidateCount(manifest.getCandidateCount()); result.setConfirmedCount(confirmed);
        result.setRejectedCount(rejected); result.setPendingCount(manifest.getCandidateCount() - confirmed - rejected);
        result.setRuleDigest(manifest.getRuleDigest()); return result;
    }

    public PageResult<RpglemaBusinessRuleRespVO> page(Long projectId, RpglemaBusinessRulePageReqVO request,
            Long userId) {
        validate(request); requirePublished(projectId, request.getTaskId(), userId);
        PageResult<RpglemaBusinessRuleCandidateDO> page = candidateMapper.selectPageByTask(projectId, request, null);
        Map<Long, RpglemaBusinessRuleDecisionDO> decisions = decisionMapper.selectByCandidateIds(page.getList().stream()
                .map(RpglemaBusinessRuleCandidateDO::getId).toList()).stream()
                .collect(Collectors.toMap(RpglemaBusinessRuleDecisionDO::getCandidateId, Function.identity()));
        return new PageResult<>(page.getList().stream().map(item -> response(item, decisions.get(item.getId())))
                .toList(), page.getTotal());
    }

    public RpglemaBusinessRuleDetailRespVO detail(Long projectId, Long taskId, Long candidateId, Long userId) {
        requirePublished(projectId, taskId, userId);
        RpglemaBusinessRuleCandidateDO item = candidateMapper.selectByTaskAndId(taskId, candidateId);
        if (item == null || !projectId.equals(item.getProjectId())) throw exception(RULE_CANDIDATE_NOT_EXISTS);
        RpglemaBusinessRuleDecisionDO decision = decisionMapper.selectByCandidateId(candidateId);
        RpglemaBusinessRuleDetailRespVO result = new RpglemaBusinessRuleDetailRespVO();
        copy(item, decision, result); result.setProjectId(item.getProjectId());
        result.setLineageManifestId(item.getLineageManifestId()); result.setLineageEvidenceId(item.getLineageEvidenceId());
        result.setConditionText(item.getConditionText()); result.setStatementText(item.getStatementText());
        result.setEvidenceSource(item.getEvidenceSource()); return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void decide(Long projectId, Long taskId, Long candidateId, RpglemaBusinessRuleDecisionReqVO request,
            Long userId) {
        if (!DECISIONS.contains(request.getDecisionStatus())) throw exception(RULE_DECISION_INVALID);
        requirePublished(projectId, taskId, userId);
        if (!projectService.isProjectOwnerOrAdmin(projectId, userId)) throw exception(PROJECT_ACCESS_DENIED);
        RpglemaBusinessRuleCandidateDO candidate = candidateMapper.selectByTaskAndId(taskId, candidateId);
        if (candidate == null || !projectId.equals(candidate.getProjectId())) throw exception(RULE_CANDIDATE_NOT_EXISTS);
        RpglemaBusinessRuleDecisionDO row = decisionMapper.selectByCandidateId(candidateId);
        boolean create = row == null;
        if (create) { row = new RpglemaBusinessRuleDecisionDO(); row.setProjectId(projectId);
            row.setTaskId(taskId); row.setCandidateId(candidateId); }
        row.setDecisionStatus(request.getDecisionStatus()); row.setManualTitle(trim(request.getManualTitle()));
        row.setManualSummary(trim(request.getManualSummary())); row.setManualRemark(trim(request.getManualRemark()));
        row.setDecidedBy(userId); row.setDecidedTime(LocalDateTime.now());
        if (create) decisionMapper.insert(row); else decisionMapper.updateById(row);
    }

    private void requirePublished(Long projectId, Long taskId, Long userId) {
        RpglemaBusinessRuleSummaryRespVO summary = summary(projectId, taskId, userId);
        if (!"AVAILABLE".equals(summary.getState())) throw exception(RULE_RESULT_UNAVAILABLE);
    }
    private RpglemaAnalysisTaskDO task(Long projectId, Long taskId) {
        if (taskId == null) throw exception(RULE_RESULT_UNAVAILABLE);
        RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        if (task == null || !projectId.equals(task.getProjectId())) throw exception(RULE_RESULT_UNAVAILABLE);
        return task;
    }
    private void validate(RpglemaBusinessRulePageReqVO request) {
        request.setRuleType(trim(request.getRuleType()));
        request.setCertainty(trim(request.getCertainty()));
        request.setDecisionStatus(trim(request.getDecisionStatus()));
        request.setKeyword(trim(request.getKeyword()));
        if (request.getTaskId() == null || request.getPageNo() == null || request.getPageNo() < 1
                || request.getPageSize() == null || request.getPageSize() < 1 || request.getPageSize() > 100
                || (request.getRuleType() != null && !TYPES.contains(request.getRuleType()))
                || (request.getCertainty() != null && !CERTAINTIES.contains(request.getCertainty()))
                || (request.getKeyword() != null && request.getKeyword().length() > 100)) {
            throw exception(RULE_RESULT_UNAVAILABLE);
        }
    }
    private RpglemaBusinessRuleRespVO response(RpglemaBusinessRuleCandidateDO item,
            RpglemaBusinessRuleDecisionDO decision) {
        RpglemaBusinessRuleRespVO result = new RpglemaBusinessRuleRespVO(); copy(item, decision, result); return result;
    }
    private void copy(RpglemaBusinessRuleCandidateDO item, RpglemaBusinessRuleDecisionDO decision,
            RpglemaBusinessRuleRespVO result) {
        result.setId(item.getId()); result.setTaskId(item.getTaskId()); result.setSourceFileId(item.getSourceFileId());
        result.setOwnerProgramId(item.getOwnerProgramId()); result.setOwnerProcedureId(item.getOwnerProcedureId());
        result.setRuleOrdinal(item.getRuleOrdinal()); result.setRuleNo(item.getRuleNo()); result.setRuleType(item.getRuleType());
        result.setRuleTitle(item.getRuleTitle()); result.setRuleSummary(item.getRuleSummary());
        result.setRelatedFields(item.getRelatedFields()); result.setRelatedObjects(item.getRelatedObjects());
        result.setStartLine(item.getStartLine()); result.setEndLine(item.getEndLine()); result.setCertainty(item.getCertainty());
        result.setDecisionStatus(decision == null ? "PENDING" : decision.getDecisionStatus());
        if (decision != null) { result.setManualTitle(decision.getManualTitle()); result.setManualSummary(decision.getManualSummary());
            result.setManualRemark(decision.getManualRemark()); result.setDecidedBy(decision.getDecidedBy());
            result.setDecidedTime(decision.getDecidedTime()); }
    }
    private static String trim(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
