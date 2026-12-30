package cn.fleet.app.rpglema.service.planning;

import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaPlanningConfirmReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaPlanningPageReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaPlanningSnapshotRespVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaMigrationUpdateReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaRoadmapItemUpdateReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaRoadmapStageUpdateReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaTestUpdateReqVO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProgramModelDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProcedureModelDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaCopyRelationDO;
import cn.fleet.app.rpglema.dal.dataobject.planning.*;
import cn.fleet.app.rpglema.dal.dataobject.risk.RpglemaRiskCandidateDO;
import cn.fleet.app.rpglema.dal.dataobject.rule.RpglemaBusinessRuleCandidateDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProgramModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProcedureModelMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.RpglemaCopyRelationMapper;
import cn.fleet.app.rpglema.dal.mysql.planning.*;
import cn.fleet.app.rpglema.dal.mysql.risk.RpglemaRiskCandidateMapper;
import cn.fleet.app.rpglema.dal.mysql.rule.RpglemaBusinessRuleCandidateMapper;
import cn.fleet.app.rpglema.enums.analysis.RpglemaAnalysisTaskStatus;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.pojo.PageResult;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

/** Builds deterministic, task-scoped planning evidence. AI output never mutates these records. */
@Service
public class RpglemaPlanningGenerationService {
    private static final Set<String> USABLE = Set.of(RpglemaAnalysisTaskStatus.SUCCESS, RpglemaAnalysisTaskStatus.PARTIAL);
    private static final List<StageTemplate> STAGES = List.of(
            new StageTemplate(1, "源码整理与分析完整性补齐", "消除阻断理解的缺失依赖和解析缺口", "HIGH",
                    "可复现的完整性基线与缺口清单", "缺失项有责任人或明确处置结论"),
            new StageTemplate(2, "核心业务理解与规则确认", "确认核心条件、计算、状态和写入规则", "HIGH",
                    "已确认的业务规则基线", "核心规则均已确认、忽略或标记不适用"),
            new StageTemplate(3, "风险治理与测试基线建设", "处置高风险并建立迁移前测试基线", "HIGH",
                    "风险处置清单、关键表保护与测试基线", "严重和高风险均有处置或覆盖测试"),
            new StageTemplate(4, "Java/Spring 迁移试点", "选择边界清晰的入口作为可回退试点", "HIGH",
                    "迁移试点与验收结论", "试点通过规则、数据和调用链回归"),
            new StageTemplate(5, "核心模块分批迁移", "按依赖顺序迁移剩余模块", "MEDIUM",
                    "分批迁移清单与批次验收记录", "每批完成依赖、数据和回归验证"),
            new StageTemplate(6, "并行验证与切换准备", "完成并行验证、对账和回退演练", "HIGH",
                    "并行验证报告、切换与回退方案", "关键场景、关键表和接口回归全部通过")
    );

    @Resource private RpglemaProjectService projectService;
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaProcedureModelMapper procedureMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper;
    @Resource private RpglemaCopyRelationMapper copyMapper;
    @Resource private RpglemaBusinessRuleCandidateMapper ruleMapper;
    @Resource private RpglemaRiskCandidateMapper riskMapper;
    @Resource private RpglemaMigrationSuggestionMapper migrationMapper;
    @Resource private RpglemaTestSuggestionMapper testMapper;
    @Resource private RpglemaRoadmapStageMapper stageMapper;
    @Resource private RpglemaRoadmapItemMapper itemMapper;

    @Transactional(rollbackFor = Exception.class)
    public RpglemaPlanningGenerationOutcome generate(Long projectId, Long taskId, Long userId,
                                                      String basePackage) {
        requireWritableTask(projectId, taskId, userId);
        String normalizedPackage = normalizePackage(basePackage);
        int migrationCount = generateMigrations(projectId, taskId, normalizedPackage);
        int testCount = generateTests(projectId, taskId);
        int stageCount = ensureStages(projectId, taskId);
        int itemCount = generateRoadmapItems(projectId, taskId);
        return new RpglemaPlanningGenerationOutcome(migrationCount, testCount, stageCount, itemCount);
    }

    public List<RpglemaMigrationSuggestionDO> getMigrations(Long projectId, Long taskId, Long userId) {
        requireReadableTask(projectId, taskId, userId);
        return migrationMapper.selectListByTaskId(taskId);
    }

    public List<RpglemaTestSuggestionDO> getTests(Long projectId, Long taskId, Long userId) {
        requireReadableTask(projectId, taskId, userId);
        return testMapper.selectListByTaskId(taskId);
    }

    public List<RpglemaRoadmapStageDO> getStages(Long projectId, Long taskId, Long userId) {
        requireReadableTask(projectId, taskId, userId);
        return stageMapper.selectListByTaskId(taskId);
    }

    public List<RpglemaRoadmapItemDO> getItems(Long projectId, Long taskId, Long userId) {
        requireReadableTask(projectId, taskId, userId);
        return itemMapper.selectListByTaskId(taskId);
    }

    public PageResult<RpglemaPlanningSnapshotRespVO.Migration> pageMigrations(Long projectId,
            RpglemaPlanningPageReqVO request, Long userId) {
        validatePage(request); requireReadableTask(projectId, request.getTaskId(), userId);
        PageResult<RpglemaMigrationSuggestionDO> page = migrationMapper.selectPageByTaskId(request.getTaskId(), request);
        return new PageResult<>(page.getList().stream().map(RpglemaPlanningSnapshotRespVO.Migration::of).toList(), page.getTotal());
    }

    public PageResult<RpglemaPlanningSnapshotRespVO.TestCase> pageTests(Long projectId,
            RpglemaPlanningPageReqVO request, Long userId) {
        validatePage(request); requireReadableTask(projectId, request.getTaskId(), userId);
        PageResult<RpglemaTestSuggestionDO> page = testMapper.selectPageByTaskId(request.getTaskId(), request);
        return new PageResult<>(page.getList().stream().map(RpglemaPlanningSnapshotRespVO.TestCase::of).toList(), page.getTotal());
    }

    public PageResult<RpglemaPlanningSnapshotRespVO.Item> pageItems(Long projectId,
            RpglemaPlanningPageReqVO request, Long userId) {
        validatePage(request); requireReadableTask(projectId, request.getTaskId(), userId);
        PageResult<RpglemaRoadmapItemDO> page = itemMapper.selectPageByTaskId(request.getTaskId(), request);
        return new PageResult<>(page.getList().stream().map(RpglemaPlanningSnapshotRespVO.Item::of).toList(), page.getTotal());
    }

    public RpglemaPlanningSnapshotRespVO.Migration migrationDetail(Long projectId, Long taskId, Long id, Long userId) {
        requireReadableTask(projectId, taskId, userId);
        RpglemaMigrationSuggestionDO item = migrationMapper.selectById(id);
        if (item == null || !projectId.equals(item.getProjectId()) || !taskId.equals(item.getTaskId())) {
            throw exception(PLANNING_RESULT_UNAVAILABLE);
        }
        return RpglemaPlanningSnapshotRespVO.Migration.of(item);
    }

    public RpglemaPlanningSnapshotRespVO.TestCase testDetail(Long projectId, Long taskId, Long id, Long userId) {
        requireReadableTask(projectId, taskId, userId);
        RpglemaTestSuggestionDO item = testMapper.selectById(id);
        if (item == null || !projectId.equals(item.getProjectId()) || !taskId.equals(item.getTaskId())) {
            throw exception(PLANNING_RESULT_UNAVAILABLE);
        }
        return RpglemaPlanningSnapshotRespVO.TestCase.of(item);
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmMigration(Long projectId, Long id, RpglemaPlanningConfirmReqVO request, Long userId) {
        RpglemaMigrationSuggestionDO item = migrationMapper.selectById(id);
        if (item == null || !projectId.equals(item.getProjectId())) throw exception(PLANNING_RESULT_UNAVAILABLE);
        requireWritableTask(projectId, item.getTaskId(), userId);
        item.setConfirmStatus(request.getConfirmStatus()); item.setConfirmedBy(userId); item.setConfirmedTime(LocalDateTime.now());
        item.setManualRemark(trim(request.getManualRemark())); migrationMapper.updateById(item);
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmTest(Long projectId, Long id, RpglemaPlanningConfirmReqVO request, Long userId) {
        RpglemaTestSuggestionDO item = testMapper.selectById(id);
        if (item == null || !projectId.equals(item.getProjectId())) throw exception(PLANNING_RESULT_UNAVAILABLE);
        requireWritableTask(projectId, item.getTaskId(), userId);
        item.setConfirmStatus(request.getConfirmStatus()); item.setConfirmedBy(userId); item.setConfirmedTime(LocalDateTime.now());
        item.setManualRemark(trim(request.getManualRemark())); testMapper.updateById(item);
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateMigration(Long projectId, Long id, RpglemaMigrationUpdateReqVO request, Long userId) {
        RpglemaMigrationSuggestionDO item = migrationMapper.selectById(id);
        if (item == null || !projectId.equals(item.getProjectId())) throw exception(PLANNING_RESULT_UNAVAILABLE);
        requireWritableTask(projectId, item.getTaskId(), userId);
        if (request.getTargetPackage() != null) item.setTargetPackage(trim(request.getTargetPackage()));
        if (request.getTargetClassName() != null) item.setTargetClassName(trim(request.getTargetClassName()));
        if (request.getTargetMethodName() != null) item.setTargetMethodName(trim(request.getTargetMethodName()));
        if (request.getSuggestionContent() != null) item.setSuggestionContent(requireText(request.getSuggestionContent(), "suggestionContent"));
        if (request.getCodeSnippet() != null) item.setCodeSnippet(trim(request.getCodeSnippet()));
        if (request.getRiskNote() != null) item.setRiskNote(trim(request.getRiskNote()));
        if (request.getManualRemark() != null) item.setManualRemark(trim(request.getManualRemark()));
        migrationMapper.updateById(item);
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateTest(Long projectId, Long id, RpglemaTestUpdateReqVO request, Long userId) {
        RpglemaTestSuggestionDO item = testMapper.selectById(id);
        if (item == null || !projectId.equals(item.getProjectId())) throw exception(PLANNING_RESULT_UNAVAILABLE);
        requireWritableTask(projectId, item.getTaskId(), userId);
        if (request.getCaseName() != null) item.setCaseName(requireText(request.getCaseName(), "caseName"));
        if (request.getPriority() != null) item.setPriority(request.getPriority());
        if (request.getTestObjective() != null) item.setTestObjective(requireText(request.getTestObjective(), "testObjective"));
        if (request.getPrecondition() != null) item.setPrecondition(trim(request.getPrecondition()));
        if (request.getInputData() != null) item.setInputData(trim(request.getInputData()));
        if (request.getTestSteps() != null) item.setTestSteps(requireText(request.getTestSteps(), "testSteps"));
        if (request.getExpectedResult() != null) item.setExpectedResult(requireText(request.getExpectedResult(), "expectedResult"));
        if (request.getSourceBasis() != null) item.setSourceBasis(requireText(request.getSourceBasis(), "sourceBasis"));
        if (request.getManualRemark() != null) item.setManualRemark(trim(request.getManualRemark()));
        testMapper.updateById(item);
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateStage(Long projectId, Long id, RpglemaRoadmapStageUpdateReqVO request, Long userId) {
        RpglemaRoadmapStageDO item = stageMapper.selectById(id);
        if (item == null || !projectId.equals(item.getProjectId())) throw exception(PLANNING_RESULT_UNAVAILABLE);
        requireWritableTask(projectId, item.getTaskId(), userId);
        if (request.getStageName() != null) item.setStageName(requireText(request.getStageName(), "stageName"));
        if (request.getStageGoal() != null) item.setStageGoal(requireText(request.getStageGoal(), "stageGoal"));
        if (request.getStageStatus() != null) item.setStageStatus(request.getStageStatus());
        if (request.getPriority() != null) item.setPriority(request.getPriority());
        if (request.getExpectedOutput() != null) item.setExpectedOutput(requireText(request.getExpectedOutput(), "expectedOutput"));
        if (request.getAcceptanceCriteria() != null) item.setAcceptanceCriteria(requireText(request.getAcceptanceCriteria(), "acceptanceCriteria"));
        if (request.getConfirmStatus() != null) item.setConfirmStatus(request.getConfirmStatus());
        if (request.getManualRemark() != null) item.setManualRemark(trim(request.getManualRemark()));
        stageMapper.updateById(item);
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateItem(Long projectId, Long id, RpglemaRoadmapItemUpdateReqVO request, Long userId) {
        RpglemaRoadmapItemDO item = itemMapper.selectById(id);
        if (item == null || !projectId.equals(item.getProjectId())) throw exception(PLANNING_RESULT_UNAVAILABLE);
        requireWritableTask(projectId, item.getTaskId(), userId);
        if (request.getStageId() != null) {
            RpglemaRoadmapStageDO stage = stageMapper.selectById(request.getStageId());
            if (stage == null || !projectId.equals(stage.getProjectId()) || !item.getTaskId().equals(stage.getTaskId())) {
                throw exception(PLANNING_RESULT_UNAVAILABLE);
            }
            item.setStageId(stage.getId());
        }
        if (request.getItemCategory() != null) item.setItemCategory(request.getItemCategory());
        if (request.getItemName() != null) item.setItemName(requireText(request.getItemName(), "itemName"));
        if (request.getItemDescription() != null) item.setItemDescription(trim(request.getItemDescription()));
        if (request.getPriority() != null) item.setPriority(request.getPriority());
        if (request.getReason() != null) item.setReason(requireText(request.getReason(), "reason"));
        if (request.getManualRemark() != null) item.setManualRemark(trim(request.getManualRemark()));
        itemMapper.updateById(item);
    }

    private int generateMigrations(Long projectId, Long taskId, String basePackage) {
        int count = 0;
        for (RpglemaProgramModelDO program : programMapper.selectListByTaskId(taskId)) {
            count += storeMigration(projectId, taskId, "PROGRAM", program.getId(), program.getProgramName(),
                    "SERVICE", basePackage + ".service", javaName(program.getProgramName()) + "Service",
                    "将程序迁移为应用服务；子过程、调用和数据访问必须按当前任务事实逐项实现。",
                    "不得把动态调用、未知语义或未确认规则固化为确定实现。", confidence(program.getProjectionStatus()), "SERVICE");
            for (RpglemaProcedureModelDO procedure : procedureMapper.selectListByProgramId(program.getId())) {
                count += storeMigration(projectId, taskId, "PROGRAM", program.getId(), program.getProgramName(),
                        "SERVICE", basePackage + ".service", javaName(program.getProgramName()) + "Service",
                        javaMethod(procedure.getProcedureName()), "将子过程映射为 Service 方法；参数与副作用必须按同任务事实核对。",
                        "方法签名是迁移候选，不代表已证明原过程的完整运行语义。", "MEDIUM", "PROC:" + procedure.getId());
            }
            if (Boolean.TRUE.equals(program.getManualEntryFlag()) || Boolean.TRUE.equals(program.getInferredEntryFlag())) {
                count += storeMigration(projectId, taskId, "PROGRAM", program.getId(), program.getProgramName(),
                        "CONTROLLER", basePackage + ".controller", javaName(program.getProgramName()) + "Controller",
                        "入口程序的 REST 候选；请求 DTO、鉴权、幂等和事务边界必须人工确认。",
                        "入口标记仅表示迁移候选，不证明原程序具备 HTTP 语义。", "MEDIUM", "CONTROLLER");
            }
        }
        for (RpglemaDbFileModelDO file : dbFileMapper.selectListByTaskId(taskId)) {
            String name = javaName(file.getObjectName());
            if (!"LF".equals(file.getObjectType())) {
                count += storeMigration(projectId, taskId, "DB_FILE", file.getId(), file.getObjectName(),
                        "ENTITY", basePackage + ".dal.dataobject", name + "DO",
                        "按数据库对象建立应用实体，字段类型、键和审计语义需与事实模型核对。",
                        "禁止从名称推断主键、租户或逻辑删除语义。", confidence(file.getProjectionStatus()), "ENTITY");
            }
            count += storeMigration(projectId, taskId, "DB_FILE", file.getId(), file.getObjectName(),
                    "MAPPER", basePackage + ".dal.mysql", name + "Mapper",
                    "按已证明的数据访问事实建立 Mapper 查询与写入方法。",
                    Boolean.TRUE.equals(file.getManualKeyTableFlag()) || Boolean.TRUE.equals(file.getInferredKeyTableFlag())
                            ? "关键表必须具备事务、审计、回滚和对账测试。" : null,
                    confidence(file.getProjectionStatus()), "MAPPER");
        }
        LinkedHashMap<String, RpglemaCopyRelationDO> copies = new LinkedHashMap<>();
        copyMapper.selectListByTaskId(taskId).stream().filter(i -> projectId.equals(i.getProjectId()))
                .forEach(i -> copies.putIfAbsent((i.getTargetSourceFileId() == null ? i.getId() : i.getTargetSourceFileId())
                        + "|" + i.getReferenceName(), i));
        for (RpglemaCopyRelationDO copy : copies.values()) {
            Long sourceId = copy.getTargetSourceFileId() == null ? copy.getId() : copy.getTargetSourceFileId();
            count += storeMigration(projectId, taskId, "COPY", sourceId, copy.getReferenceName(), "DTO",
                    basePackage + ".dto", javaName(copy.getReferenceName()) + "DTO",
                    "将 COPY 的可证明共享声明映射为 DTO；常量、原型和过程声明必须分别人工核对。",
                    "缺失或未解析 COPY 保持未知，禁止机械合并为单一 DTO。", "RESOLVED".equals(copy.getResolutionStatus()) ? "HIGH" : "LOW", "DTO");
        }
        return count;
    }

    private int generateTests(Long projectId, Long taskId) {
        int count = 0;
        for (RpglemaProgramModelDO program : programMapper.selectListByTaskId(taskId)) {
            count += storeTest(projectId, taskId, "PROGRAM", program.getId(), null, null, null,
                    "程序行为回归：" + program.getProgramName(), "MEDIUM",
                    "验证迁移前后程序可证明行为一致", "准备相同输入数据和外部依赖替身",
                    "按源码入口、调用和数据访问事实执行正常与异常路径",
                    "输出、持久化副作用和错误边界与确认基线一致", "PROGRAM:" + program.getId(), "PROGRAM");
            if (value(program.getFileAccessCount()) > 0 || value(program.getSqlAccessCount()) > 0) {
                count += storeTest(projectId, taskId, "DATA_ACCESS", program.getId(), null, null, null,
                        "数据访问回归：" + program.getProgramName(), "HIGH",
                        "验证读写集合、事务和对账结果", "准备隔离测试数据并记录变更前快照",
                        "覆盖读取、写入、失败回滚和重复执行场景",
                        "数据结果可对账且失败路径不留下部分提交", "PROGRAM-DATA:" + program.getId(), "DATA_ACCESS");
            }
            if (Boolean.TRUE.equals(program.getManualEntryFlag()) || Boolean.TRUE.equals(program.getInferredEntryFlag())) {
                count += storeTest(projectId, taskId, "INTEGRATION", program.getId(), null, null, null,
                        "入口集成回归：" + program.getProgramName(), "HIGH", "验证入口调用链和外部边界",
                        "准备认证、权限和依赖服务测试替身", "覆盖成功、下游失败、超时和重复请求",
                        "调用链、事务、错误映射和幂等符合确认基线", "PROGRAM-INTEGRATION:" + program.getId(), "INTEGRATION");
            }
        }
        for (RpglemaDbFileModelDO file : dbFileMapper.selectListByTaskId(taskId)) {
            count += storeTest(projectId, taskId, "FIELD_BOUNDARY", null, null, null, null,
                    "字段边界：" + file.getObjectName(), "HIGH", "验证字段长度、精度、空值和溢出边界",
                    "依据同任务数据库模型准备边界数据", "覆盖最小值、最大值、空值、截断和溢出",
                    "合法边界被接受，非法输入被明确拒绝且无部分写入", "DB_FILE:" + file.getId(), "FIELD_BOUNDARY");
        }
        for (RpglemaBusinessRuleCandidateDO rule : ruleMapper.selectListByTaskId(taskId)) {
            count += storeTest(projectId, taskId, "RULE", rule.getOwnerProgramId(), rule.getId(), null, null,
                    "规则验证：" + rule.getRuleTitle(), "HIGH", "验证规则条件、边界和值域",
                    "规则需先由业务人员确认", "构造命中、不命中和边界输入",
                    "结果符合已确认规则；未确认部分保持未知", "RULE:" + rule.getRuleNo(), "RULE");
        }
        for (RpglemaRiskCandidateDO risk : riskMapper.selectListByTaskId(taskId)) {
            count += storeTest(projectId, taskId, "RISK", risk.getOwnerProgramId(), null, risk.getId(), null,
                    "风险覆盖：" + risk.getRiskTitle(), priority(risk.getRiskLevel()),
                    "证明风险已被防护、监测或明确接受", "准备可复现风险条件",
                    "触发风险条件并检查防护、告警、回滚和审计",
                    "处置结果与风险结论一致且保留证据", "RISK:" + risk.getRiskNo(), "RISK");
        }
        for (RpglemaMigrationSuggestionDO migration : migrationMapper.selectListByTaskId(taskId)) {
            count += storeTest(projectId, taskId, "MIGRATION_REGRESSION", null, null, null, migration.getId(),
                    "迁移回归：" + migration.getSourceName(), "MEDIUM",
                    "验证迁移候选未改变已确认行为", "迁移候选已实现且旧实现仍可对照",
                    "用相同输入执行新旧实现并对比输出、副作用和错误",
                    "差异均有业务确认或被修复", "MIGRATION:" + migration.getSuggestionNo(), "MIGRATION");
        }
        return count;
    }

    private int ensureStages(Long projectId, Long taskId) {
        Set<Integer> existing = stageMapper.selectListByTaskId(taskId).stream()
                .map(RpglemaRoadmapStageDO::getStageNo).collect(Collectors.toSet());
        int count = 0;
        for (StageTemplate template : STAGES) {
            if (existing.contains(template.no())) continue;
            RpglemaRoadmapStageDO stage = new RpglemaRoadmapStageDO();
            stage.setProjectId(projectId); stage.setTaskId(taskId); stage.setStageNo(template.no());
            stage.setStageName(template.name()); stage.setStageGoal(template.goal()); stage.setStageStatus("PENDING");
            stage.setPriority(template.priority()); stage.setExpectedOutput(template.output());
            stage.setAcceptanceCriteria(template.acceptance()); stage.setAiGeneratedFlag(false); stage.setConfirmStatus("PENDING");
            stageMapper.insert(stage); count++;
        }
        return count;
    }

    private int generateRoadmapItems(Long projectId, Long taskId) {
        Map<Integer, RpglemaRoadmapStageDO> stages = stageMapper.selectListByTaskId(taskId).stream()
                .collect(Collectors.toMap(RpglemaRoadmapStageDO::getStageNo, Function.identity()));
        int count = storeItem(projectId, taskId, stages.get(1).getId(), "PROJECT", projectId, "NORMAL",
                "分析完整性基线", "完成当前任务缺口核对", "HIGH", "后续结论必须受分析完整度约束", "BASELINE");
        for (RpglemaBusinessRuleCandidateDO rule : ruleMapper.selectListByTaskId(taskId)) {
            count += storeItem(projectId, taskId, stages.get(2).getId(), "RULE", rule.getId(), "NORMAL",
                    rule.getRuleTitle(), rule.getRuleSummary(), "HIGH", "规则确认后才能成为确定迁移语义", rule.getRuleNo());
        }
        for (RpglemaRiskCandidateDO risk : riskMapper.selectListByTaskId(taskId)) {
            count += storeItem(projectId, taskId, stages.get(3).getId(), "RISK", risk.getId(), "NORMAL",
                    risk.getRiskTitle(), risk.getRiskDescription(), priority(risk.getRiskLevel()),
                    "风险必须处置或明确接受", risk.getRiskNo());
        }
        List<RpglemaMigrationSuggestionDO> migrations = migrationMapper.selectListByTaskId(taskId);
        Map<Long, Long> severeRisks = riskMapper.selectListByTaskId(taskId).stream()
                .filter(i -> i.getOwnerProgramId() != null && Set.of("CRITICAL", "HIGH").contains(i.getRiskLevel()))
                .collect(Collectors.groupingBy(RpglemaRiskCandidateDO::getOwnerProgramId, Collectors.counting()));
        Long pilotId = migrations.stream().filter(i -> "CONTROLLER".equals(i.getTargetLayer()))
                .min(Comparator.comparingLong(i -> severeRisks.getOrDefault(i.getSourceId(), 0L)))
                .map(RpglemaMigrationSuggestionDO::getId).orElse(null);
        for (RpglemaMigrationSuggestionDO migration : migrations) {
            boolean controller = "CONTROLLER".equals(migration.getTargetLayer());
            boolean deferred = controller && !Objects.equals(pilotId, migration.getId())
                    && severeRisks.getOrDefault(migration.getSourceId(), 0L) > 0;
            String category = deferred ? "DEFERRED" : Objects.equals(pilotId, migration.getId()) ? "PILOT" : "NORMAL";
            int stageNo = deferred ? 3 : controller ? 4 : 5;
            count += storeItem(projectId, taskId, stages.get(stageNo).getId(), "MIGRATION", migration.getId(), category,
                    migration.getSourceName() + " -> " + migration.getTargetClassName(), migration.getSuggestionContent(),
                    migration.getRiskNote() == null ? "MEDIUM" : "HIGH",
                    "DEFERRED".equals(category) ? "关联严重或高风险，先完成风险处置和测试基线"
                            : "PILOT".equals(category) ? "风险较低的稳定入口候选，需可回退" : "按依赖和目标层分批迁移",
                    migration.getSuggestionNo());
        }
        for (RpglemaTestSuggestionDO test : testMapper.selectListByTaskId(taskId)) {
            count += storeItem(projectId, taskId, stages.get(6).getId(), "TEST", test.getId(), "NORMAL",
                    test.getCaseName(), test.getTestObjective(), test.getPriority(),
                    "用于开发服务器并行验证、对账和 UAT 前回归", test.getCaseNo());
        }
        return count;
    }

    private int storeMigration(Long projectId, Long taskId, String sourceType, Long sourceId, String sourceName,
                               String layer, String targetPackage, String targetClass, String content,
                               String riskNote, String confidence, String discriminator) {
        return storeMigration(projectId, taskId, sourceType, sourceId, sourceName, layer, targetPackage,
                targetClass, null, content, riskNote, confidence, discriminator);
    }

    private int storeMigration(Long projectId, Long taskId, String sourceType, Long sourceId, String sourceName,
                               String layer, String targetPackage, String targetClass, String targetMethod, String content,
                               String riskNote, String confidence, String discriminator) {
        String no = stableNo("MS", taskId, sourceType, sourceId, layer, discriminator);
        if (migrationMapper.selectBySuggestionNo(no) != null) return 0;
        RpglemaMigrationSuggestionDO item = new RpglemaMigrationSuggestionDO();
        item.setProjectId(projectId); item.setTaskId(taskId); item.setSuggestionNo(no); item.setSourceType(sourceType);
        item.setSourceId(sourceId); item.setSourceName(sourceName); item.setTargetLayer(layer);
        item.setTargetPackage(targetPackage); item.setTargetClassName(targetClass); item.setTargetMethodName(targetMethod); item.setSuggestionContent(content);
        item.setRiskNote(riskNote); item.setAiGeneratedFlag(false); item.setConfidence(confidence); item.setConfirmStatus("PENDING");
        migrationMapper.insert(item); return 1;
    }

    private int storeTest(Long projectId, Long taskId, String type, Long programId, Long ruleId, Long riskId,
                          Long migrationId, String name, String priority, String objective, String precondition,
                          String steps, String expected, String sourceBasis, String discriminator) {
        String no = stableNo("TC", taskId, type, programId, ruleId, riskId, migrationId, discriminator);
        if (testMapper.selectByCaseNo(no) != null) return 0;
        RpglemaTestSuggestionDO item = new RpglemaTestSuggestionDO();
        item.setProjectId(projectId); item.setTaskId(taskId); item.setCaseNo(no); item.setCaseName(name); item.setCaseType(type);
        item.setRelatedProgramId(programId); item.setRelatedRuleId(ruleId); item.setRelatedRiskId(riskId);
        item.setRelatedMigrationId(migrationId); item.setPriority(priority); item.setTestObjective(objective);
        item.setPrecondition(precondition); item.setTestSteps(steps); item.setExpectedResult(expected); item.setSourceBasis(sourceBasis);
        item.setAiGeneratedFlag(false); item.setConfidence("MEDIUM"); item.setConfirmStatus("PENDING");
        testMapper.insert(item); return 1;
    }

    private int storeItem(Long projectId, Long taskId, Long stageId, String type, Long refId, String category,
                          String name, String description, String priority, String reason, String discriminator) {
        String no = stableNo("RM", taskId, type, refId, discriminator);
        if (itemMapper.selectByItemNo(no) != null) return 0;
        RpglemaRoadmapItemDO item = new RpglemaRoadmapItemDO();
        item.setProjectId(projectId); item.setTaskId(taskId); item.setStageId(stageId); item.setItemNo(no);
        item.setItemType(type); item.setItemCategory(category); item.setItemRefId(refId); item.setItemName(name);
        item.setItemDescription(description); item.setPriority(priority); item.setReason(reason); itemMapper.insert(item); return 1;
    }

    private void requireWritableTask(Long projectId, Long taskId, Long userId) {
        requireReadableTask(projectId, taskId, userId);
        if (!projectService.isProjectOwnerOrAdmin(projectId, userId)) throw exception(PROJECT_ACCESS_DENIED);
    }

    private RpglemaAnalysisTaskDO requireReadableTask(Long projectId, Long taskId, Long userId) {
        projectService.getProject(projectId, userId);
        RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        if (task == null || !projectId.equals(task.getProjectId())) throw exception(ANALYSIS_TASK_NOT_EXISTS);
        if (!USABLE.contains(task.getTaskStatus())) throw exception(ANALYSIS_TASK_NOT_EXISTS);
        return task;
    }

    static String stableNo(String prefix, Object... parts) {
        String raw = Arrays.stream(parts).map(String::valueOf).collect(Collectors.joining("|"));
        return prefix + "-" + parts[0] + "-" + UUID.nameUUIDFromBytes(raw.getBytes(StandardCharsets.UTF_8))
                .toString().replace("-", "").substring(0, 24).toUpperCase(Locale.ROOT);
    }

    private static String normalizePackage(String value) {
        if (value == null || value.isBlank()) return "cn.fleet.app.generated";
        String normalized = value.trim();
        if (!normalized.matches("[a-zA-Z_$][a-zA-Z0-9_$]*(\\.[a-zA-Z_$][a-zA-Z0-9_$]*)*")) {
            throw new IllegalArgumentException("basePackage is not a valid Java package");
        }
        return normalized;
    }

    private static String javaName(String value) {
        if (value == null || value.isBlank()) return "Unknown";
        String[] parts = value.replaceAll("[^A-Za-z0-9]+", " ").trim().split(" +");
        StringBuilder result = new StringBuilder();
        for (String part : parts) if (!part.isEmpty()) result.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1).toLowerCase(Locale.ROOT));
        if (result.isEmpty() || Character.isDigit(result.charAt(0))) result.insert(0, "Object");
        return result.toString();
    }
    private static String javaMethod(String value) {
        String name = javaName(value); return Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    private static String confidence(String projectionStatus) {
        return "RESOLVED".equals(projectionStatus) ? "HIGH" : "MEDIUM";
    }
    private static String priority(String level) { return Set.of("CRITICAL", "HIGH").contains(level) ? "HIGH" : "MEDIUM"; }
    private static int value(Integer value) { return value == null ? 0 : value; }
    private static String trim(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private static void validatePage(RpglemaPlanningPageReqVO request) {
        if (request.getTaskId() == null || request.getPageNo() == null || request.getPageNo() < 1
                || request.getPageSize() == null || request.getPageSize() < 1 || request.getPageSize() > 50) {
            throw exception(PLANNING_RESULT_UNAVAILABLE);
        }
    }
    private static String requireText(String value, String field) {
        String normalized = trim(value);
        if (normalized == null) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
    private record StageTemplate(int no, String name, String goal, String priority, String output, String acceptance) {}
}
