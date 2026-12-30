package cn.fleet.app.rpglema.service.risk;

import cn.fleet.app.rpglema.dal.dataobject.analysis.*;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageEvidenceDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageProjectionManifestDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.*;
import cn.fleet.app.rpglema.dal.dataobject.risk.*;
import cn.fleet.app.rpglema.dal.dataobject.rule.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageEvidenceMapper;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageProjectionManifestMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.dal.mysql.risk.*;
import cn.fleet.app.rpglema.dal.mysql.rule.*;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

@Service
public class RpglemaRiskProjectionService {
    public static final String VERSION = "RISK-2";
    @Resource private RpglemaRelationProjectionManifestMapper relationManifestMapper;
    @Resource private RpglemaLineageProjectionManifestMapper lineageManifestMapper;
    @Resource private RpglemaBusinessRuleProjectionManifestMapper ruleManifestMapper;
    @Resource private RpglemaSourceParseResultMapper parseResultMapper;
    @Resource private RpglemaLineageEvidenceMapper lineageEvidenceMapper;
    @Resource private RpglemaDbFileModelMapper dbFileModelMapper;
    @Resource private RpglemaCopyRelationMapper copyMapper;
    @Resource private RpglemaCallRelationMapper callMapper;
    @Resource private RpglemaFileAccessRelationMapper fileAccessMapper;
    @Resource private RpglemaDbFileRelationMapper dbFileMapper;
    @Resource private RpglemaBusinessRuleCandidateMapper ruleCandidateMapper;
    @Resource private RpglemaRiskProjectionManifestMapper manifestMapper;
    @Resource private RpglemaRiskCandidateMapper candidateMapper;

    @Transactional(rollbackFor = Exception.class)
    public RpglemaRiskProjectionOutcome project(RpglemaAnalysisTaskDO task) {
        RpglemaRelationProjectionManifestDO relation = relationManifestMapper.selectByTaskId(task.getId());
        RpglemaLineageProjectionManifestDO lineage = lineageManifestMapper.selectByTaskId(task.getId());
        RpglemaBusinessRuleProjectionManifestDO rule = ruleManifestMapper.selectByTaskId(task.getId());
        require(relation != null && Set.of("RELATION-1", "RELATION-2", "RELATION-3", "RELATION-4").contains(relation.getProjectionVersion()) && "COMPLETED".equals(relation.getProjectionStatus()), "completed RELATION-1 manifest required");
        require(lineage != null && cn.fleet.app.rpglema.service.lineage.RpglemaLineageProjectionService.supportedVersion(lineage.getProjectionVersion()) && "COMPLETED".equals(lineage.getProjectionStatus()), "completed supported lineage manifest required");
        require(rule != null && "RULE-1".equals(rule.getProjectionVersion()) && "COMPLETED".equals(rule.getProjectionStatus()), "completed RULE-1 manifest required");
        RpglemaRiskProjectionManifestDO history = manifestMapper.selectByTaskId(task.getId());
        if (history != null && "RISK-1".equals(history.getProjectionVersion())) {
            List<RpglemaRiskCandidateDO> stored = candidateMapper.selectListByTaskId(task.getId());
            require(task.getProjectId().equals(history.getProjectId()) && task.getId().equals(history.getTaskId())
                    && "COMPLETED".equals(history.getProjectionStatus()) && relation.getId().equals(history.getRelationManifestId())
                    && lineage.getId().equals(history.getLineageManifestId()) && rule.getId().equals(history.getRuleManifestId())
                    && Objects.equals(history.getRiskCount(), stored.size())
                    && digest(stored.stream().map(this::canonical).toList()).equals(history.getRiskDigest()), "historical risk evidence mismatch");
            return new RpglemaRiskProjectionOutcome(stored.size(), history.getRiskScore());
        }
        if (!Set.of("RELATION-2", "RELATION-3", "RELATION-4").contains(relation.getProjectionVersion())) throw cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception(
                cn.fleet.app.rpglema.enums.ErrorCodeConstants.PARSER_HISTORY_REANALYSIS_REQUIRED);
        List<RpglemaRiskCandidateDO> planned = createCandidates(task);
        String digest = digest(planned.stream().map(this::canonical).toList());
        RpglemaRiskProjectionManifestDO existing = manifestMapper.selectByTaskId(task.getId());
        if (existing != null) {
            List<RpglemaRiskCandidateDO> stored = candidateMapper.selectListByTaskId(task.getId());
            require(VERSION.equals(existing.getProjectionVersion()) && relation.getId().equals(existing.getRelationManifestId())
                    && lineage.getId().equals(existing.getLineageManifestId()) && rule.getId().equals(existing.getRuleManifestId())
                    && digest.equals(existing.getRiskDigest()) && digest.equals(digest(stored.stream().map(this::canonical).toList()))
                    && Objects.equals(existing.getRiskCount(), stored.size()), "RISK-1 replay mismatch");
            return new RpglemaRiskProjectionOutcome(stored.size(), existing.getRiskScore());
        }
        planned.forEach(candidateMapper::insert);
        BigDecimal score = RpglemaRiskScoreCalculator.calculate(planned, List.of());
        RpglemaRiskProjectionManifestDO manifest = new RpglemaRiskProjectionManifestDO();
        manifest.setProjectId(task.getProjectId()); manifest.setTaskId(task.getId());
        manifest.setProjectionVersion(VERSION); manifest.setProjectionStatus("COMPLETED");
        manifest.setRelationManifestId(relation.getId()); manifest.setLineageManifestId(lineage.getId());
        manifest.setRuleManifestId(rule.getId()); manifest.setRiskCount(planned.size());
        manifest.setRiskScore(score); manifest.setRiskDigest(digest); manifestMapper.insert(manifest);
        return new RpglemaRiskProjectionOutcome(planned.size(), score);
    }

    private List<RpglemaRiskCandidateDO> createCandidates(RpglemaAnalysisTaskDO task) {
        List<Draft> drafts = new ArrayList<>();
        Set<Long> manualKeyTableIds = dbFileModelMapper.selectListByTaskId(task.getId()).stream()
                .filter(item -> Boolean.TRUE.equals(item.getManualKeyTableFlag()))
                .map(RpglemaDbFileModelDO::getId).collect(java.util.stream.Collectors.toSet());
        parseResultMapper.selectListByTaskId(task.getId()).stream().filter(item -> !"SUCCESS".equals(item.getParseStatus()) || item.getDiagnosticCount() != null && item.getDiagnosticCount() > 0)
                .forEach(item -> drafts.add(new Draft("PARSE_COMPLETENESS", "HIGH", parseTitle(item),
                        parseDescription(item), java.util.Set.of("LIGHT-10", "LIGHT-11", "LIGHT-12").contains(java.util.Objects.toString(item.getParserVersion(), "")) ? "当前分析证据存在覆盖缺口，需核对适用范围" : "分析结果可能缺失",
                        java.util.Set.of("LIGHT-10", "LIGHT-11", "LIGHT-12").contains(java.util.Objects.toString(item.getParserVersion(), "")) ? "区分类型支持、依赖缺失与解析诊断，处理后创建新任务" : "修复源码类型、编码或解析错误后重新分析",
                        "PARSE_RESULT", item.getId(), item.getSourceFileId(), null, null, null, "HIGH")));
        copyMapper.selectListByTaskId(task.getId()).stream().filter(item -> !"RESOLVED".equals(item.getResolutionStatus()))
                .forEach(item -> drafts.add(new Draft("DEPENDENCY", "MEDIUM", "COPY 依赖未解析",
                        "COPY " + item.getReferenceName() + " 未唯一解析", "迁移后可能缺少编译依赖", "补充对应 COPY 源并重新分析",
                        "COPY_RELATION", item.getId(), item.getSourceFileId(), item.getOwnerProgramId(), item.getSourceLine(), null, "HIGH")));
        callMapper.selectListByTaskId(task.getId()).forEach(item -> {
            boolean dynamic = "DYNAMIC".equals(item.getCallType());
            if (dynamic || !Set.of("RESOLVED", "EXTERNAL").contains(item.getResolutionStatus())) drafts.add(new Draft(dynamic ? "DYNAMIC" : "DEPENDENCY",
                    dynamic ? "HIGH" : "MEDIUM", dynamic ? "动态调用目标未知" : "调用目标未解析",
                    "调用 " + item.getCallName() + (dynamic ? " 在运行时确定" : " 未唯一解析"), "迁移后调用链可能中断",
                    "补充运行时配置或目标程序证据", "CALL_RELATION", item.getId(), item.getSourceFileId(),
                    item.getCallerProgramId(), item.getSourceLine(), null, "HIGH"));
        });
        fileAccessMapper.selectListByTaskId(task.getId()).forEach(item -> {
            String operation = upper(item.getOperation());
            if (Boolean.TRUE.equals(item.getDynamicFlag()) || "DYNAMIC_SQL".equals(operation)) {
                drafts.add(new Draft("DYNAMIC", "HIGH", "动态 SQL 目标未知", "SQL 目标在运行时确定",
                        "静态分析不能确定访问对象或操作", "补充运行时 SQL 和配置证据", "FILE_ACCESS", item.getId(),
                        item.getSourceFileId(), item.getCallerProgramId(), item.getSourceLine(), null, "HIGH"));
            } else if (Set.of("UPDATE", "DELETE").contains(operation)) {
                String level = manualKeyTableIds.contains(item.getTargetDbFileId()) ? "CRITICAL" : "HIGH";
                drafts.add(new Draft("DATA", level, operation + " 数据操作",
                    "对 " + item.getObjectName() + " 执行 " + operation, "错误迁移可能修改或删除业务数据",
                    "为该数据操作补充事务、回滚与数据验证测试", "FILE_ACCESS", item.getId(), item.getSourceFileId(),
                    item.getCallerProgramId(), item.getSourceLine(), operation + " " + item.getObjectName(), "HIGH"));
            }
            else if (!"RESOLVED".equals(item.getResolutionStatus())) drafts.add(new Draft("DEPENDENCY", "MEDIUM", "数据库对象未解析",
                    "数据库对象 " + item.getObjectName() + " 未唯一解析", "数据访问迁移可能不完整", "补充 DDS 或数据库模型后重新分析",
                    "FILE_ACCESS", item.getId(), item.getSourceFileId(), item.getCallerProgramId(), item.getSourceLine(), null, "HIGH"));
        });
        dbFileMapper.selectListByTaskId(task.getId()).stream().filter(item -> !"RESOLVED".equals(item.getResolutionStatus()))
                .forEach(item -> drafts.add(new Draft("DEPENDENCY", "MEDIUM", "DDS 文件依赖未解析",
                        item.getReferenceName() + " 的 " + item.getRelationType() + " 依赖未唯一解析", "数据库模型迁移可能缺失",
                        "补充依赖 DDS 后重新分析", "DB_FILE_RELATION", item.getId(), item.getSourceFileId(), null,
                        item.getSourceLine(), null, "HIGH")));
        lineageEvidenceMapper.selectListByTaskId(task.getId()).stream()
                .filter(item -> item.getResolutionStatus() != null
                        && !"RESOLVED".equals(item.getResolutionStatus()))
                .forEach(item -> drafts.add(new Draft("LINEAGE", "MEDIUM", "血缘目标未解析",
                        lineageDescription(item), "字段级影响范围无法被可靠遍历",
                        "补充同任务数据库模型或消除重名后重新分析", "LINEAGE_EVIDENCE", item.getId(),
                        item.getSourceFileId(), item.getOwnerProgramId(), item.getStartLine(), item.getStatementText(), "HIGH")));
        ruleCandidateMapper.selectListByTaskId(task.getId()).stream()
                .forEach(item -> drafts.add(new Draft("RULE", "LOW", "业务规则待确认", item.getRuleTitle() + " 尚未人工确认",
                        "迁移实现可能遗漏隐含业务约束", "确认、修正规则或记录拒绝原因", "RULE_CANDIDATE", item.getId(),
                        item.getSourceFileId(), item.getOwnerProgramId(), item.getStartLine(), item.getStatementText(), item.getCertainty())));
        drafts.sort(Comparator.comparing(Draft::evidenceType).thenComparing(Draft::evidenceId));
        List<RpglemaRiskCandidateDO> result = new ArrayList<>();
        for (Draft draft : drafts) {
            RpglemaRiskCandidateDO row = new RpglemaRiskCandidateDO(); int ordinal = result.size() + 1;
            row.setProjectId(task.getProjectId()); row.setTaskId(task.getId()); row.setSourceFileId(draft.sourceFileId());
            row.setOwnerProgramId(draft.ownerProgramId()); row.setRiskOrdinal(ordinal);
            row.setRiskNo("RK-" + task.getId() + "-" + String.format(Locale.ROOT, "%06d", ordinal));
            row.setRiskCategory(draft.category()); row.setRiskLevel(draft.level()); row.setRiskTitle(draft.title());
            row.setRiskDescription(draft.description()); row.setImpact(draft.impact()); row.setSuggestion(draft.suggestion());
            row.setEvidenceType(draft.evidenceType()); row.setEvidenceId(draft.evidenceId()); row.setSourceLine(draft.sourceLine());
            row.setStatementText(draft.statementText()); row.setConfidence(draft.confidence()); result.add(row);
        }
        return result;
    }
    private String parseTitle(RpglemaSourceParseResultDO item) {
        if (!java.util.Set.of("LIGHT-10", "LIGHT-11", "LIGHT-12").contains(java.util.Objects.toString(item.getParserVersion(), ""))) return "源码解析不完整";
        if ("UNSUPPORTED".equals(item.getParseStatus())) return "源码类型暂未支持";
        if ("FAILED".equals(item.getParseStatus())) return "源码解析执行异常";
        return "源码解析存在待核对项";
    }
    private String parseDescription(RpglemaSourceParseResultDO item) {
        if (!java.util.Set.of("LIGHT-10", "LIGHT-11", "LIGHT-12").contains(java.util.Objects.toString(item.getParserVersion(), ""))) return "源码未形成完整可用的解析快照：" + value(item.getErrorMessage());
        if ("UNSUPPORTED".equals(item.getParseStatus())) return "文件已上传，当前解析器未支持类型 " + item.getObjectType() + "；这不等于源文件缺失或有错。";
        if ("FAILED".equals(item.getParseStatus())) return "解析执行未完成，错误类别：" + value(item.getErrorMessage()) + "；需核对原因，不能直接认定源码错误。";
        if (java.util.Set.of("LIGHT-11", "LIGHT-12").contains(java.util.Objects.toString(item.getParserVersion(), "")) && item.getResultJson() != null) {
            var parsed = cn.fleet.framework.common.util.json.JsonUtils.parseObjectQuietly(item.getResultJson(),
                    cn.fleet.app.rpglema.service.analysis.RpglemaLightParseResult.class);
            if (parsed != null && !parsed.getDiagnostics().isEmpty()) {
                String detail = "已保存解析证据；待核对：" + parsed.getDiagnostics().stream().limit(4).map(d -> {
                    String label = switch (d.getCode()) {
                        case "COPY_TARGET_AMBIGUOUS" -> "COPY 存在多个符合条件的候选";
                        case "COPY_TARGET_MISSING" -> "COPY 未匹配到可用依赖";
                        default -> d.getCode();
                    };
                    return label + "（" + d.getMessage() + "）";
                }).collect(java.util.stream.Collectors.joining("；"));
                return detail.codePointCount(0, detail.length()) > 990
                        ? detail.substring(0, detail.offsetByCodePoints(0, 990)) + "…" : detail;
            }
        }
        return "已保存解析证据，但仍有 " + item.getDiagnosticCount() + " 项诊断；请按源码位置核对依赖、语法支持和结构。";
    }
    private record Draft(String category, String level, String title, String description, String impact, String suggestion,
                         String evidenceType, Long evidenceId, Long sourceFileId, Long ownerProgramId, Integer sourceLine,
                         String statementText, String confidence) {}
    private String canonical(RpglemaRiskCandidateDO row) { return values(row.getProjectId(), row.getTaskId(), row.getSourceFileId(),
            row.getOwnerProgramId(), row.getRiskOrdinal(), row.getRiskNo(), row.getRiskCategory(), row.getRiskLevel(),
            row.getRiskTitle(), row.getRiskDescription(), row.getImpact(), row.getSuggestion(), row.getEvidenceType(),
            row.getEvidenceId(), row.getSourceLine(), row.getStatementText(), row.getConfidence()); }
    private static String values(Object... values) { StringBuilder result = new StringBuilder(); for (Object value : values) {
        String text = value == null ? "" : String.valueOf(value); result.append(text.getBytes(StandardCharsets.UTF_8).length)
                .append(':').append(text).append('|'); } return result.toString(); }
    private static String digest(List<String> rows) { try { MessageDigest md = MessageDigest.getInstance("SHA-256");
        rows.forEach(row -> { md.update(row.getBytes(StandardCharsets.UTF_8)); md.update((byte) '\n'); });
        return java.util.HexFormat.of().formatHex(md.digest()); } catch (Exception error) { throw new IllegalStateException(error); } }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
    private static String value(String value) { return value == null || value.isBlank() ? "未知原因" : value; }
    private static String upper(String value) { return value == null ? "" : value.toUpperCase(Locale.ROOT); }
    private static String lineageDescription(RpglemaLineageEvidenceDO item) {
        return item.getRelationType() + " " + value(item.getSourceName()) + " -> " + value(item.getTargetName())
                + " 为 " + item.getResolutionStatus();
    }
}
