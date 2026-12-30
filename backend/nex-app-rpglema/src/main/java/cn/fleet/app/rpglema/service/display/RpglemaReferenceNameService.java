package cn.fleet.app.rpglema.service.display;

import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceFileMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaUploadBatchMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageEvidenceMapper;
import cn.fleet.app.rpglema.dal.mysql.rule.RpglemaBusinessRuleCandidateMapper;
import cn.fleet.app.rpglema.dal.mysql.risk.RpglemaRiskCandidateMapper;
import cn.fleet.app.rpglema.dal.mysql.planning.*;
import cn.fleet.app.rpglema.dal.mysql.report.RpglemaReportMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.stereotype.Service;
import java.util.*;

/** Enriches already-authorized response rows only. Never accepts a client lookup request.
 * Each entity kind/task is resolved in a single bounded IN query; tenant filtering remains
 * in MyBatis, with project/task restrictions applied in SQL and checked again in memory.
 */
@Service
public class RpglemaReferenceNameService {
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaSourceFileMapper sourceMapper;
    @Resource private RpglemaUploadBatchMapper batchMapper;
    @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaProcedureModelMapper procedureMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper;
    @Resource private RpglemaDbFieldModelMapper fieldMapper;
    @Resource private RpglemaLineageEvidenceMapper lineageMapper;
    @Resource private RpglemaBusinessRuleCandidateMapper ruleMapper;
    @Resource private RpglemaRiskCandidateMapper riskMapper;
    @Resource private RpglemaMigrationSuggestionMapper migrationMapper;
    @Resource private RpglemaTestSuggestionMapper testMapper;
    @Resource private RpglemaRoadmapStageMapper stageMapper;
    @Resource private RpglemaReportMapper reportMapper;

    @Resource private RpglemaSourceParseResultMapper parseMapper;
    @Resource private RpglemaCopyRelationMapper copyMapper;
    @Resource private RpglemaCallRelationMapper callMapper;
    @Resource private RpglemaFileAccessRelationMapper accessMapper;
    @Resource private RpglemaDbFileRelationMapper relationMapper;
    private static final Map<String, String> REFERENCES = Map.ofEntries(
            Map.entry("taskId", "TASK"), Map.entry("sourceFileId", "SOURCE"),
            Map.entry("targetSourceFileId", "SOURCE"), Map.entry("uploadBatchId", "BATCH"),
            Map.entry("ownerProgramId", "PROGRAM"), Map.entry("callerProgramId", "PROGRAM"),
            Map.entry("targetProgramId", "PROGRAM"), Map.entry("ownerProcedureId", "PROCEDURE"),
            Map.entry("callerProcedureId", "PROCEDURE"), Map.entry("targetProcedureId", "PROCEDURE"),
            Map.entry("sourceDbFileId", "DB_FILE"), Map.entry("targetDbFileId", "DB_FILE"),
            Map.entry("resolvedDbFileId", "DB_FILE"), Map.entry("resolvedDbFieldId", "FIELD"),
            Map.entry("lineageEvidenceId", "LINEAGE"));
    private record Bucket(String kind, Long taskId) {}
    private record Reference(BeanWrapper row, String property, Long id, Bucket bucket) {}

    public <T> T enrich(Long projectId, T result) {
        List<?> rows = result instanceof PageResult<?> page ? page.getList()
                : result instanceof List<?> list ? list : result == null ? List.of() : List.of(result);
        List<Reference> references = new ArrayList<>();
        Map<BeanWrapper, Map<String, String>> labels = new IdentityHashMap<>();
        Map<Bucket, Set<Long>> requests = new LinkedHashMap<>();
        for (Object row : rows) {
            if (!(row instanceof RpglemaReadableResponse readable)) continue;
            BeanWrapper bean = new BeanWrapperImpl(row);
            Map<String, String> names = new LinkedHashMap<>();
            readable.setReferenceNames(names);
            labels.put(bean, names);
            Long referencedTaskId = number(bean, "taskId");
            Long taskId = referencedTaskId == null && bean.isReadableProperty("taskNo")
                    ? number(bean, "id") : referencedTaskId;
            if (taskId == null) continue;
            Map<String, String> mappings = new LinkedHashMap<>(REFERENCES);
            if (bean.isReadableProperty("targetType")) mappings.put("targetId", string(bean, "targetType"));
            if (bean.isReadableProperty("evidenceType")) {
                String kind = string(bean, "evidenceType");
                mappings.put("evidenceId", Set.of("BUSINESS_RULE", "RULE_CANDIDATE").contains(kind == null ? "" : kind) ? "RULE"
                        : "LINEAGE_EVIDENCE".equals(kind) ? "LINEAGE" : kind);
            }
            mappings.forEach((property, kind) -> {
                Long id = number(bean, property);
                if (id == null || kind == null) return;
                // Project-level metadata can be shared across the task groups on a report page.
                Bucket bucket = new Bucket(kind, Set.of("TASK", "SOURCE", "BATCH").contains(kind) ? null : taskId);
                references.add(new Reference(bean, property, id, bucket));
                requests.computeIfAbsent(bucket, ignored -> new LinkedHashSet<>()).add(id);
            });
        }
        Map<Bucket, Map<Long, String>> resolved = new HashMap<>();
        requests.forEach((bucket, ids) -> resolved.put(bucket, resolve(projectId, bucket, ids)));
        for (Reference reference : references) {
            String label = resolved.get(reference.bucket()).get(reference.id());
            if (label != null && !label.isBlank()) labels.get(reference.row()).put(reference.property(), label);
        }
        return result;
    }

    private Map<Long, String> resolve(Long projectId, Bucket bucket, Set<Long> ids) {
        return switch (bucket.kind()) {
            case "TASK" -> lookup(taskMapper, projectId, bucket, ids, false, "taskName", "taskNo");
            case "SOURCE" -> lookup(sourceMapper, projectId, bucket, ids, false, "relativePath");
            case "BATCH" -> lookup(batchMapper, projectId, bucket, ids, false, "batchNo", "originalFileName");
            case "PROGRAM" -> lookup(programMapper, projectId, bucket, ids, true, "programName", "sourceRelativePath");
            case "PROCEDURE" -> lookup(procedureMapper, projectId, bucket, ids, true, "procedureName");
            case "DB_FILE" -> lookup(dbFileMapper, projectId, bucket, ids, true, "objectName");
            case "FIELD" -> lookup(fieldMapper, projectId, bucket, ids, true, "fieldName");
            case "LINEAGE" -> lookup(lineageMapper, projectId, bucket, ids, true, "relationType", "sourceName", "targetName", "startLine");
            case "RULE" -> lookup(ruleMapper, projectId, bucket, ids, true, "ruleNo", "ruleTitle");
            case "RISK" -> lookup(riskMapper, projectId, bucket, ids, true, "riskNo", "riskTitle");
            case "MIGRATION" -> lookup(migrationMapper, projectId, bucket, ids, true, "suggestionNo", "sourceName");
            case "TEST" -> lookup(testMapper, projectId, bucket, ids, true, "caseNo", "caseName");
            case "ROADMAP" -> lookup(stageMapper, projectId, bucket, ids, true, "stageName");
            case "REPORT" -> lookup(reportMapper, projectId, bucket, ids, true, "reportName", "reportNo");
            case "PARSE_RESULT" -> lookup(parseMapper, projectId, bucket, ids, true, "objectName", "parseStatus");
            case "COPY_RELATION" -> lookup(copyMapper, projectId, bucket, ids, true, "referenceName", "sourceLine");
            case "CALL_RELATION" -> lookup(callMapper, projectId, bucket, ids, true, "callName", "sourceLine");
            case "FILE_ACCESS" -> lookup(accessMapper, projectId, bucket, ids, true, "objectName", "operation", "sourceLine");
            case "DB_FILE_RELATION" -> lookup(relationMapper, projectId, bucket, ids, true, "referenceName", "relationType", "sourceLine");
            default -> Map.of();
        };
    }

    private <T> Map<Long, String> lookup(BaseMapperX<T> mapper, Long projectId, Bucket bucket,
            Set<Long> ids, boolean taskScoped, String... properties) {
        QueryWrapper<T> query = new QueryWrapper<T>().eq("project_id", projectId).in("id", ids);
        if (taskScoped) query.eq("task_id", bucket.taskId());
        Map<Long, String> names = new HashMap<>();
        for (T entity : mapper.selectList(query)) {
            BeanWrapper bean = new BeanWrapperImpl(entity);
            Long id = number(bean, "id");
            if (!Objects.equals(projectId, number(bean, "projectId")) || !ids.contains(id)
                    || taskScoped && !Objects.equals(bucket.taskId(), number(bean, "taskId"))) continue;
            List<String> parts = new ArrayList<>();
            for (String property : properties) {
                String value = string(bean, property);
                if (value != null && !value.isBlank()) parts.add(value);
            }
            if (!parts.isEmpty()) names.put(id, String.join(" / ", parts));
        }
        return names;
    }
    private static Long number(BeanWrapper bean, String property) {
        Object value = bean.isReadableProperty(property) ? bean.getPropertyValue(property) : null;
        return value instanceof Long id ? id : null;
    }
    private static String string(BeanWrapper bean, String property) {
        Object value = bean.isReadableProperty(property) ? bean.getPropertyValue(property) : null;
        return value == null ? null : value.toString();
    }
}
