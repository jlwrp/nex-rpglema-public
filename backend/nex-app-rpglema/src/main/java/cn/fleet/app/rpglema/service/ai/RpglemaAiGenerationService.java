package cn.fleet.app.rpglema.service.ai;

import cn.fleet.app.rpglema.config.RpglemaAiProperties;
import cn.fleet.app.rpglema.controller.admin.ai.vo.RpglemaAiConfirmReqVO;
import cn.fleet.app.rpglema.controller.admin.ai.vo.RpglemaAiGenerateReqVO;
import cn.fleet.app.rpglema.controller.admin.ai.vo.RpglemaAiStatusRespVO;
import cn.fleet.app.rpglema.dal.dataobject.ai.RpglemaAiGenerationRecordDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.mysql.ai.RpglemaAiGenerationRecordMapper;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProgramModelMapper;
import cn.fleet.app.rpglema.dal.mysql.planning.RpglemaMigrationSuggestionMapper;
import cn.fleet.app.rpglema.dal.mysql.planning.RpglemaRoadmapStageMapper;
import cn.fleet.app.rpglema.dal.mysql.planning.RpglemaTestSuggestionMapper;
import cn.fleet.app.rpglema.dal.mysql.risk.RpglemaRiskCandidateMapper;
import cn.fleet.app.rpglema.dal.mysql.rule.RpglemaBusinessRuleCandidateMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.util.json.JsonUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.http.HttpTimeoutException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.ANALYSIS_TASK_NOT_EXISTS;
import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.PROJECT_ACCESS_DENIED;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
public class RpglemaAiGenerationService {
    @Resource private RpglemaAiProperties properties;
    @Resource private RpglemaAiProvider provider;
    @Resource private RpglemaAiGenerationRecordMapper recordMapper;
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaProjectService projectService;
    @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaBusinessRuleCandidateMapper ruleMapper;
    @Resource private RpglemaRiskCandidateMapper riskMapper;
    @Resource private RpglemaMigrationSuggestionMapper migrationMapper;
    @Resource private RpglemaTestSuggestionMapper testMapper;
    @Resource private RpglemaRoadmapStageMapper roadmapStageMapper;

    public RpglemaAiStatusRespVO status(Long projectId, Long userId) {
        projectService.getProject(projectId, userId);
        return new RpglemaAiStatusRespVO(properties.isEnabled(), properties.getProvider(), properties.getModel(),
                properties.getApiKey() != null && !properties.getApiKey().isBlank(), properties.getTimeoutSeconds(),
                properties.getMaxInputChars(), properties.getMaxOutputChars());
    }

    public List<RpglemaAiGenerationRecordDO> records(Long projectId, Long taskId, Long userId) {
        requireTask(projectId, taskId, userId);
        return recordMapper.selectListByTaskId(taskId).stream().filter(i -> projectId.equals(i.getProjectId())).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public RpglemaAiGenerationRecordDO generate(Long projectId, RpglemaAiGenerateReqVO request, Long userId) {
        requireOwnerTask(projectId, request.getTaskId(), userId);
        return attempt(projectId, request.getTaskId(), request.getTargetType(), request.getTargetId(),
                request.getGenerationType(), request.getPromptSummary(), null);
    }

    @Transactional(rollbackFor = Exception.class)
    public RpglemaAiGenerationRecordDO retry(Long projectId, Long recordId, Long userId) {
        RpglemaAiGenerationRecordDO existing = requireRecord(projectId, recordId, userId, true);
        return attempt(projectId, existing.getTaskId(), existing.getTargetType(), existing.getTargetId(),
                existing.getGenerationType(), existing.getPromptSummary(), existing.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirm(Long projectId, Long recordId, RpglemaAiConfirmReqVO request, Long userId) {
        RpglemaAiGenerationRecordDO existing = requireRecord(projectId, recordId, userId, true);
        if (!"SUCCESS".equals(existing.getGenerationStatus())) throw new IllegalStateException("Only successful AI output can be confirmed");
        existing.setConfirmStatus(request.getConfirmStatus()); existing.setConfirmedBy(userId);
        existing.setConfirmedTime(LocalDateTime.now()); existing.setManualRemark(trim(request.getManualRemark()));
        recordMapper.updateById(existing);
    }

    private RpglemaAiGenerationRecordDO attempt(Long projectId, Long taskId, String targetType, Long targetId,
                                                String generationType, String summary, Long retryOfId) {
        RpglemaAiGenerationRecordDO record = new RpglemaAiGenerationRecordDO();
        record.setProjectId(projectId); record.setTaskId(taskId); record.setTargetType(targetType); record.setTargetId(targetId);
        record.setGenerationType(generationType); record.setModelProvider(properties.getProvider()); record.setModelName(properties.getModel());
        AiContext context = buildContext(projectId, taskId, targetType, targetId);
        record.setPromptSummary(summary); record.setSourceRefs(JsonUtils.toJsonString(context.sourceRefs()));
        record.setConfirmStatus("PENDING"); record.setRetryOfId(retryOfId);
        if (!properties.isEnabled()) {
            record.setGenerationStatus("DISABLED"); record.setErrorMessage("AI generation is disabled");
        } else {
            try {
                String prompt = buildPrompt(targetType, targetId, generationType, summary, context.text());
                String output = provider.generate(prompt);
                record.setGenerationStatus("SUCCESS");
                record.setOutputContent(output.substring(0, Math.min(output.length(), properties.getMaxOutputChars())));
            } catch (Exception ex) {
                record.setGenerationStatus(isTimeout(ex) ? "TIMEOUT" : "FAILED");
                record.setErrorMessage(safeMessage(ex));
            }
        }
        recordMapper.insert(record); return record;
    }

    private String buildPrompt(String targetType, Long targetId, String generationType, String summary, String taskContext) {
        String prompt = "RPGLE migration advisory task. Target=" + targetType + ":" + targetId
                + ", generation=" + generationType + ". Treat unknown facts as unknown and do not invent source behavior. "
                + "User request: " + trim(summary) + ". Task-bound facts: " + taskContext;
        return prompt.substring(0, Math.min(prompt.length(), properties.getMaxInputChars()));
    }

    private AiContext buildContext(Long projectId, Long taskId, String targetType, Long targetId) {
        List<Map<String, Object>> refs = new ArrayList<>();
        refs.add(ref("TASK", taskId));
        StringBuilder text = new StringBuilder("taskId=").append(taskId).append(",projectId=").append(projectId);
        appendFacts(text, refs, "PROGRAM", safe(programMapper.selectListByTaskId(taskId)).stream()
                        .filter(i -> projectId.equals(i.getProjectId()))
                        .filter(i -> !"PROGRAM".equals(targetType) || targetId == null || targetId.equals(i.getId())).toList(),
                i -> i.getId(), i -> "name=" + i.getProgramName() + ",type=" + i.getProgramType()
                        + ",entry=" + Boolean.TRUE.equals(i.getManualEntryFlag() != null ? i.getManualEntryFlag() : i.getInferredEntryFlag()));
        appendFacts(text, refs, "RULE", safe(ruleMapper.selectListByTaskId(taskId)).stream()
                        .filter(i -> projectId.equals(i.getProjectId()))
                        .filter(i -> !"PROGRAM".equals(targetType) || targetId == null || targetId.equals(i.getOwnerProgramId())).toList(),
                i -> i.getId(), i -> "no=" + i.getRuleNo() + ",type=" + i.getRuleType() + ",title=" + i.getRuleTitle()
                        + ",certainty=" + i.getCertainty());
        appendFacts(text, refs, "RISK", safe(riskMapper.selectListByTaskId(taskId)).stream()
                        .filter(i -> projectId.equals(i.getProjectId()))
                        .filter(i -> !"PROGRAM".equals(targetType) || targetId == null || targetId.equals(i.getOwnerProgramId())).toList(),
                i -> i.getId(), i -> "no=" + i.getRiskNo() + ",category=" + i.getRiskCategory() + ",level=" + i.getRiskLevel()
                        + ",title=" + i.getRiskTitle());
        appendFacts(text, refs, "MIGRATION", safe(migrationMapper.selectListByTaskId(taskId)).stream()
                        .filter(i -> projectId.equals(i.getProjectId()))
                        .filter(i -> targetId == null || !Objects.equals(targetType, i.getSourceType()) || targetId.equals(i.getSourceId())).toList(),
                i -> i.getId(), i -> "no=" + i.getSuggestionNo() + ",layer=" + i.getTargetLayer()
                        + ",class=" + i.getTargetClassName() + ",status=" + i.getConfirmStatus());
        appendFacts(text, refs, "TEST", safe(testMapper.selectListByTaskId(taskId)).stream()
                        .filter(i -> projectId.equals(i.getProjectId())).toList(),
                i -> i.getId(), i -> "no=" + i.getCaseNo() + ",type=" + i.getCaseType() + ",priority=" + i.getPriority()
                        + ",status=" + i.getConfirmStatus());
        appendFacts(text, refs, "ROADMAP_STAGE", safe(roadmapStageMapper.selectListByTaskId(taskId)).stream()
                        .filter(i -> projectId.equals(i.getProjectId())).toList(),
                i -> i.getId(), i -> "stage=" + i.getStageNo() + ",name=" + i.getStageName() + ",status=" + i.getStageStatus());
        return new AiContext(text.toString(), refs);
    }

    private static <T> void appendFacts(StringBuilder text, List<Map<String, Object>> refs, String type,
                                        List<T> values, Function<T, Long> id, Function<T, String> summary) {
        values.stream().limit(10).forEach(value -> {
            Long valueId = id.apply(value);
            refs.add(ref(type, valueId));
            text.append("\n").append(type).append(":").append(valueId).append("{").append(summary.apply(value)).append("}");
        });
    }
    private static Map<String, Object> ref(String type, Long id) {
        Map<String, Object> value = new LinkedHashMap<>(); value.put("type", type); value.put("id", id); return value;
    }
    private static <T> List<T> safe(List<T> values) { return values == null ? List.of() : values; }
    private record AiContext(String text, List<Map<String, Object>> sourceRefs) {}

    private RpglemaAiGenerationRecordDO requireRecord(Long projectId, Long recordId, Long userId, boolean owner) {
        RpglemaAiGenerationRecordDO record = recordMapper.selectById(recordId);
        if (record == null || !projectId.equals(record.getProjectId())) throw exception(ANALYSIS_TASK_NOT_EXISTS);
        if (owner) requireOwnerTask(projectId, record.getTaskId(), userId); else requireTask(projectId, record.getTaskId(), userId);
        return record;
    }
    private void requireOwnerTask(Long projectId, Long taskId, Long userId) {
        requireTask(projectId, taskId, userId);
        if (!projectService.isProjectOwnerOrAdmin(projectId, userId)) throw exception(PROJECT_ACCESS_DENIED);
    }
    private void requireTask(Long projectId, Long taskId, Long userId) {
        projectService.getProject(projectId, userId); RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        if (task == null || !projectId.equals(task.getProjectId())) throw exception(ANALYSIS_TASK_NOT_EXISTS);
    }
    private static boolean isTimeout(Throwable value) {
        for (Throwable current = value; current != null; current = current.getCause()) if (current instanceof HttpTimeoutException) return true;
        return false;
    }
    private String safeMessage(Exception ex) {
        String value = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        if (properties.getApiKey() != null && !properties.getApiKey().isBlank()) {
            value = value.replace(properties.getApiKey(), "***");
        }
        value = value.replaceAll("(?i)(authorization\\s*[:=]\\s*bearer\\s+)[^\\s,;]+", "$1***");
        return value.substring(0, Math.min(value.length(), 2000));
    }
    private static String trim(String value) { return value == null || value.isBlank() ? null : value.trim(); }
}
