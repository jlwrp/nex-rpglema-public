package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.framework.common.util.json.JsonUtils;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.*;

/** Task-scoped immutable evidence. Does not read current source storage or create database models. */
@Service
public class RpglemaFileStructureQueryService {
    @Resource private RpglemaAnalysisTaskService taskService;
    @Resource private RpglemaSourceParseResultMapper parseMapper;

    public record Entry(String sourceFileId, String name, String path, String type, String parserVersion,
                        String state, RpglemaStructureFacts facts, List<RpglemaLightParseResult.Diagnostic> diagnostics,
                        boolean truncated) {}
    public record Result(String state, List<Entry> files, boolean truncated) {}

    public Result query(Long projectId, Long taskId, Long userId) {
        if (taskId == null || taskId <= 0) throw new IllegalArgumentException("positive task id required");
        var task = taskService.getTask(projectId, taskId, userId);
        if (!Set.of("SUCCESS", "PARTIAL").contains(task.getTaskStatus())) return new Result("TASK_NOT_USABLE", List.of(), false);
        var rows = parseMapper.selectList(new LambdaQueryWrapperX<RpglemaSourceParseResultDO>()
                .eq(RpglemaSourceParseResultDO::getProjectId, projectId)
                .eq(RpglemaSourceParseResultDO::getTaskId, taskId)
                .in(RpglemaSourceParseResultDO::getObjectType, List.of("DDS_DSPF", "DDS_PRTF", "BND"))
                .orderByAsc(RpglemaSourceParseResultDO::getSourceFileId).last("LIMIT 101"));
        List<Entry> files = new ArrayList<>();
        for (var row : rows.stream().limit(100).toList()) {
            if (!Objects.equals(projectId, row.getProjectId()) || !Objects.equals(taskId, row.getTaskId())) continue;
            RpglemaLightParseResult parsed = null;
            if ("SUCCESS".equals(row.getParseStatus()) && row.getResultJson() != null
                    && row.getResultJson().length() <= 2 * 1024 * 1024 && RpglemaParserSnapshots.valid(row)) {
                parsed = JsonUtils.parseObjectQuietly(row.getResultJson(), RpglemaLightParseResult.class);
                if (parsed == null || !Objects.equals(row.getFactCount(), parsed.factCount())) parsed = null;
            }
            String state = "REANALYSIS_REQUIRED";
            RpglemaStructureFacts facts = null;
            List<RpglemaLightParseResult.Diagnostic> diagnostics = List.of();
            String path = null; boolean truncated = false;
            if (parsed != null && java.util.Set.of("LIGHT-10", "LIGHT-11", "LIGHT-12").contains(java.util.Objects.toString(row.getParserVersion(), "")) && parsed.getStructureFacts() != null) {
                facts = parsed.getStructureFacts(); path = parsed.getSourceRelativePath();
                state = parsed.getDiagnosticCount() == 0 ? "AVAILABLE" : "PARTIAL";
                diagnostics = parsed.getDiagnostics().stream().limit(128).toList();
                truncated = facts.getRecords().size() > 250 || facts.getFields().size() > 250 || facts.getBindings().size() > 250;
                facts.setRecords(facts.getRecords().stream().limit(250).toList());
                facts.setFields(facts.getFields().stream().limit(250).toList());
                facts.setBindings(facts.getBindings().stream().limit(250).toList());
            }
            files.add(new Entry(String.valueOf(row.getSourceFileId()), row.getObjectName(), path, row.getObjectType(),
                    row.getParserVersion(), state, facts, diagnostics, truncated));
        }
        return new Result("AVAILABLE", files, rows.size() > 100);
    }
}
