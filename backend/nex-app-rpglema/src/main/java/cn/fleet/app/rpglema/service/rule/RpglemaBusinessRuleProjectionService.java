package cn.fleet.app.rpglema.service.rule;

import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageEvidenceDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageProjectionManifestDO;
import cn.fleet.app.rpglema.dal.dataobject.rule.RpglemaBusinessRuleCandidateDO;
import cn.fleet.app.rpglema.dal.dataobject.rule.RpglemaBusinessRuleProjectionManifestDO;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageEvidenceMapper;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageProjectionManifestMapper;
import cn.fleet.app.rpglema.dal.mysql.rule.RpglemaBusinessRuleCandidateMapper;
import cn.fleet.app.rpglema.dal.mysql.rule.RpglemaBusinessRuleProjectionManifestMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class RpglemaBusinessRuleProjectionService {
    public static final String VERSION = "RULE-1";
    private static final Set<String> CANDIDATE_FACTS = Set.of("ASSIGN", "COMPUTE", "CONDITION", "DATA_WRITE");

    @Resource private RpglemaLineageProjectionManifestMapper lineageManifestMapper;
    @Resource private RpglemaLineageEvidenceMapper lineageEvidenceMapper;
    @Resource private RpglemaBusinessRuleProjectionManifestMapper manifestMapper;
    @Resource private RpglemaBusinessRuleCandidateMapper candidateMapper;

    @Transactional(rollbackFor = Exception.class)
    public RpglemaBusinessRuleProjectionOutcome project(RpglemaAnalysisTaskDO task) {
        RpglemaLineageProjectionManifestDO lineage = lineageManifestMapper.selectByTaskId(task.getId());
        if (lineage == null || !cn.fleet.app.rpglema.service.lineage.RpglemaLineageProjectionService.supportedVersion(lineage.getProjectionVersion())
                || !"COMPLETED".equals(lineage.getProjectionStatus())) {
            throw new IllegalStateException("completed supported lineage manifest required");
        }
        List<RpglemaBusinessRuleCandidateDO> planned = createCandidates(task, lineage,
                lineageEvidenceMapper.selectListByTaskId(task.getId()));
        String digest = digest(planned.stream().map(this::canonical).toList());
        RpglemaBusinessRuleProjectionManifestDO existing = manifestMapper.selectByTaskId(task.getId());
        if (existing != null) {
            List<RpglemaBusinessRuleCandidateDO> stored = candidateMapper.selectListByTaskId(task.getId());
            String storedDigest = digest(stored.stream().map(this::canonical).toList());
            if (!VERSION.equals(existing.getProjectionVersion())
                    || !lineage.getId().equals(existing.getLineageManifestId())
                    || !lineage.getLineageDigest().equals(existing.getLineageDigest())
                    || !digest.equals(existing.getRuleDigest()) || !digest.equals(storedDigest)
                    || existing.getCandidateCount() == null || existing.getCandidateCount() != stored.size()) {
                throw new IllegalStateException("RULE-1 replay mismatch");
            }
            return new RpglemaBusinessRuleProjectionOutcome(stored.size());
        }
        planned.forEach(candidateMapper::insert);
        RpglemaBusinessRuleProjectionManifestDO manifest = new RpglemaBusinessRuleProjectionManifestDO();
        manifest.setProjectId(task.getProjectId());
        manifest.setTaskId(task.getId());
        manifest.setProjectionVersion(VERSION);
        manifest.setProjectionStatus("COMPLETED");
        manifest.setLineageManifestId(lineage.getId());
        manifest.setLineageDigest(lineage.getLineageDigest());
        manifest.setCandidateCount(planned.size());
        manifest.setRuleDigest(digest);
        manifestMapper.insert(manifest);
        return new RpglemaBusinessRuleProjectionOutcome(planned.size());
    }

    private List<RpglemaBusinessRuleCandidateDO> createCandidates(RpglemaAnalysisTaskDO task,
            RpglemaLineageProjectionManifestDO lineage, List<RpglemaLineageEvidenceDO> evidence) {
        List<RpglemaBusinessRuleCandidateDO> result = new ArrayList<>();
        for (RpglemaLineageEvidenceDO fact : evidence) {
            if (!CANDIDATE_FACTS.contains(fact.getRelationType())) continue;
            RpglemaBusinessRuleCandidateDO row = new RpglemaBusinessRuleCandidateDO();
            row.setProjectId(task.getProjectId()); row.setTaskId(task.getId());
            row.setLineageManifestId(lineage.getId()); row.setLineageEvidenceId(fact.getId());
            row.setSourceFileId(fact.getSourceFileId()); row.setOwnerProgramId(fact.getOwnerProgramId());
            row.setOwnerProcedureId(fact.getOwnerProcedureId()); row.setRuleOrdinal(result.size() + 1);
            row.setRuleNo("BR-" + task.getId() + "-" + String.format(Locale.ROOT, "%06d", result.size() + 1));
            String type = classify(fact); row.setRuleType(type);
            row.setRuleTitle(title(type, fact)); row.setRuleSummary(summary(type, fact));
            row.setConditionText("CONDITION".equals(fact.getRelationType()) ? fact.getExpressionText() : null);
            row.setRelatedFields(relatedFields(fact));
            row.setRelatedObjects("DATA_WRITE".equals(fact.getRelationType()) ? fact.getSourceName() : null);
            row.setStartLine(fact.getStartLine()); row.setEndLine(fact.getEndLine());
            row.setStatementText(fact.getStatementText()); row.setEvidenceSource("RULE_ENGINE");
            row.setCertainty(toRuleCertainty(fact.getCertainty())); result.add(row);
        }
        return result;
    }

    private String classify(RpglemaLineageEvidenceDO fact) {
        if ("DATA_WRITE".equals(fact.getRelationType())) return "DATA_WRITE";
        String statement = upper(fact.getStatementText()); String target = upper(fact.getTargetName());
        if (containsAny(statement, "ERROR", "ERR", "RETURN CODE", "MESSAGE", "MSG")) return "EXCEPTION";
        if (containsAny(statement, "STATUS", "STATE", "STS") || containsAny(target, "STATUS", "STATE", "STS")) {
            return "STATUS";
        }
        if ("COMPUTE".equals(fact.getRelationType())) return "CALCULATION";
        if ("CONDITION".equals(fact.getRelationType())
                && containsAny(statement, "%FOUND", "%EOF", "*BLANK", "*ZERO")) return "VALIDATION";
        return "CONDITION";
    }

    private String title(String type, RpglemaLineageEvidenceDO fact) {
        String subject = firstMeaningful(fact.getTargetName(), fact.getSourceName(), "第" + fact.getStartLine() + "行");
        return switch (type) {
            case "VALIDATION" -> subject + " 数据校验";
            case "CALCULATION" -> subject + " 计算规则";
            case "STATUS" -> subject + " 状态规则";
            case "EXCEPTION" -> subject + " 异常处理规则";
            case "DATA_WRITE" -> firstMeaningful(fact.getSourceName(), fact.getTargetName(), subject) + " 数据写入规则";
            default -> subject + " 条件规则";
        };
    }

    private String summary(String type, RpglemaLineageEvidenceDO fact) {
        return switch (type) {
            case "VALIDATION" -> "校验条件：" + value(fact.getExpressionText());
            case "CALCULATION" -> firstMeaningful(fact.getTargetName(), "目标") + " 按表达式 "
                    + value(fact.getExpressionText()) + " 计算";
            case "STATUS" -> "根据语句更新或判断业务状态：" + value(fact.getStatementText());
            case "EXCEPTION" -> "异常或消息处理：" + value(fact.getStatementText());
            case "DATA_WRITE" -> "执行 " + firstMeaningful(fact.getTargetName(), "WRITE") + " 写操作到 "
                    + firstMeaningful(fact.getSourceName(), "未知对象");
            default -> "业务条件：" + value(fact.getExpressionText());
        };
    }

    private String relatedFields(RpglemaLineageEvidenceDO fact) {
        return Arrays.stream(new String[] {fact.getSourceName(), fact.getTargetName()}).filter(this::isMeaningful)
                .distinct().reduce((left, right) -> left + "," + right).orElse(null);
    }
    private static String toRuleCertainty(String evidenceCertainty) {
        if ("EXPLICIT".equals(evidenceCertainty)) return "HIGH";
        if (Set.of("HIGH", "MEDIUM", "LOW").contains(evidenceCertainty)) return evidenceCertainty;
        throw new IllegalStateException("unsupported lineage evidence certainty");
    }
    private boolean isMeaningful(String value) {
        return value != null && !value.isBlank() && !value.startsWith("<")
                && !value.startsWith("CONDITION@") && !value.startsWith("SQL@");
    }
    private String firstMeaningful(String... values) { return Arrays.stream(values).filter(this::isMeaningful)
            .findFirst().orElse("未知对象"); }
    private static boolean containsAny(String value, String... parts) { return Arrays.stream(parts).anyMatch(value::contains); }
    private static String upper(String value) { return value == null ? "" : value.toUpperCase(Locale.ROOT); }
    private static String value(String value) { return value == null || value.isBlank() ? "未知" : value; }

    private String canonical(RpglemaBusinessRuleCandidateDO row) {
        return values(row.getProjectId(), row.getTaskId(), row.getLineageManifestId(), row.getLineageEvidenceId(),
                row.getSourceFileId(), row.getOwnerProgramId(), row.getOwnerProcedureId(), row.getRuleOrdinal(),
                row.getRuleNo(), row.getRuleType(), row.getRuleTitle(), row.getRuleSummary(), row.getConditionText(),
                row.getRelatedFields(), row.getRelatedObjects(), row.getStartLine(), row.getEndLine(),
                row.getStatementText(), row.getEvidenceSource(), row.getCertainty());
    }
    private static String values(Object... values) {
        StringBuilder result = new StringBuilder();
        for (Object value : values) {
            String text = value == null ? "" : String.valueOf(value);
            result.append(text.getBytes(StandardCharsets.UTF_8).length).append(':').append(text).append('|');
        }
        return result.toString();
    }
    private static String digest(List<String> rows) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            rows.forEach(row -> { md.update(row.getBytes(StandardCharsets.UTF_8)); md.update((byte) '\n'); });
            return java.util.HexFormat.of().formatHex(md.digest());
        } catch (Exception error) { throw new IllegalStateException(error); }
    }
}
