package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.config.RpglemaStorageProperties;
import cn.fleet.app.rpglema.config.analysis.RpglemaAnalysisProperties;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskLogDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskLogMapper;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceFileMapper;
import cn.fleet.app.rpglema.enums.analysis.RpglemaAnalysisTaskStatus;
import cn.fleet.app.rpglema.enums.project.RpglemaProjectStatus;
import cn.fleet.app.rpglema.enums.source.RpglemaSourceParseStatus;
import cn.fleet.app.rpglema.storage.RpglemaSourceStorage;
import cn.fleet.app.rpglema.service.lineage.RpglemaLineageProjectionOutcome;
import cn.fleet.app.rpglema.service.lineage.RpglemaLineageProjectionService;
import cn.fleet.app.rpglema.service.model.RpglemaModelProjectionOutcome;
import cn.fleet.app.rpglema.service.model.RpglemaModelProjectionService;
import cn.fleet.app.rpglema.service.relation.RpglemaRelationProjectionOutcome;
import cn.fleet.app.rpglema.service.relation.RpglemaRelationProjectionService;
import cn.fleet.app.rpglema.service.rule.RpglemaBusinessRuleProjectionOutcome;
import cn.fleet.app.rpglema.service.rule.RpglemaBusinessRuleProjectionService;
import cn.fleet.app.rpglema.service.risk.RpglemaRiskProjectionOutcome;
import cn.fleet.app.rpglema.service.risk.RpglemaRiskProjectionService;
import cn.fleet.app.rpglema.service.semantic.RpglemaSemanticCaptureOutcome;
import cn.fleet.app.rpglema.service.semantic.RpglemaSemanticSnapshotService;
import cn.fleet.framework.common.util.json.JsonUtils;
import cn.fleet.framework.common.exception.ServiceException;
import cn.fleet.framework.tenant.core.util.TenantUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.ANALYSIS_SOURCE_EMPTY;
import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.ANALYSIS_BATCH_SOURCE_UNAVAILABLE;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Component
@Slf4j
public class RpglemaAnalysisTaskRunner {
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaAnalysisTaskLogMapper logMapper;
    @Resource private RpglemaSourceParseResultMapper parseResultMapper;
    @Resource private RpglemaSourceFileMapper sourceFileMapper;
    @Resource private RpglemaProjectMapper projectMapper;
    @Resource private RpglemaSourceStorage storage;
    @Resource private RpglemaStorageProperties storageProperties;
    @Resource private RpglemaAnalysisProperties analysisProperties;
    @Resource private RpglemaLightSourceParser parser;
    @Resource private RpglemaModelProjectionService modelProjectionService;
    @Resource private RpglemaRelationProjectionService relationProjectionService;
    @Resource private RpglemaSemanticSnapshotService semanticSnapshotService;
    @Resource private RpglemaLineageProjectionService lineageProjectionService;
    @Resource private RpglemaBusinessRuleProjectionService businessRuleProjectionService;
    @Resource private RpglemaRiskProjectionService riskProjectionService;

    @Async("rpglemaAnalysisExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onTaskCreated(RpglemaAnalysisTaskCreatedEvent event) {
        TenantUtils.execute(event.tenantId(), () -> run(event.taskId()));
    }

    void run(Long taskId) {
        RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        if (task == null || !RpglemaAnalysisTaskStatus.PENDING.equals(task.getTaskStatus())) return;
        LocalDateTime started = LocalDateTime.now();
        try {
            updateTask(task, RpglemaAnalysisTaskStatus.RUNNING, 10, "准备分析", started);
            updateProject(task.getProjectId(), RpglemaProjectStatus.ANALYZING, task, false, null);
            addLog(task, null, "INFO", "PREPARING", "开始准备分析任务", null);
            List<RpglemaSourceFileDO> files = task.getUploadBatchId() == null
                    ? sourceFileMapper.selectListByProjectId(task.getProjectId())
                    : sourceFileMapper.selectListByProjectIdAndUploadBatchId(task.getProjectId(), task.getUploadBatchId());
            if (files.isEmpty()) throw exception(task.getUploadBatchId() == null
                    ? ANALYSIS_SOURCE_EMPTY : ANALYSIS_BATCH_SOURCE_UNAVAILABLE);
            if (task.getUploadBatchId() != null && task.getTotalFileCount() != null
                    && task.getTotalFileCount() > 0 && task.getTotalFileCount() != files.size())
                throw exception(ANALYSIS_BATCH_SOURCE_UNAVAILABLE);
            task.setTotalFileCount(files.size());
            updateTask(task, RpglemaAnalysisTaskStatus.RUNNING, 30, "加载源码", started);
            addLog(task, null, "INFO", "SCANNING", "已加载 " + files.size() + " 个源码文件", null);

            Set<Long> successSourceIds = new LinkedHashSet<>();
            Set<Long> partialSourceIds = new LinkedHashSet<>();
            Set<Long> failedSourceIds = new LinkedHashSet<>();
            RpglemaCopyContext copyContext = new RpglemaCopyContext(files, this::readCopySource, parser,
                    analysisProperties.getMaxFactsPerFile(), storageProperties.getMaxEntryBytes());
            for (int index = 0; index < files.size(); index++) {
                RpglemaSourceFileDO file = files.get(index);
                FileOutcome outcome = parseFile(task, file, copyContext);
                if (outcome == FileOutcome.SUCCESS) successSourceIds.add(file.getId());
                else if (outcome == FileOutcome.PARTIAL) partialSourceIds.add(file.getId());
                else failedSourceIds.add(file.getId());
                int progress = 30 + (int) Math.floor((index + 1) * 60.0 / files.size());
                updateTask(task, RpglemaAnalysisTaskStatus.RUNNING, progress, "轻量解析", started);
            }
            updateTask(task, RpglemaAnalysisTaskStatus.RUNNING, 92, "模型投影", started);
            addLog(task, null, "INFO", "MODEL_PROJECTING", "开始投影程序与数据库模型", null);
            RpglemaModelProjectionOutcome projection = modelProjectionService.project(task);
            for (RpglemaModelProjectionOutcome.Diagnostic diagnostic : projection.diagnostics()) {
                addProjectionLog(task, diagnostic.sourceFileId(), diagnostic.code());
            }
            partialSourceIds.addAll(projection.partialSourceIds());
            addLog(task, null, projection.partialSourceCount() == 0 ? "INFO" : "WARN", "MODEL_PROJECTING",
                    "程序与数据库模型投影完成", "PROGRAM=" + projection.programCount()
                            + ",PROCEDURE=" + projection.procedureCount() + ",DB_FILE="
                            + projection.dbFileCount() + ",DB_FIELD=" + projection.dbFieldCount());
            updateTask(task, RpglemaAnalysisTaskStatus.RUNNING, 96, "关系投影", started);
            addLog(task, null, "INFO", "RELATION_PROJECTING", "开始投影源码关系", null);
            RpglemaRelationProjectionOutcome relations = relationProjectionService.project(task);
            relations.diagnostics().forEach(item -> addRelationProjectionLog(task, item.sourceFileId(), item.code()));
            partialSourceIds.addAll(relations.partialSourceIds());
            addLog(task, null, relations.partialSourceIds().isEmpty() ? "INFO" : "WARN", "RELATION_PROJECTING",
                    "源码关系投影完成", "COPY=" + relations.copyRelationCount() + ",CALL="
                            + relations.callRelationCount() + ",FILE_ACCESS=" + relations.fileAccessRelationCount()
                            + ",DB_FILE=" + relations.dbFileRelationCount());
            updateTask(task, RpglemaAnalysisTaskStatus.RUNNING, 98, "字段血缘投影", started);
            addLog(task, null, "INFO", "LINEAGE_PROJECTING", "开始投影字段血缘证据", null);
            RpglemaLineageProjectionOutcome lineage = lineageProjectionService.project(task);
            lineage.diagnostics().forEach(item -> addLineageProjectionLog(task, item.sourceFileId(), item.code()));
            partialSourceIds.addAll(lineage.partialSourceIds());
            addLog(task, null, lineage.partialSourceIds().isEmpty() ? "INFO" : "WARN", "LINEAGE_PROJECTING",
                    "字段血缘证据投影完成", "SNAPSHOT=" + lineage.semanticSnapshotCount()
                            + ",DATA_FLOW=" + (lineage.assignCount() + lineage.computeCount()
                            + lineage.paramCount() + lineage.outputCount()) + ",CONTROL="
                            + lineage.conditionCount() + ",FIELD_USE=" + lineage.fieldUseCount()
                            + ",DATA_WRITE=" + lineage.dataWriteCount());
            updateTask(task, RpglemaAnalysisTaskStatus.RUNNING, 99, "业务规则投影", started);
            addLog(task, null, "INFO", "RULE_PROJECTING", "开始生成业务规则候选", null);
            RpglemaBusinessRuleProjectionOutcome rules = businessRuleProjectionService.project(task);
            addLog(task, null, "INFO", "RULE_PROJECTING", "业务规则候选生成完成",
                    "CANDIDATE=" + rules.candidateCount());
            updateTask(task, RpglemaAnalysisTaskStatus.RUNNING, 99, "风险评估", started);
            addLog(task, null, "INFO", "RISK_PROJECTING", "开始生成风险评估快照", null);
            RpglemaRiskProjectionOutcome risks = riskProjectionService.project(task);
            addLog(task, null, "INFO", "RISK_PROJECTING", "风险评估快照生成完成",
                    "RISK=" + risks.riskCount() + ",SCORE=" + risks.riskScore());
            successSourceIds.removeAll(partialSourceIds);
            partialSourceIds.removeAll(failedSourceIds);
            if (successSourceIds.size() + partialSourceIds.size() + failedSourceIds.size() != files.size()) {
                throw new IllegalStateException("analysis source count invariant violated");
            }
            finishTask(task, started, successSourceIds.size(), partialSourceIds.size(), failedSourceIds.size(),
                    risks.riskScore());
        } catch (Throwable error) {
            log.error("[run][analysis task({}) failed with {}]", taskId, error.getClass().getSimpleName());
            failTask(task, started, error);
        }
    }

    private FileOutcome parseFile(RpglemaAnalysisTaskDO task, RpglemaSourceFileDO file, RpglemaCopyContext copyContext) {
        String effectiveType = file.getManualFileType() == null ? file.getFileType() : file.getManualFileType();
        if (file.getManualFileType() == null && "OTHER".equals(effectiveType)) {
            String path=java.util.Objects.toString(file.getRelativePath(), "").toLowerCase(java.util.Locale.ROOT);
            if (path.endsWith(".c") || path.endsWith(".c.txt")) effectiveType="C";
            else if(path.endsWith(".h") || path.endsWith(".h.txt")) effectiveType="C_HEADER";
            else if(path.endsWith(".bnd") || path.endsWith(".bnd.txt")) effectiveType="BND";
        }
        if (!parser.supports(effectiveType)) {
            persistFailure(task, file, "UNSUPPORTED", "UNSUPPORTED_TYPE");
            updateSourceStatus(file, RpglemaSourceParseStatus.UNSUPPORTED, "当前解析器不支持该源码类型");
            addLog(task, file, "WARN", "PARSING", "跳过不支持的源码类型", effectiveType);
            return FileOutcome.PARTIAL;
        }
        boolean lightSnapshotPersisted = false;
        try {
            Path path = storage.resolveObjectKey(file.getStorageObjectKey());
            long size = Files.size(path);
            if (size > storageProperties.getMaxEntryBytes()) throw new IllegalStateException("source size limit");
            byte[] bytes = Files.readAllBytes(path);
            if (file.getChecksum() == null || !file.getChecksum().equalsIgnoreCase(RpglemaCopyContext.hash(bytes)))
                throw new IllegalStateException("source checksum mismatch");
            String content = decode(bytes, file.getEncoding());
            RpglemaLightParseResult parsed = parser.parse(effectiveType, objectName(file), content,
                    analysisProperties.getMaxFactsPerFile());
            parsed.setSourceRelativePath(file.getRelativePath());
            parsed.setSourceModule(file.getModuleName());
            parsed.setSourceLibraryName(file.getLibraryName());
            parsed.getPrototypes().forEach(p -> p.setSourcePath(file.getRelativePath()));
            if (!parsed.getPrototypes().isEmpty()) RpglemaAssetFacts.bindCalls(content, parsed);
            copyContext.enhance(file, parsed, content);
            String json = JsonUtils.toJsonString(parsed);
            if (json.getBytes(StandardCharsets.UTF_8).length > analysisProperties.getMaxResultJsonBytes()) {
                throw new RpglemaLightSourceParser.FactLimitExceededException();
            }
            RpglemaSourceParseResultDO result = baseResult(task, file, "SUCCESS");
            result.setParserVersion(RpglemaLightSourceParser.VERSION);
            result.setObjectName(parsed.getObjectName());
            result.setObjectType(parsed.getObjectType());
            result.setFactCount(parsed.factCount());
            result.setDiagnosticCount(parsed.getDiagnosticCount());
            result.setResultDigest(cn.fleet.app.rpglema.service.analysis.RpglemaParserSnapshots.digest(json));
            result.setResultJson(json);
            parseResultMapper.insert(result);
            lightSnapshotPersisted = true;
            updateSourceStatus(file, RpglemaSourceParseStatus.PARSED, null);
            if (semanticSnapshotService.supports(effectiveType) && parsed.isProgramModelEligible()) {
                RpglemaSemanticCaptureOutcome semantic = semanticSnapshotService.capture(task, file, result, content);
                if (!semantic.complete()) {
                    addLog(task, file, "WARN", "SEMANTIC_EXTRACTING", "语义证据提取不完整",
                            semantic.diagnosticCode());
                    return FileOutcome.PARTIAL;
                }
            }
            if ("IDENTIFICATION_ONLY".equals(parsed.getAnalysisScope())) {
                updateSourceStatus(file,RpglemaSourceParseStatus.PARSED,"仅识别C资产或声明，未开展语义和血缘分析");
                return FileOutcome.PARTIAL;
            }
            return parsed.getDiagnosticCount() > 0 ? FileOutcome.PARTIAL : FileOutcome.SUCCESS;
        } catch (RpglemaLightSourceParser.FactLimitExceededException error) {
            persistFailure(task, file, "PARTIAL", "RESULT_LIMIT");
            updateSourceStatus(file, RpglemaSourceParseStatus.FAILED, "解析结果超过安全限制");
            addLog(task, file, "WARN", "PARSING", "源码解析结果超过安全限制", null);
            return FileOutcome.PARTIAL;
        } catch (Exception error) {
            if (lightSnapshotPersisted) {
                addLog(task, file, "ERROR", "SEMANTIC_EXTRACTING", "语义证据提取失败",
                        error.getClass().getSimpleName());
                return FileOutcome.PARTIAL;
            }
            persistFailure(task, file, "FAILED", error.getClass().getSimpleName());
            updateSourceStatus(file, RpglemaSourceParseStatus.FAILED, "源码解析失败");
            addLog(task, file, "ERROR", "PARSING", "源码解析失败", error.getClass().getSimpleName());
            return FileOutcome.FAILED;
        }
    }

    private RpglemaCopyContext.Source readCopySource(RpglemaSourceFileDO file) {
        String type = file.getManualFileType() == null ? file.getFileType() : file.getManualFileType();
        if (!Set.of("RPGLE", "SQLRPGLE", "COPY").contains(type)) return null;
        try {
            Path path = storage.resolveObjectKey(file.getStorageObjectKey());
            if (Files.size(path) > storageProperties.getMaxEntryBytes()) return null;
            byte[] bytes = Files.readAllBytes(path);
            if (file.getChecksum() == null || !file.getChecksum().equalsIgnoreCase(RpglemaCopyContext.hash(bytes))) return null;
            String content = decode(bytes, file.getEncoding());
            var parsed = parser.parse(type, objectName(file), content, analysisProperties.getMaxFactsPerFile());
            parsed.setSourceRelativePath(file.getRelativePath()); parsed.setSourceModule(file.getModuleName());
            parsed.setSourceLibraryName(file.getLibraryName());
            parsed.getPrototypes().forEach(p -> p.setSourcePath(file.getRelativePath()));
            return new RpglemaCopyContext.Source(file, content, parsed);
        } catch (Exception error) { return null; }
    }

    private void finishTask(RpglemaAnalysisTaskDO task, LocalDateTime started, int success, int partial, int failed,
                            BigDecimal riskScore) {
        int total = task.getTotalFileCount();
        String status = partial > 0 || failed > 0 ? RpglemaAnalysisTaskStatus.PARTIAL
                : RpglemaAnalysisTaskStatus.SUCCESS;
        task.setTaskStatus(status);
        task.setProgress(100);
        task.setCurrentStage("完成");
        task.setSuccessFileCount(success);
        task.setPartialFileCount(partial);
        task.setFailedFileCount(failed);
        task.setCompletenessScore(BigDecimal.valueOf(success * 100.0 / total).setScale(2, RoundingMode.HALF_UP));
        task.setEndTime(LocalDateTime.now());
        task.setDurationMs(Duration.between(started, task.getEndTime()).toMillis());
        taskMapper.updateById(task);
        addLog(task, null, RpglemaAnalysisTaskStatus.PARTIAL.equals(status) ? "WARN" : "INFO", "COMPLETED",
                RpglemaAnalysisTaskStatus.PARTIAL.equals(status) ? "任务部分完成" : "任务执行成功", null);
        updateProject(task.getProjectId(), RpglemaAnalysisTaskStatus.PARTIAL.equals(status)
                ? RpglemaProjectStatus.PARTIAL : RpglemaProjectStatus.ANALYZED, task, true, riskScore);
    }

    private void failTask(RpglemaAnalysisTaskDO task, LocalDateTime started, Throwable error) {
        task.setTaskStatus(RpglemaAnalysisTaskStatus.FAILED);
        task.setProgress(Math.min(99, task.getProgress() == null ? 0 : task.getProgress()));
        task.setCurrentStage("执行失败");
        task.setEndTime(LocalDateTime.now());
        task.setDurationMs(Duration.between(started, task.getEndTime()).toMillis());
        String message = "分析执行失败：" + error.getClass().getSimpleName();
        if (error instanceof ServiceException business && (ANALYSIS_SOURCE_EMPTY.getCode().equals(business.getCode())
                || ANALYSIS_BATCH_SOURCE_UNAVAILABLE.getCode().equals(business.getCode()))) message = business.getMessage();
        task.setErrorMessage(message);
        taskMapper.updateById(task);
        addLog(task, null, "ERROR", "FAILED", message, error.getClass().getSimpleName());
        updateProject(task.getProjectId(), RpglemaProjectStatus.FAILED, task, true, null);
    }

    private RpglemaSourceParseResultDO baseResult(RpglemaAnalysisTaskDO task, RpglemaSourceFileDO file,
                                                   String status) {
        RpglemaSourceParseResultDO result = new RpglemaSourceParseResultDO();
        result.setProjectId(task.getProjectId());
        result.setTaskId(task.getId());
        result.setSourceFileId(file.getId());
        result.setUploadBatchId(file.getUploadBatchId());
        result.setParserVersion(RpglemaLightSourceParser.VERSION);
        result.setParseStatus(status);
        result.setObjectName(objectName(file));
        result.setObjectType(file.getManualFileType() == null ? file.getFileType() : file.getManualFileType());
        result.setSourceChecksum(file.getChecksum());
        result.setFactCount(0);
        result.setDiagnosticCount("SUCCESS".equals(status) ? 0 : 1);
        return result;
    }

    private void persistFailure(RpglemaAnalysisTaskDO task, RpglemaSourceFileDO file, String status, String code) {
        RpglemaSourceParseResultDO result = baseResult(task, file, status);
        result.setErrorMessage(code);
        parseResultMapper.insert(result);
    }

    private void updateSourceStatus(RpglemaSourceFileDO file, String status, String message) {
        RpglemaSourceFileDO update = new RpglemaSourceFileDO();
        update.setId(file.getId());
        update.setParseStatus(status);
        update.setParseMessage(message);
        sourceFileMapper.updateById(update);
    }

    private void updateTask(RpglemaAnalysisTaskDO task, String status, int progress, String stage,
                            LocalDateTime started) {
        task.setTaskStatus(status);
        task.setProgress(progress);
        task.setCurrentStage(stage);
        if (task.getStartTime() == null) task.setStartTime(started);
        taskMapper.updateById(task);
    }

    private void updateProject(Long projectId, String status, RpglemaAnalysisTaskDO task, boolean terminal,
                               BigDecimal riskScore) {
        RpglemaProjectDO project = new RpglemaProjectDO();
        project.setId(projectId);
        project.setProjectStatus(status);
        if (terminal) {
            project.setLatestTaskId(task.getId());
            project.setLatestAnalysisTime(task.getEndTime());
            project.setCompletenessScore(task.getCompletenessScore());
            project.setRiskScore(riskScore);
        }
        projectMapper.updateById(project);
    }

    private void addLog(RpglemaAnalysisTaskDO task, RpglemaSourceFileDO file, String level,
                        String stage, String message, String detail) {
        RpglemaAnalysisTaskLogDO item = new RpglemaAnalysisTaskLogDO();
        item.setProjectId(task.getProjectId());
        item.setTaskId(task.getId());
        item.setSourceFileId(file == null ? null : file.getId());
        item.setLogLevel(level);
        item.setStage(stage);
        item.setMessage(message);
        item.setDetail(detail);
        logMapper.insert(item);
    }

    private void addProjectionLog(RpglemaAnalysisTaskDO task, Long sourceFileId, String code) {
        RpglemaAnalysisTaskLogDO item = new RpglemaAnalysisTaskLogDO();
        item.setProjectId(task.getProjectId());
        item.setTaskId(task.getId());
        item.setSourceFileId(sourceFileId);
        item.setLogLevel("WARN");
        item.setStage("MODEL_PROJECTING");
        item.setMessage("源码模型投影不完整");
        item.setDetail(code);
        logMapper.insert(item);
    }

    private void addRelationProjectionLog(RpglemaAnalysisTaskDO task, Long sourceFileId, String code) {
        RpglemaAnalysisTaskLogDO item = new RpglemaAnalysisTaskLogDO();
        item.setProjectId(task.getProjectId());
        item.setTaskId(task.getId());
        item.setSourceFileId(sourceFileId);
        item.setLogLevel("WARN");
        item.setStage("RELATION_PROJECTING");
        item.setMessage("源码关系投影不完整");
        item.setDetail(code);
        logMapper.insert(item);
    }

    private void addLineageProjectionLog(RpglemaAnalysisTaskDO task, Long sourceFileId, String code) {
        RpglemaAnalysisTaskLogDO item = new RpglemaAnalysisTaskLogDO();
        item.setProjectId(task.getProjectId());
        item.setTaskId(task.getId());
        item.setSourceFileId(sourceFileId);
        item.setLogLevel("WARN");
        item.setStage("LINEAGE_PROJECTING");
        item.setMessage("字段血缘证据投影不完整");
        item.setDetail(code);
        logMapper.insert(item);
    }

    private String decode(byte[] bytes, String encoding) throws CharacterCodingException {
        Charset charset = Charset.forName(encoding == null || encoding.isBlank() ? "UTF-8" : encoding);
        return charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
    }

    private String objectName(RpglemaSourceFileDO file) {
        return file.getMemberName() == null || file.getMemberName().isBlank() ? file.getFileName() : file.getMemberName();
    }

    private enum FileOutcome { SUCCESS, PARTIAL, FAILED }
}
