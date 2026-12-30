package cn.fleet.app.rpglema.service.report;

import cn.fleet.app.rpglema.config.report.RpglemaReportProperties;
import cn.fleet.app.rpglema.controller.admin.report.vo.RpglemaReportContentRespVO;
import cn.fleet.app.rpglema.controller.admin.report.vo.RpglemaReportComparisonRespVO;
import cn.fleet.module.system.api.permission.PermissionApi;
import org.springframework.transaction.annotation.Isolation;
import cn.fleet.app.rpglema.controller.admin.report.vo.RpglemaReportGenerateReqVO;
import cn.fleet.app.rpglema.controller.admin.report.vo.RpglemaReportPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.*;
import cn.fleet.app.rpglema.dal.dataobject.report.RpglemaReportAggregateRow;
import cn.fleet.app.rpglema.dal.dataobject.report.RpglemaReportDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.dal.mysql.rule.RpglemaBusinessRuleCandidateMapper;
import cn.fleet.app.rpglema.dal.mysql.rule.RpglemaBusinessRuleDecisionMapper;
import cn.fleet.app.rpglema.dal.mysql.risk.RpglemaRiskCandidateMapper;
import cn.fleet.app.rpglema.dal.mysql.risk.RpglemaRiskDecisionMapper;
import cn.fleet.app.rpglema.dal.mysql.planning.*;
import cn.fleet.app.rpglema.dal.mysql.ai.RpglemaAiGenerationRecordMapper;
import cn.fleet.app.rpglema.dal.dataobject.planning.*;
import cn.fleet.app.rpglema.dal.dataobject.ai.RpglemaAiGenerationRecordDO;
import cn.fleet.app.rpglema.dal.dataobject.rule.RpglemaBusinessRuleCandidateDO;
import cn.fleet.app.rpglema.dal.dataobject.rule.RpglemaBusinessRuleDecisionDO;
import cn.fleet.app.rpglema.dal.dataobject.risk.RpglemaRiskCandidateDO;
import cn.fleet.app.rpglema.dal.dataobject.risk.RpglemaRiskDecisionDO;
import cn.fleet.app.rpglema.dal.mysql.report.RpglemaReportMapper;
import cn.fleet.app.rpglema.dal.mysql.report.RpglemaReportFactMapper;
import cn.fleet.app.rpglema.enums.analysis.RpglemaAnalysisTaskStatus;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.app.rpglema.storage.RpglemaSourceStorage;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.tenant.core.context.TenantContextHolder;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
public class RpglemaReportServiceImpl implements RpglemaReportService {
    static final String RENDERER_VERSION = "REPORT-5";
    private static final String COMPLETED = "COMPLETED";
    private static final Set<String> TYPES = Set.of("SUMMARY", "CALL", "DATA_ACCESS", "FULL");
    private static final Set<String> FORMATS = Set.of("MARKDOWN", "HTML");
    private static final Set<String> USABLE = Set.of(RpglemaAnalysisTaskStatus.SUCCESS,
            RpglemaAnalysisTaskStatus.PARTIAL);
    private static final DateTimeFormatter REPORT_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    @Resource private RpglemaProjectService projectService;
    @Resource private PermissionApi permissionApi;
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaRelationProjectionManifestMapper manifestMapper;
    @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaProcedureModelMapper procedureMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper;
    @Resource private RpglemaDbFieldModelMapper dbFieldMapper;
    @Resource private RpglemaReportFactMapper factMapper;
    @Resource private RpglemaBusinessRuleCandidateMapper ruleMapper;
    @Resource private RpglemaBusinessRuleDecisionMapper ruleDecisionMapper;
    @Resource private RpglemaRiskCandidateMapper riskMapper;
    @Resource private RpglemaRiskDecisionMapper riskDecisionMapper;
    @Resource private RpglemaMigrationSuggestionMapper migrationMapper;
    @Resource private RpglemaTestSuggestionMapper testMapper;
    @Resource private RpglemaRoadmapStageMapper roadmapStageMapper;
    @Resource private RpglemaRoadmapItemMapper roadmapItemMapper;
    @Resource private RpglemaObjectTagMapper objectTagMapper;
    @Resource private RpglemaAiGenerationRecordMapper aiMapper;
    @Resource private RpglemaReportMapper reportMapper;
    @Resource private RpglemaSourceStorage storage;
    @Resource private RpglemaReportProperties properties;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long generate(Long projectId, RpglemaReportGenerateReqVO request, Long userId) {
        RpglemaProjectDO project = projectService.getProject(projectId, userId);
        if (!projectService.isProjectOwnerOrAdmin(projectId, userId)) throw exception(PROJECT_ACCESS_DENIED);
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null || tenantId <= 0) throw exception(REPORT_GENERATION_FAILED);
        String type = normalizeType(request.getReportType());
        RpglemaAnalysisTaskDO task = resolveTask(projectId, request.getTaskId());
        RpglemaRelationProjectionManifestDO manifest = manifestMapper.selectByTaskId(task.getId());
        Facts facts = loadFacts(projectId, task, manifest, type);
        LocalDateTime generatedTime = LocalDateTime.now().withNano(0);
        String reportNo = "RPR" + REPORT_TIME.format(generatedTime) + "-"
                + UUID.randomUUID().toString().substring(0, 8);
        String reportName = normalizeReportName(request.getReportName());
        Rendered rendered = render(project, task, manifest, facts, reportName, type, generatedTime);
        String descriptor = descriptor(rendered);
        String inputDigest = digest(descriptor.getBytes(StandardCharsets.UTF_8));
        byte[] markdown = rendered.markdown().getBytes(StandardCharsets.UTF_8);
        byte[] html = rendered.html().getBytes(StandardCharsets.UTF_8);
        validateBounds(rendered.evidenceRows(), markdown.length, html.length);

        Path staging = null;
        Path published = null;
        try {
            staging = storage.createStagingRoot();
            Files.write(staging.resolve("report.md"), markdown, StandardOpenOption.CREATE_NEW);
            Files.write(staging.resolve("report.html"), html, StandardOpenOption.CREATE_NEW);
            published = storage.publishReport(staging, tenantId, projectId, reportNo);
            staging = null;
            RpglemaReportDO row = row(project, task, manifest, userId, generatedTime, reportNo, reportName, type,
                    descriptor, inputDigest, rendered.evidenceRows(), published, markdown, html);
            reportMapper.insert(row);
            registerRollbackCleanup(published);
            return row.getId();
        } catch (IOException | RuntimeException error) {
            storage.deleteRecursivelyQuietly(staging);
            storage.deleteRecursivelyQuietly(published);
            if (error instanceof cn.fleet.framework.common.exception.ServiceException serviceError) {
                throw serviceError;
            }
            throw exception(REPORT_GENERATION_FAILED);
        }
    }

    @Override
    public PageResult<RpglemaReportDO> getPage(Long projectId, RpglemaReportPageReqVO request, Long userId) {
        projectService.getProject(projectId, userId);
        if (request.getReportType() != null && !request.getReportType().isBlank()) {
            request.setReportType(normalizeType(request.getReportType()));
        }
        if (request.getGeneratedTimeStart() != null && request.getGeneratedTimeEnd() != null
                && request.getGeneratedTimeStart().isAfter(request.getGeneratedTimeEnd())) {
            throw exception(REPORT_INPUT_INVALID);
        }
        request.setProjectId(projectId);
        return reportMapper.selectReportPage(request);
    }

    @Override
    public RpglemaReportDO get(Long projectId, Long reportId, Long userId) {
        projectService.getProject(projectId, userId);
        RpglemaReportDO row = reportMapper.selectById(reportId);
        if (row == null || !projectId.equals(row.getProjectId()) || !COMPLETED.equals(row.getReportStatus())) {
            throw exception(REPORT_NOT_EXISTS);
        }
        return row;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public RpglemaReportComparisonRespVO compare(Long projectId, Long reportId, Long userId) {
        // Enforce project membership, tenant filtering and report ownership first,
        // including for legacy records and permission-denied comparisons.
        RpglemaReportDO row = get(projectId, reportId, userId);
        if (!RENDERER_VERSION.equals(row.getRendererVersion())) {
            return comparison(row, "UNKNOWN", "LEGACY_BASELINE");
        }
        if (!canCompare(userId, row.getReportType())) {
            return comparison(row, "UNKNOWN", "PERMISSION_REQUIRED");
        }
        try {
            if (row.getGeneratedTime() == null || row.getInputDescriptor() == null
                    || !digest(row.getInputDescriptor().getBytes(StandardCharsets.UTF_8)).equals(row.getInputDigest())) {
                return comparison(row, "UNKNOWN", "BASELINE_INVALID");
            }
            var stored = new Rendered(new String(verifiedContent(row, "MARKDOWN"), StandardCharsets.UTF_8),
                    new String(verifiedContent(row, "HTML"), StandardCharsets.UTF_8), 0);
            if (!descriptor(stored).equals(row.getInputDescriptor())) {
                return comparison(row, "UNKNOWN", "BASELINE_INVALID");
            }
            RpglemaProjectDO project = projectService.getProject(projectId, userId);
            RpglemaAnalysisTaskDO task = validateTask(projectId, row.getTaskId());
            var manifest = manifestMapper.selectByTaskId(task.getId());
            String type = normalizeType(row.getReportType());
            Facts facts = loadFacts(projectId, task, manifest, type);
            // Keep the report's original task, name and timestamp. New reports and
            // the current head version never substitute for the report's input.
            Rendered current = render(project, task, manifest, facts, row.getReportName(), type, row.getGeneratedTime());
            validateBounds(current.evidenceRows(), current.markdown().getBytes(StandardCharsets.UTF_8).length,
                    current.html().getBytes(StandardCharsets.UTF_8).length);
            String state = row.getInputDescriptor().equals(descriptor(current)) ? "MATCHED" : "CHANGED";
            return comparison(row, state, "RENDERED_CONTENT_ONLY");
        } catch (cn.fleet.framework.common.exception.ServiceException error) {
            return comparison(row, "UNKNOWN", "INPUT_UNAVAILABLE");
        }
    }

    private boolean canCompare(Long userId, String type) {
        if (userId == null || type == null || !TYPES.contains(type)) return false;
        List<String> required = new ArrayList<>(List.of("rpglema:analysis:query", "rpglema:model:query", "rpglema:relation:query"));
        if ("FULL".equals(type)) required.addAll(List.of("rpglema:rule:query", "rpglema:risk:query",
                "rpglema:migration:query", "rpglema:test:query", "rpglema:roadmap:query", "rpglema:tag:query", "rpglema:ai:query"));
        return required.stream().allMatch(permission -> permissionApi.hasAnyPermissions(userId, permission));
    }

    private RpglemaReportComparisonRespVO comparison(RpglemaReportDO row, String state, String reason) {
        return new RpglemaReportComparisonRespVO(row.getId(), row.getTaskId(), state, reason, LocalDateTime.now());
    }

    @Override
    public RpglemaReportContentRespVO getContent(Long projectId, Long reportId, String format, Long userId) {
        RpglemaReportDO row = get(projectId, reportId, userId);
        String normalized = normalizeFormat(format);
        byte[] bytes = verifiedContent(row, normalized);
        return new RpglemaReportContentRespVO(row.getId(), normalized,
                new String(bytes, StandardCharsets.UTF_8), expectedDigest(row, normalized), row.getGeneratedTime());
    }

    @Override
    public DownloadFile getDownload(Long projectId, Long reportId, String format, Long userId) {
        RpglemaReportDO row = get(projectId, reportId, userId);
        String normalized = normalizeFormat(format);
        byte[] bytes = verifiedContent(row, normalized);
        String extension = "HTML".equals(normalized) ? ".html" : ".md";
        String contentType = "HTML".equals(normalized) ? "text/html;charset=UTF-8" : "text/markdown;charset=UTF-8";
        return new DownloadFile(row.getReportNo() + extension, contentType, bytes);
    }

    private RpglemaAnalysisTaskDO resolveTask(Long projectId, Long requestedTaskId) {
        if (requestedTaskId != null) return validateTask(projectId, requestedTaskId);
        for (RpglemaRelationProjectionManifestDO manifest : manifestMapper.selectListByProjectId(projectId)) {
            RpglemaAnalysisTaskDO task = taskMapper.selectById(manifest.getTaskId());
            if (task != null && projectId.equals(task.getProjectId()) && USABLE.contains(task.getTaskStatus())
                    && COMPLETED.equals(manifest.getProjectionStatus())) return task;
        }
        throw exception(REPORT_INPUT_INVALID);
    }

    private RpglemaAnalysisTaskDO validateTask(Long projectId, Long taskId) {
        RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        if (task == null || !projectId.equals(task.getProjectId()) || !USABLE.contains(task.getTaskStatus())) {
            throw exception(REPORT_INPUT_INVALID);
        }
        return task;
    }

    private Facts loadFacts(Long projectId, RpglemaAnalysisTaskDO task,
                            RpglemaRelationProjectionManifestDO manifest, String type) {
        if (manifest == null || !projectId.equals(manifest.getProjectId())
                || !task.getId().equals(manifest.getTaskId()) || !COMPLETED.equals(manifest.getProjectionStatus())
                || !Set.of("RELATION-1", "RELATION-2", "RELATION-3", "RELATION-4").contains(manifest.getProjectionVersion())) throw exception(REPORT_INPUT_INVALID);
        long copies = factMapper.countCopies(projectId, task.getId());
        long calls = factMapper.countCalls(projectId, task.getId());
        long accesses = factMapper.countFileAccesses(projectId, task.getId());
        long dbRelations = factMapper.countDbFileRelations(projectId, task.getId());
        if (value(manifest.getCopyRelationCount()) != copies
                || value(manifest.getCallRelationCount()) != calls
                || value(manifest.getFileAccessRelationCount()) != accesses
                || value(manifest.getDbFileRelationCount()) != dbRelations
                || value(manifest.getTotalRelationCount()) != copies + calls + accesses + dbRelations) {
            throw exception(REPORT_INPUT_INVALID);
        }
        Map<String, Long> copyResolution = aggregate(factMapper.groupCopyResolution(projectId, task.getId()));
        Map<String, Long> callResolution = aggregate(factMapper.groupCallResolution(projectId, task.getId()));
        Map<String, Long> accessResolution = aggregate(factMapper.groupFileAccessResolution(projectId, task.getId()));
        Map<String, Long> dbResolution = aggregate(factMapper.groupDbFileResolution(projectId, task.getId()));
        validateAggregate(copies, copyResolution);
        validateAggregate(calls, callResolution);
        validateAggregate(accesses, accessResolution);
        validateAggregate(dbRelations, dbResolution);
        int sectionLimit = Math.min(properties.getMaxEvidenceRowsPerSection(),
                properties.getMaxRenderedEvidenceRows());
        List<RpglemaCallRelationDO> callEvidence = "CALL".equals(type)
                ? factMapper.selectCallEvidence(projectId, task.getId(), sectionLimit) : List.of();
        List<RpglemaFileAccessRelationDO> accessEvidence = "DATA_ACCESS".equals(type)
                ? factMapper.selectFileAccessEvidence(projectId, task.getId(), sectionLimit) : List.of();
        int remaining = Math.max(0, properties.getMaxRenderedEvidenceRows() - accessEvidence.size());
        List<RpglemaDbFileRelationDO> dbEvidence = "DATA_ACCESS".equals(type) && remaining > 0
                ? factMapper.selectDbFileEvidence(projectId, task.getId(), Math.min(sectionLimit, remaining)) : List.of();
        List<RpglemaMigrationSuggestionDO> allMigrations = "FULL".equals(type) ? migrationMapper.selectListByTaskId(task.getId()) : List.of();
        List<RpglemaTestSuggestionDO> allTests = "FULL".equals(type) ? testMapper.selectListByTaskId(task.getId()) : List.of();
        List<RpglemaRoadmapStageDO> allStages = "FULL".equals(type) ? roadmapStageMapper.selectListByTaskId(task.getId()) : List.of();
        List<RpglemaRoadmapItemDO> allItems = "FULL".equals(type) ? roadmapItemMapper.selectListByTaskId(task.getId()) : List.of();
        List<RpglemaBusinessRuleCandidateDO> allRules = "FULL".equals(type) ? ruleMapper.selectListByTaskId(task.getId()) : List.of();
        List<RpglemaRiskCandidateDO> allRisks = "FULL".equals(type) ? riskMapper.selectListByTaskId(task.getId()) : List.of();
        List<RpglemaAiGenerationRecordDO> allAi = "FULL".equals(type) ? aiMapper.selectListByTaskId(task.getId()) : List.of();
        int planningLimit = Math.max(1, properties.getMaxRenderedEvidenceRows() / 7);
        List<RpglemaMigrationSuggestionDO> migrations = "FULL".equals(type) ? allMigrations.stream().limit(planningLimit).toList() : List.of();
        List<RpglemaTestSuggestionDO> tests = "FULL".equals(type) ? allTests.stream().limit(planningLimit).toList() : List.of();
        List<RpglemaRoadmapStageDO> stages = "FULL".equals(type) ? allStages.stream().limit(6).toList() : List.of();
        List<RpglemaRoadmapItemDO> items = "FULL".equals(type) ? allItems.stream().limit(planningLimit).toList() : List.of();
        List<RpglemaBusinessRuleCandidateDO> rules = "FULL".equals(type) ? allRules.stream().limit(planningLimit).toList() : List.of();
        List<RpglemaRiskCandidateDO> risks = "FULL".equals(type) ? allRisks.stream().limit(planningLimit).toList() : List.of();
        List<RpglemaAiGenerationRecordDO> aiRecords = "FULL".equals(type) ? allAi.stream().limit(planningLimit).toList() : List.of();
        return new Facts(programMapper.selectCountByTaskId(task.getId()), procedureMapper.selectCountByTaskId(task.getId()),
                dbFileMapper.selectCountByTaskId(task.getId()), dbFieldMapper.selectCountByTaskId(task.getId()),
                copies, calls, accesses, dbRelations, copyResolution, callResolution, accessResolution, dbResolution,
                "CALL".equals(type) ? aggregate(factMapper.groupCallType(projectId, task.getId())) : Map.of(),
                "DATA_ACCESS".equals(type) ? accessAggregate(
                        factMapper.groupAccessTypeOperation(projectId, task.getId())) : Map.of(),
                callEvidence, accessEvidence, dbEvidence,
                allRules.size(), allRisks.size(),
                allMigrations.size(), allTests.size(), allStages.size(), allItems.size(),
                "FULL".equals(type) ? objectTagMapper.selectListByTaskId(projectId, task.getId()).size() : 0, allAi.size(),
                migrations, tests, stages, items, rules, risks, aiRecords,
                ruleDecisions(projectId, task.getId(), rules), riskDecisions(projectId, task.getId(), risks));
    }

    private Map<Long, RpglemaBusinessRuleDecisionDO> ruleDecisions(Long projectId, Long taskId,
            List<RpglemaBusinessRuleCandidateDO> candidates) {
        if (candidates.isEmpty()) return Map.of();
        List<Long> ids = candidates.stream().map(RpglemaBusinessRuleCandidateDO::getId).toList();
        Map<Long, RpglemaBusinessRuleDecisionDO> result = new HashMap<>();
        for (var row : ruleDecisionMapper.selectByCandidateIds(ids)) {
            requireDecisionOwner(projectId, taskId, ids, row.getProjectId(), row.getTaskId(), row.getCandidateId());
            if (result.putIfAbsent(row.getCandidateId(), row) != null) throw exception(REPORT_GENERATION_FAILED);
        }
        return Map.copyOf(result);
    }

    private Map<Long, RpglemaRiskDecisionDO> riskDecisions(Long projectId, Long taskId,
            List<RpglemaRiskCandidateDO> candidates) {
        if (candidates.isEmpty()) return Map.of();
        List<Long> ids = candidates.stream().map(RpglemaRiskCandidateDO::getId).toList();
        Map<Long, RpglemaRiskDecisionDO> result = new HashMap<>();
        for (var row : riskDecisionMapper.selectByCandidateIds(ids)) {
            requireDecisionOwner(projectId, taskId, ids, row.getProjectId(), row.getTaskId(), row.getCandidateId());
            if (result.putIfAbsent(row.getCandidateId(), row) != null) throw exception(REPORT_GENERATION_FAILED);
        }
        return Map.copyOf(result);
    }

    private void requireDecisionOwner(Long projectId, Long taskId, List<Long> ids,
            Long decisionProject, Long decisionTask, Long candidateId) {
        if (!Objects.equals(projectId, decisionProject) || !Objects.equals(taskId, decisionTask)
                || candidateId == null || !ids.contains(candidateId)) throw exception(REPORT_GENERATION_FAILED);
    }

    private Map<String, Long> aggregate(List<RpglemaReportAggregateRow> rows) {
        Map<String, Long> result = new TreeMap<>();
        rows.forEach(row -> result.put(normalizeText(row.getDimensionOne()), row.getRowCount()));
        return result;
    }

    private Map<String, Long> accessAggregate(List<RpglemaReportAggregateRow> rows) {
        Map<String, Long> result = new TreeMap<>();
        rows.forEach(row -> result.put(normalizeText(row.getDimensionOne()) + " / "
                + normalizeText(row.getDimensionTwo()), row.getRowCount()));
        return result;
    }

    private void validateAggregate(long expected, Map<String, Long> values) {
        if (values.values().stream().mapToLong(Long::longValue).sum() != expected) {
            throw exception(REPORT_INPUT_INVALID);
        }
    }

    private Rendered render(RpglemaProjectDO project, RpglemaAnalysisTaskDO task,
                            RpglemaRelationProjectionManifestDO manifest, Facts facts, String reportName,
                            String type, LocalDateTime generatedTime) {
        StringBuilder md = new StringBuilder();
        md.append("# ").append(markdown(reportName)).append("\n\n")
                .append("- 报告类型：").append(type).append("\n")
                .append("- 渲染版本：").append(RENDERER_VERSION).append("\n")
                .append("- 项目：").append(markdown(project.getProjectName())).append("（")
                .append(markdown(project.getProjectCode())).append("，ID ").append(project.getId()).append("）\n")
                .append("- 分析任务：").append(markdown(task.getTaskNo())).append("（ID ").append(task.getId()).append("）\n")
                .append("- 上传批次 ID：").append(task.getUploadBatchId()).append("\n")
                .append("- 任务状态：").append(task.getTaskStatus()).append("\n")
                .append("- 生成时间：").append(generatedTime).append("\n\n")
                .append("## 1. 分析质量\n\n")
                .append("| 总文件 | 成功 | 部分 | 失败 | 完整度 |\n| ---: | ---: | ---: | ---: | ---: |\n")
                .append("| ").append(value(task.getTotalFileCount())).append(" | ")
                .append(value(task.getSuccessFileCount())).append(" | ").append(value(task.getPartialFileCount()))
                .append(" | ").append(value(task.getFailedFileCount())).append(" | ")
                .append(task.getCompletenessScore() == null ? "-" : task.getCompletenessScore()).append(" |\n\n")
                .append("## 2. 模型与关系清单\n\n")
                .append("| 项目 | 数量 |\n| --- | ---: |\n")
                .append("| 程序 | ").append(facts.programs()).append(" |\n")
                .append("| 子过程 | ").append(facts.procedures()).append(" |\n")
                .append("| 数据库文件 | ").append(facts.dbFiles()).append(" |\n")
                .append("| 数据库字段 | ").append(facts.dbFields()).append(" |\n")
                .append("| COPY 引用 | ").append(facts.copies()).append(" |\n")
                .append("| 调用关系 | ").append(facts.calls()).append(" |\n")
                .append("| 文件访问 | ").append(facts.accesses()).append(" |\n")
                .append("| LF 到 PF | ").append(facts.dbRelations()).append(" |\n\n")
                .append("- 关系版本：").append(manifest.getProjectionVersion()).append("\n")
                .append("- 关系摘要：`").append(manifest.getRelationDigest()).append("`\n\n");
        md.append("## 资产能力和 LF 访问路径\n\n");
        programMapper.selectListByTaskId(task.getId()).stream().filter(p -> "IDENTIFICATION_ONLY".equals(p.getAnalysisScope())).limit(properties.getMaxEvidenceRowsPerSection())
            .forEach(p -> md.append("- C资产：").append(cell(p.getProgramName())).append("；仅识别，不开展C语义/血缘分析；源码：")
                .append(cell(p.getSourceRelativePath())).append("；依据：").append(cell(p.getModelEvidence())).append("\n"));
        var assetFields = dbFieldMapper.selectListByTaskId(task.getId());
        dbFileMapper.selectListByTaskId(task.getId()).stream().filter(f -> f.getLfAccessPathJson() != null).limit(properties.getMaxEvidenceRowsPerSection())
            .forEach(f -> md.append("- LF：").append(cell(f.getObjectName())).append("；键字段数：").append(f.getKeyFieldCount())
                .append("；键：").append(cell(assetFields.stream().filter(k -> Objects.equals(k.getDbFileId(),f.getId()))
                    .limit(properties.getMaxEvidenceRowsPerSection()).map(k -> k.getRecordFormat()+":"+k.getKeyOrdinal()+":"+k.getFieldName()+":"+k.getKeyDirection()).collect(java.util.stream.Collectors.joining(", "))))
                .append("；访问路径：").append(cell(f.getLfAccessPathJson())).append("\n"));
        md.append("\nLF字段清单仅保留访问键；唯一性为DDS声明，不等同于业务主键。\n\n");
        int evidenceRows = switch (type) {
            case "SUMMARY" -> appendSummary(md, task, facts);
            case "CALL" -> appendCalls(md, facts);
            case "DATA_ACCESS" -> appendDataAccess(md, facts);
            case "FULL" -> appendFull(md, task, facts);
            default -> throw exception(REPORT_TYPE_UNSUPPORTED, type);
        };
        md.append("> 本报告由 RPGLE-MA 静态分析事实与任务绑定的迁移规划生成，不运行 RPGLE；未知事实保持未知，AI 输出不替代人工结论。\n");
        String markdown = md.toString();
        return new Rendered(markdown, renderHtml(reportName, markdown), evidenceRows);
    }

    private int appendSummary(StringBuilder md, RpglemaAnalysisTaskDO task, Facts facts) {
        md.append("## 3. 关系解析状态\n\n| 关系 | RESOLVED | UNRESOLVED | AMBIGUOUS | EXTERNAL（已识别外部依赖） |\n")
                .append("| --- | ---: | ---: | ---: | ---: |\n");
        appendResolutionRow(md, "COPY", facts.copyResolution());
        appendResolutionRow(md, "调用", facts.callResolution());
        appendResolutionRow(md, "文件访问", facts.accessResolution());
        appendResolutionRow(md, "LF 到 PF", facts.dbResolution());
        md.append("\n## 4. 证据限制\n\n");
        if (RpglemaAnalysisTaskStatus.PARTIAL.equals(task.getTaskStatus())) {
            md.append("- 本任务为 PARTIAL，报告不代表完整源码覆盖。\n");
        }
        long unresolved = unresolved(facts.copies(), facts.copyResolution())
                + unresolved(facts.calls(), facts.callResolution())
                + unresolved(facts.accesses(), facts.accessResolution())
                + unresolved(facts.dbRelations(), facts.dbResolution());
        md.append("- 未唯一解析的关系：").append(unresolved).append(" 条；未猜测目标。\n\n");
        return 0;
    }

    private int appendCalls(StringBuilder md, Facts facts) {
        md.append("## 3. 调用类型分布\n\n| 类型 | 数量 |\n| --- | ---: |\n");
        appendCounts(md, facts.callTypes());
        md.append("\n## 4. 调用解析状态\n\n| 关系 | RESOLVED | UNRESOLVED | AMBIGUOUS | EXTERNAL（已识别外部依赖） |\n")
                .append("| --- | ---: | ---: | ---: | ---: |\n");
        appendResolutionRow(md, "调用", facts.callResolution());
        md.append("\n系统调用为已识别的外部依赖，不要求本地源码；DYNAMIC为运行时目标未知，保留动态风险；UNKNOWN_EXTERNAL仍需外部目标证据。\n");
        md.append("\n## 5. 调用证据\n\n")
                .append("| 调用程序 ID | 子过程 ID | 调用名称 | 实际入口 | 绑定 | 原型来源 | 分类 | 类型 | 源码行 | 状态 | 候选 | 目标类型 | 目标 ID |\n")
                .append("| ---: | ---: | --- | --- | --- | --- | --- | --- | ---: | --- | ---: | --- | ---: |\n");
        List<RpglemaCallRelationDO> sample = facts.callEvidence();
        sample.forEach(row -> md.append("| ").append(value(row.getCallerProgramId())).append(" | ")
                .append(value(row.getCallerProcedureId())).append(" | ").append(cell(row.getCallName())).append(" | ")
                .append(cell(row.getExternalName())).append(" | ").append(cell(row.getExternalBinding())).append(" | ")
                .append(cell(row.getPrototypeSourcePath())).append(":").append(value(row.getPrototypeLine())).append(" | ")
                .append(cell(row.getCallCategory())).append(" | ").append(cell(row.getCallType())).append(" | ").append(value(row.getSourceLine())).append(" | ")
                .append(row.getResolutionStatus()).append(" | ").append(value(row.getCandidateCount())).append(" | ")
                .append(cell(row.getTargetKind())).append(" | ").append(value(targetId(row))).append(" |\n"));
        appendEmpty(md, sample, 13);
        md.append("\n");
        return sample.size();
    }

    private int appendDataAccess(StringBuilder md, Facts facts) {
        md.append("## 3. 数据访问分布\n\n| 访问类型 / 操作 | 数量 |\n| --- | ---: |\n");
        appendCounts(md, facts.accessTypes());
        md.append("\n## 4. 数据关系解析状态\n\n| 关系 | RESOLVED | UNRESOLVED | AMBIGUOUS | EXTERNAL（已识别外部依赖） |\n")
                .append("| --- | ---: | ---: | ---: | ---: |\n");
        appendResolutionRow(md, "文件访问", facts.accessResolution());
        appendResolutionRow(md, "LF 到 PF", facts.dbResolution());
        md.append("\n## 5. 文件访问证据\n\n")
                .append("| 程序 ID | 子过程 ID | 对象 | 访问类型 | 操作 | 源码行 | 状态 | 候选 | 目标文件 ID |\n")
                .append("| ---: | ---: | --- | --- | --- | ---: | --- | ---: | ---: |\n");
        List<RpglemaFileAccessRelationDO> accessSample = facts.accessEvidence();
        accessSample.forEach(row -> md.append("| ").append(value(row.getCallerProgramId())).append(" | ")
                .append(value(row.getCallerProcedureId())).append(" | ").append(cell(row.getObjectName())).append(" | ")
                .append(cell(row.getAccessType())).append(" | ").append(cell(row.getOperation())).append(" | ")
                .append(value(row.getSourceLine())).append(" | ").append(row.getResolutionStatus()).append(" | ")
                .append(value(row.getCandidateCount())).append(" | ").append(value(row.getTargetDbFileId())).append(" |\n"));
        appendEmpty(md, accessSample, 9);
        md.append("\n## 6. LF 到 PF 证据\n\n")
                .append("| 源文件 ID | PF 引用 | 类型 | 源码行 | 状态 | 候选 | 目标文件 ID |\n")
                .append("| ---: | --- | --- | ---: | --- | ---: | ---: |\n");
        List<RpglemaDbFileRelationDO> dbSample = facts.dbEvidence();
        dbSample.forEach(row -> md.append("| ").append(value(row.getSourceDbFileId())).append(" | ")
                .append(cell(row.getReferenceName())).append(" | ").append(cell(row.getRelationType())).append(" | ")
                .append(value(row.getSourceLine())).append(" | ").append(row.getResolutionStatus()).append(" | ")
                .append(value(row.getCandidateCount())).append(" | ").append(value(row.getTargetDbFileId())).append(" |\n"));
        appendEmpty(md, dbSample, 7);
        md.append("\n");
        return accessSample.size() + dbSample.size();
    }

    private int appendFull(StringBuilder md, RpglemaAnalysisTaskDO task, Facts facts) {
        appendSummary(md, task, facts);
        md.append("## 5. P1 迁移完成度\n\n| 能力 | 数量 |\n| --- | ---: |\n")
                .append("| 业务规则 | ").append(facts.rules()).append(" |\n")
                .append("| 风险 | ").append(facts.risks()).append(" |\n")
                .append("| 迁移建议 | ").append(facts.migrationCount()).append(" |\n")
                .append("| 测试建议 | ").append(facts.testCount()).append(" |\n")
                .append("| 路线图阶段 | ").append(facts.roadmapStageCount()).append(" |\n")
                .append("| 路线图事项 | ").append(facts.roadmapItemCount()).append(" |\n")
                .append("| 对象标签 | ").append(facts.objectTagCount()).append(" |\n")
                .append("| AI 尝试记录 | ").append(facts.aiAttemptCount()).append(" |\n\n")
                .append("## 6. 六阶段路线图\n\n| 阶段 | 名称 | 状态 | 优先级 | 验收标准 |\n| ---: | --- | --- | --- | --- |\n");
        facts.roadmapStages().forEach(stage -> md.append("| ").append(stage.getStageNo()).append(" | ")
                .append(cell(stage.getStageName())).append(" | ").append(cell(stage.getStageStatus())).append(" | ")
                .append(cell(stage.getPriority())).append(" | ").append(cell(stage.getAcceptanceCriteria())).append(" |\n"));
        appendEmpty(md, facts.roadmapStages(), 5);
        md.append("\n## 7. 迁移建议\n\n| 编号 | 来源 | 目标层 | 目标类 | 置信度 | 状态 |\n| --- | --- | --- | --- | --- | --- |\n");
        facts.migrations().forEach(item -> md.append("| ").append(cell(item.getSuggestionNo())).append(" | ")
                .append(cell(item.getSourceName())).append(" | ").append(cell(item.getTargetLayer())).append(" | ")
                .append(cell(item.getTargetClassName())).append(" | ").append(cell(item.getConfidence())).append(" | ")
                .append(cell(item.getConfirmStatus())).append(" |\n"));
        appendEmpty(md, facts.migrations(), 6);
        md.append("\n## 8. 测试建议\n\n| 编号 | 类型 | 用例 | 优先级 | 状态 |\n| --- | --- | --- | --- | --- |\n");
        facts.tests().forEach(item -> md.append("| ").append(cell(item.getCaseNo())).append(" | ")
                .append(cell(item.getCaseType())).append(" | ").append(cell(item.getCaseName())).append(" | ")
                .append(cell(item.getPriority())).append(" | ").append(cell(item.getConfirmStatus())).append(" |\n"));
        appendEmpty(md, facts.tests(), 5);
        md.append("\n## 9. 业务规则与风险事实及人工结论\n\n| 类型 | 编号 | 原始标题 | 人工标题 | 原始等级/可信度 | 有效等级/可信度 | 人工状态 | 人工摘要 | 人工备注 |\n| --- | --- | --- | --- | --- | --- | --- | --- | --- |\n");
        facts.ruleCandidates().forEach(item -> {
            var decision = facts.ruleDecisions().get(item.getId());
            md.append("| RULE | ").append(cell(item.getRuleNo())).append(" | ")
                    .append(cell(item.getRuleTitle())).append(" | ").append(cell(decision == null ? null : decision.getManualTitle())).append(" | ")
                    .append(cell(item.getCertainty())).append(" | ").append(cell(item.getCertainty())).append(" | ")
                    .append(cell(decision == null ? "PENDING" : decision.getDecisionStatus())).append(" | ")
                    .append(cell(decision == null ? null : decision.getManualSummary())).append(" | ")
                    .append(cell(decision == null ? null : decision.getManualRemark())).append(" |\n");
        });
        facts.riskCandidates().forEach(item -> {
            var decision = facts.riskDecisions().get(item.getId());
            String level = decision == null || decision.getManualLevel() == null || decision.getManualLevel().isBlank()
                    ? item.getRiskLevel() : decision.getManualLevel();
            md.append("| RISK | ").append(cell(item.getRiskNo())).append(" | ")
                    .append(cell(item.getRiskTitle())).append(" | - | ").append(cell(item.getRiskLevel())).append(" | ")
                    .append(cell(level)).append(" | ").append(cell(decision == null ? "PENDING" : decision.getDecisionStatus())).append(" | - | ")
                    .append(cell(decision == null ? null : decision.getManualRemark())).append(" |\n");
        });
        if (facts.ruleCandidates().isEmpty() && facts.riskCandidates().isEmpty()) md.append("| - | - | - | - | - | - | - | - | - |\n");
        md.append("\n## 10. 路线图事项\n\n| 编号 | 分类 | 事项 | 优先级 |\n| --- | --- | --- | --- |\n");
        facts.roadmapItems().forEach(item -> md.append("| ").append(cell(item.getItemNo())).append(" | ")
                .append(cell(item.getItemCategory())).append(" | ").append(cell(item.getItemName())).append(" | ")
                .append(cell(item.getPriority())).append(" |\n"));
        appendEmpty(md, facts.roadmapItems(), 4);
        md.append("\n## 11. AI 尝试标识\n\n| 记录 ID | 目标 | 生成类型 | 调用状态 | 人工状态 | 重试来源 |\n| ---: | --- | --- | --- | --- | ---: |\n");
        facts.aiRecords().forEach(item -> md.append("| ").append(value(item.getId())).append(" | ")
                .append(cell(item.getTargetType())).append(":").append(value(item.getTargetId())).append(" | ")
                .append(cell(item.getGenerationType())).append(" | ").append(cell(item.getGenerationStatus())).append(" | ")
                .append(cell(item.getConfirmStatus())).append(" | ").append(value(item.getRetryOfId())).append(" |\n"));
        appendEmpty(md, facts.aiRecords(), 6);
        md.append("\n## 12. 待确认事项\n\n| 类型 | 标识 | 状态 |\n| --- | --- | --- |\n");
        int pending = 0;
        for (RpglemaMigrationSuggestionDO item : facts.migrations()) if ("PENDING".equals(item.getConfirmStatus())) {
            md.append("| MIGRATION | ").append(cell(item.getSuggestionNo())).append(" | PENDING |\n"); pending++; }
        for (RpglemaTestSuggestionDO item : facts.tests()) if ("PENDING".equals(item.getConfirmStatus())) {
            md.append("| TEST | ").append(cell(item.getCaseNo())).append(" | PENDING |\n"); pending++; }
        for (RpglemaRoadmapStageDO item : facts.roadmapStages()) if ("PENDING".equals(item.getConfirmStatus())) {
            md.append("| ROADMAP | ").append(item.getStageNo()).append(" | PENDING |\n"); pending++; }
        for (RpglemaAiGenerationRecordDO item : facts.aiRecords()) if ("PENDING".equals(item.getConfirmStatus())) {
            md.append("| AI | ").append(value(item.getId())).append(" | PENDING |\n"); pending++; }
        if (pending == 0) md.append("| - | - | 无 |\n");
        md.append("\n");
        return facts.roadmapStages().size() + facts.migrations().size() + facts.tests().size()
                + facts.roadmapItems().size() + facts.ruleCandidates().size() + facts.riskCandidates().size()
                + facts.aiRecords().size();
    }

    // Hash the two real renderings, including the bounded rows actually shown. This
    // covers same-count edits without claiming anything about unrendered content.
    private String descriptor(Rendered rendered) {
        return "renderer=" + RENDERER_VERSION + "\ncomparison=RENDERED-CONTENT-1\n"
                + "markdown=" + digest(rendered.markdown().getBytes(StandardCharsets.UTF_8)) + "\n"
                + "html=" + digest(rendered.html().getBytes(StandardCharsets.UTF_8)) + "\n";
    }

    private RpglemaReportDO row(RpglemaProjectDO project, RpglemaAnalysisTaskDO task,
                                RpglemaRelationProjectionManifestDO manifest, Long userId,
                                LocalDateTime generatedTime, String reportNo, String reportName, String type,
                                String descriptor, String inputDigest, int evidenceRows, Path published,
                                byte[] markdown, byte[] html) throws IOException {
        RpglemaReportDO row = new RpglemaReportDO();
        row.setProjectId(project.getId()); row.setTaskId(task.getId()); row.setReportNo(reportNo);
        row.setReportName(reportName); row.setReportType(type); row.setRendererVersion(RENDERER_VERSION);
        row.setReportStatus(COMPLETED); row.setProjectCode(project.getProjectCode());
        row.setProjectName(project.getProjectName()); row.setGeneratedBy(userId); row.setGeneratedTime(generatedTime);
        row.setRelationProjectionVersion(manifest.getProjectionVersion()); row.setRelationDigest(manifest.getRelationDigest());
        row.setInputDescriptor(descriptor); row.setInputDigest(inputDigest);
        row.setMarkdownObjectKey(storage.toObjectKey(published.resolve("report.md")));
        row.setMarkdownBytes((long) markdown.length); row.setMarkdownDigest(digest(markdown));
        row.setHtmlObjectKey(storage.toObjectKey(published.resolve("report.html")));
        row.setHtmlBytes((long) html.length); row.setHtmlDigest(digest(html));
        row.setRenderedEvidenceRows(evidenceRows);
        return row;
    }

    private byte[] verifiedContent(RpglemaReportDO row, String format) {
        String key = "HTML".equals(format) ? row.getHtmlObjectKey() : row.getMarkdownObjectKey();
        long expectedBytes = "HTML".equals(format) ? row.getHtmlBytes() : row.getMarkdownBytes();
        int configuredMax = "HTML".equals(format) ? properties.getMaxHtmlBytes() : properties.getMaxMarkdownBytes();
        if (expectedBytes <= 0 || expectedBytes > configuredMax) throw exception(REPORT_CONTENT_INVALID);
        try {
            Path path = storage.resolveObjectKey(key);
            if (!Files.isRegularFile(path) || Files.size(path) != expectedBytes) throw exception(REPORT_CONTENT_INVALID);
            byte[] bytes = Files.readAllBytes(path);
            if (!digest(bytes).equals(expectedDigest(row, format))) throw exception(REPORT_CONTENT_INVALID);
            return bytes;
        } catch (IOException error) {
            throw exception(REPORT_CONTENT_INVALID);
        }
    }

    private String expectedDigest(RpglemaReportDO row, String format) {
        return "HTML".equals(format) ? row.getHtmlDigest() : row.getMarkdownDigest();
    }

    private void validateBounds(int rows, int markdownBytes, int htmlBytes) {
        if (rows > properties.getMaxRenderedEvidenceRows()
                || markdownBytes > properties.getMaxMarkdownBytes() || htmlBytes > properties.getMaxHtmlBytes()) {
            throw exception(REPORT_CONTENT_TOO_LARGE);
        }
    }

    private String normalizeType(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(normalized)) throw exception(REPORT_TYPE_UNSUPPORTED, value);
        return normalized;
    }

    private String normalizeFormat(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!FORMATS.contains(normalized)) throw exception(REPORT_FORMAT_UNSUPPORTED, value);
        return normalized;
    }

    private String normalizeReportName(String value) {
        String normalized = normalizeText(value);
        if (value == null || normalized.isBlank() || normalized.length() > 128) {
            throw exception(REPORT_GENERATION_FAILED);
        }
        return normalized;
    }

    private static String normalizeText(String value) {
        return value == null ? "-" : value.replace('\0', ' ').replace('\r', ' ').replace('\n', ' ').replace('\t', ' ').trim();
    }

    private static String markdown(String value) {
        return normalizeText(value).replace("\\", "\\\\").replace("`", "\\`")
                .replace("[", "\\[").replace("]", "\\]").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String cell(String value) {
        return markdown(value).replace("|", "/");
    }

    private static int value(Integer value) { return value == null ? 0 : value; }
    private static String value(Long value) { return value == null ? "-" : value.toString(); }

    private static Long targetId(RpglemaCallRelationDO row) {
        return "PROGRAM".equals(row.getTargetKind()) ? row.getTargetProgramId() : row.getTargetProcedureId();
    }

    private static long unresolved(long total, Map<String, Long> counts) {
        return total - counts.getOrDefault("RESOLVED", 0L) - counts.getOrDefault("EXTERNAL", 0L);
    }

    private static void appendResolutionRow(StringBuilder md, String label, Map<String, Long> counts) {
        md.append("| ").append(label).append(" | ").append(counts.getOrDefault("RESOLVED", 0L)).append(" | ")
                .append(counts.getOrDefault("UNRESOLVED", 0L)).append(" | ")
                .append(counts.getOrDefault("AMBIGUOUS", 0L)).append(" | ").append(counts.getOrDefault("EXTERNAL", 0L)).append(" |\n");
    }

    private static void appendCounts(StringBuilder md, Map<String, Long> counts) {
        if (counts.isEmpty()) md.append("| 暂无数据 | 0 |\n");
        counts.forEach((name, count) -> md.append("| ").append(cell(name)).append(" | ").append(count).append(" |\n"));
    }

    private static void appendEmpty(StringBuilder md, Collection<?> rows, int columns) {
        if (!rows.isEmpty()) return;
        md.append("| 暂无数据 ");
        for (int index = 1; index < columns; index++) md.append("| - ");
        md.append("|\n");
    }

    private static String renderHtml(String title, String markdown) {
        StringBuilder html = new StringBuilder("<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\"><title>")
                .append(html(normalizeText(title))).append("</title></head><body>");
        boolean table = false;
        boolean list = false;
        for (String line : markdown.split("\\R", -1)) {
            if (line.startsWith("| ") && line.endsWith(" |")) {
                if (list) { html.append("</ul>"); list = false; }
                if (line.matches("\\|(?:\\s*:?-+:?\\s*\\|)+")) continue;
                List<String> cells = Arrays.stream(line.substring(1, line.length() - 1).split("\\|"))
                        .map(String::trim).toList();
                if (!table) {
                    html.append("<table><thead><tr>");
                    cells.forEach(cell -> html.append("<th>").append(html(cell)).append("</th>"));
                    html.append("</tr></thead><tbody>"); table = true;
                } else {
                    html.append("<tr>");
                    cells.forEach(cell -> html.append("<td>").append(html(cell)).append("</td>"));
                    html.append("</tr>");
                }
                continue;
            }
            if (table) { html.append("</tbody></table>"); table = false; }
            if (line.isBlank()) { if (list) { html.append("</ul>"); list = false; } continue; }
            if (line.startsWith("# ")) html.append("<h1>").append(html(line.substring(2))).append("</h1>");
            else if (line.startsWith("## ")) html.append("<h2>").append(html(line.substring(3))).append("</h2>");
            else if (line.startsWith("### ")) html.append("<h3>").append(html(line.substring(4))).append("</h3>");
            else if (line.startsWith("- ")) { if (!list) { html.append("<ul>"); list = true; }
                html.append("<li>").append(html(line.substring(2))).append("</li>"); }
            else if (line.startsWith("> ")) html.append("<blockquote>").append(html(line.substring(2))).append("</blockquote>");
            else html.append("<p>").append(html(line)).append("</p>");
        }
        if (list) html.append("</ul>");
        if (table) html.append("</tbody></table>");
        return html.append("</body></html>").toString();
    }

    private static String html(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 unavailable", error);
        }
    }

    private void registerRollbackCleanup(Path published) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) storage.deleteRecursivelyQuietly(published);
            }
        });
    }

    private record Facts(long programs, long procedures, long dbFiles, long dbFields,
                         long copies, long calls, long accesses, long dbRelations,
                         Map<String, Long> copyResolution, Map<String, Long> callResolution,
                         Map<String, Long> accessResolution, Map<String, Long> dbResolution,
                         Map<String, Long> callTypes, Map<String, Long> accessTypes,
                         List<RpglemaCallRelationDO> callEvidence,
                         List<RpglemaFileAccessRelationDO> accessEvidence,
                         List<RpglemaDbFileRelationDO> dbEvidence,
                         long rules, long risks, long migrationCount, long testCount,
                         long roadmapStageCount, long roadmapItemCount, long objectTagCount, long aiAttemptCount,
                         List<RpglemaMigrationSuggestionDO> migrations,
                         List<RpglemaTestSuggestionDO> tests,
                         List<RpglemaRoadmapStageDO> roadmapStages,
                         List<RpglemaRoadmapItemDO> roadmapItems,
                         List<RpglemaBusinessRuleCandidateDO> ruleCandidates,
                         List<RpglemaRiskCandidateDO> riskCandidates,
                         List<RpglemaAiGenerationRecordDO> aiRecords,
                         Map<Long, RpglemaBusinessRuleDecisionDO> ruleDecisions,
                         Map<Long, RpglemaRiskDecisionDO> riskDecisions) {}
    private record Rendered(String markdown, String html, int evidenceRows) {}
}
