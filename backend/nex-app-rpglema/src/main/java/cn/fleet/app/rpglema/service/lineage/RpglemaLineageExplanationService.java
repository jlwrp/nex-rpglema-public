package cn.fleet.app.rpglema.service.lineage;

import cn.fleet.app.rpglema.controller.admin.lineage.vo.RpglemaLineageEvidenceRespVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageEvidenceDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper;
import cn.fleet.app.rpglema.service.analysis.RpglemaLightParseResult;
import cn.fleet.app.rpglema.service.analysis.RpglemaParserSnapshots;
import cn.fleet.framework.common.util.json.JsonUtils;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.*;

/** Read-only explanation of stored evidence. Never resolves or rewrites historical facts. */
@Service
public class RpglemaLineageExplanationService {
    @Resource private RpglemaSourceParseResultMapper parseMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper;

    public void explain(Long projectId, Long taskId, List<RpglemaLineageEvidenceDO> evidence,
                        List<? extends RpglemaLineageEvidenceRespVO> output) {
        if (evidence.isEmpty()) return;
        Set<Long> parseIds = new HashSet<>();
        for (var row : evidence) if (databaseFact(row) && row.getParseResultId() != null) parseIds.add(row.getParseResultId());
        Map<Long, RpglemaSourceParseResultDO> snapshots = new HashMap<>();
        if (!parseIds.isEmpty()) parseMapper.selectList(new LambdaQueryWrapperX<RpglemaSourceParseResultDO>()
                .eq(RpglemaSourceParseResultDO::getProjectId, projectId).eq(RpglemaSourceParseResultDO::getTaskId, taskId)
                .in(RpglemaSourceParseResultDO::getId, parseIds)).stream()
                .filter(s -> Objects.equals(projectId, s.getProjectId()) && Objects.equals(taskId, s.getTaskId()))
                .forEach(s -> snapshots.put(s.getId(), s));
        Map<Long, RpglemaLightParseResult> parsed = new HashMap<>();
        for (var row : evidence) {
            var snapshot = snapshots.get(row.getParseResultId());
            if (!databaseFact(row) || snapshot == null || !Objects.equals(row.getSourceFileId(), snapshot.getSourceFileId())
                    || !Objects.equals(row.getUploadBatchId(), snapshot.getUploadBatchId())
                    || row.getSourceChecksum() == null || !row.getSourceChecksum().equals(snapshot.getSourceChecksum())
                    || !RpglemaParserSnapshots.valid(snapshot)) continue;
            var facts = JsonUtils.parseObjectQuietly(snapshot.getResultJson(), RpglemaLightParseResult.class);
            if (facts != null) parsed.put(row.getId(), facts);
        }
        Set<String> names = new HashSet<>();
        for (var row : evidence) if (databaseFact(row)) {
            names.add(upper("DATA_WRITE".equals(row.getRelationType()) ? row.getTargetName() : row.getSourceName()));
            var facts = parsed.get(row.getId());
            if (facts != null) declarations(facts).forEach(f -> names.add(upper(f.getName())));
        }
        names.remove("");
        Set<String> models = new HashSet<>();
        if (!names.isEmpty()) dbFileMapper.selectList(new LambdaQueryWrapperX<RpglemaDbFileModelDO>()
                .eq(RpglemaDbFileModelDO::getProjectId, projectId).eq(RpglemaDbFileModelDO::getTaskId, taskId)
                .in(RpglemaDbFileModelDO::getObjectName, names)
                .select(RpglemaDbFileModelDO::getProjectId, RpglemaDbFileModelDO::getTaskId, RpglemaDbFileModelDO::getObjectName))
                .stream().filter(m -> Objects.equals(projectId, m.getProjectId()) && Objects.equals(taskId, m.getTaskId()))
                .forEach(m -> models.add(upper(m.getObjectName())));
        Map<Long, RpglemaLineageEvidenceDO> originals = new HashMap<>();
        evidence.forEach(r -> originals.put(r.getId(), r));
        for (var row : output) {
            var original = originals.get(row.getId());
            if (original == null || !databaseFact(original)) continue;
            var facts = parsed.get(row.getId());
            if (facts != null && "DATA_WRITE".equals(row.getRelationType())) {
                var operations = facts.getFileAccesses().stream()
                        .filter(Objects::nonNull)
                        .filter(a -> Objects.equals(row.getStartLine(), a.getLine())
                                && (upper(a.getObjectName()).equals(upper(row.getTargetName()))
                                || upper(a.getQualifiedName()).equals(upper(row.getTargetName()))))
                        .map(a -> operation(a.getOperation())).filter(Objects::nonNull).distinct().toList();
                if (operations.size() == 1) row.setOperation(operations.getFirst());
            }
            if ("RESOLVED".equals(row.getResolutionStatus())) continue;
            if ("AMBIGUOUS".equals(row.getResolutionStatus())) {
                reason(row, "MULTIPLE_CANDIDATES", "原始证据有" + row.getCandidateCount() + "个候选，无法唯一确定，未自动选择。"); continue;
            }
            if (!"UNRESOLVED".equals(row.getResolutionStatus())) continue;
            String subject = "DATA_WRITE".equals(row.getRelationType()) ? row.getTargetName() : row.getSourceName();
            if (facts == null) {
                reason(row, "SNAPSHOT_UNAVAILABLE", "缺少同任务且校验一致的程序解析证据，无法进一步核对未关联原因。"); continue;
            }
            if (models.contains(upper(subject))) {
                reason(row, "STORED_LINK_MISSING", "本任务存在同名文件模型，但原始证据未关联；需核对字段、限定名称或历史解析版本。"); continue;
            }
            if ("FILE_FIELD_USE".equals(row.getRelationType())) {
                reason(row, "QUALIFIER_NOT_MATCHED", "限定名称" + subject + "未匹配数据库模型；可能是数据结构、别名或缺少定义。"); continue;
            }
            var declarations = declarations(facts).stream().map(f -> upper(f.getName())).distinct().toList();
            String declared = String.join("、", declarations.stream().limit(3).toList()) + (declarations.size() > 3 ? "等" + declarations.size() + "个文件" : "");
            if (!declarations.isEmpty() && declarations.stream().noneMatch(models::contains)) {
                reason(row, "DECLARED_MODELS_MISSING", "程序声明" + declared + "，本任务无对应文件模型，无法核对目标" + subject + "的归属。");
            } else if (!declarations.isEmpty()) {
                reason(row, "RECORD_FORMAT_NOT_LINKED", "目标" + subject + "未按文件名匹配；可能是记录格式或重命名，原始血缘尚未关联到文件。");
            } else {
                reason(row, "TARGET_MODEL_MISSING", "本任务未找到目标" + subject + "的文件模型；请核对定义、限定名称及解析是否完成。");
            }
        }
    }
    private boolean databaseFact(RpglemaLineageEvidenceDO row) { return Set.of("DATA_WRITE", "FILE_FIELD_USE").contains(Objects.toString(row.getRelationType(), "")); }
    private List<RpglemaLightParseResult.FileDeclaration> declarations(RpglemaLightParseResult facts) {
        return facts.getFileDeclarations() == null ? List.of() : facts.getFileDeclarations().stream().filter(Objects::nonNull).toList();
    }
    private String upper(String value) { return Objects.toString(value, "").toUpperCase(Locale.ROOT).replace('/', '.'); }
    private String operation(String value) {
        String op = upper(value);
        if (op.startsWith("INSERT")) return "INSERT";
        if (op.startsWith("MERGE")) return "MERGE";
        if (op.startsWith("DELETE")) return "DELETE";
        return Set.of("WRITE", "UPDATE").contains(op) ? op : null;
    }
    private void reason(RpglemaLineageEvidenceRespVO row, String code, String text) { row.setResolutionReasonCode(code); row.setResolutionExplanation(text); }
}
