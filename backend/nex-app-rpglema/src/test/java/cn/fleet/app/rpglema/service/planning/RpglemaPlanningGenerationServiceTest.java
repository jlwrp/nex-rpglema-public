package cn.fleet.app.rpglema.service.planning;

import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaPlanningConfirmReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaMigrationUpdateReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaPlanningPageReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaRoadmapItemUpdateReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaRoadmapStageUpdateReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaTestUpdateReqVO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProgramModelDO;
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
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RpglemaPlanningGenerationServiceTest {
    @Mock RpglemaProjectService projectService; @Mock RpglemaAnalysisTaskMapper taskMapper;
    @Mock RpglemaProgramModelMapper programMapper; @Mock RpglemaDbFileModelMapper dbFileMapper;
    @Mock RpglemaProcedureModelMapper procedureMapper; @Mock RpglemaCopyRelationMapper copyMapper;
    @Mock RpglemaBusinessRuleCandidateMapper ruleMapper; @Mock RpglemaRiskCandidateMapper riskMapper;
    @Mock RpglemaMigrationSuggestionMapper migrationMapper; @Mock RpglemaTestSuggestionMapper testMapper;
    @Mock RpglemaRoadmapStageMapper stageMapper; @Mock RpglemaRoadmapItemMapper itemMapper;
    RpglemaPlanningGenerationService service;
    final List<RpglemaMigrationSuggestionDO> migrations = new ArrayList<>();
    final List<RpglemaTestSuggestionDO> tests = new ArrayList<>();
    final List<RpglemaRoadmapStageDO> stages = new ArrayList<>();
    final List<RpglemaRoadmapItemDO> items = new ArrayList<>();

    @BeforeEach void setUp() {
        service = new RpglemaPlanningGenerationService();
        ReflectionTestUtils.setField(service, "projectService", projectService);
        ReflectionTestUtils.setField(service, "taskMapper", taskMapper);
        ReflectionTestUtils.setField(service, "programMapper", programMapper);
        ReflectionTestUtils.setField(service, "procedureMapper", procedureMapper);
        ReflectionTestUtils.setField(service, "dbFileMapper", dbFileMapper);
        ReflectionTestUtils.setField(service, "copyMapper", copyMapper);
        ReflectionTestUtils.setField(service, "ruleMapper", ruleMapper);
        ReflectionTestUtils.setField(service, "riskMapper", riskMapper);
        ReflectionTestUtils.setField(service, "migrationMapper", migrationMapper);
        ReflectionTestUtils.setField(service, "testMapper", testMapper);
        ReflectionTestUtils.setField(service, "stageMapper", stageMapper);
        ReflectionTestUtils.setField(service, "itemMapper", itemMapper);
        var task = new RpglemaAnalysisTaskDO(); task.setId(7L); task.setProjectId(8L); task.setTaskStatus("SUCCESS");
        when(taskMapper.selectById(7L)).thenReturn(task); when(projectService.isProjectOwnerOrAdmin(8L, 9L)).thenReturn(true);
        doAnswer(invocation -> insert(invocation.getArgument(0), migrations, 100L)).when(migrationMapper)
                .insert(any(RpglemaMigrationSuggestionDO.class));
        doAnswer(invocation -> insert(invocation.getArgument(0), tests, 200L)).when(testMapper)
                .insert(any(RpglemaTestSuggestionDO.class));
        doAnswer(invocation -> insert(invocation.getArgument(0), stages, 300L)).when(stageMapper)
                .insert(any(RpglemaRoadmapStageDO.class));
        doAnswer(invocation -> insert(invocation.getArgument(0), items, 400L)).when(itemMapper)
                .insert(any(RpglemaRoadmapItemDO.class));
        when(migrationMapper.selectBySuggestionNo(any())).thenAnswer(i -> migrations.stream().filter(v -> i.getArgument(0).equals(v.getSuggestionNo())).findFirst().orElse(null));
        when(testMapper.selectByCaseNo(any())).thenAnswer(i -> tests.stream().filter(v -> i.getArgument(0).equals(v.getCaseNo())).findFirst().orElse(null));
        when(itemMapper.selectByItemNo(any())).thenAnswer(i -> items.stream().filter(v -> i.getArgument(0).equals(v.getItemNo())).findFirst().orElse(null));
        when(migrationMapper.selectById(any())).thenAnswer(i -> migrations.stream().filter(v -> i.getArgument(0).equals(v.getId())).findFirst().orElse(null));
        when(testMapper.selectById(any())).thenAnswer(i -> tests.stream().filter(v -> i.getArgument(0).equals(v.getId())).findFirst().orElse(null));
        when(stageMapper.selectById(any())).thenAnswer(i -> stages.stream().filter(v -> i.getArgument(0).equals(v.getId())).findFirst().orElse(null));
        when(itemMapper.selectById(any())).thenAnswer(i -> items.stream().filter(v -> i.getArgument(0).equals(v.getId())).findFirst().orElse(null));
        when(migrationMapper.selectListByTaskId(7L)).thenAnswer(i -> List.copyOf(migrations));
        when(testMapper.selectListByTaskId(7L)).thenAnswer(i -> List.copyOf(tests));
        when(stageMapper.selectListByTaskId(7L)).thenAnswer(i -> List.copyOf(stages));
        when(itemMapper.selectListByTaskId(7L)).thenAnswer(i -> List.copyOf(items));
        when(copyMapper.selectListByTaskId(7L)).thenReturn(List.of());
    }

    @Test void generatesDeterministicTaskScopedPlanningAndReplaysWithoutDuplicates() {
        var program = new RpglemaProgramModelDO(); program.setId(11L); program.setTaskId(7L); program.setProjectId(8L);
        program.setProgramName("ORDERFLOW"); program.setInferredEntryFlag(true); program.setFileAccessCount(2); program.setProjectionStatus("RESOLVED");
        var file = new RpglemaDbFileModelDO(); file.setId(12L); file.setTaskId(7L); file.setProjectId(8L);
        file.setObjectName("ORDERS"); file.setObjectType("PF"); file.setInferredKeyTableFlag(true); file.setProjectionStatus("RESOLVED");
        var rule = new RpglemaBusinessRuleCandidateDO(); rule.setId(13L); rule.setRuleNo("BR-13"); rule.setRuleTitle("订单状态校验"); rule.setRuleSummary("状态必须有效");
        var risk = new RpglemaRiskCandidateDO(); risk.setId(14L); risk.setRiskNo("RK-14"); risk.setRiskTitle("关键表写入"); risk.setRiskDescription("需要事务保护"); risk.setRiskLevel("HIGH");
        when(programMapper.selectListByTaskId(7L)).thenReturn(List.of(program));
        when(procedureMapper.selectListByProgramId(11L)).thenReturn(List.of());
        when(dbFileMapper.selectListByTaskId(7L)).thenReturn(List.of(file));
        when(ruleMapper.selectListByTaskId(7L)).thenReturn(List.of(rule));
        when(riskMapper.selectListByTaskId(7L)).thenReturn(List.of(risk));

        var first = service.generate(8L, 7L, 9L, "cn.fleet.app.orders");
        assertEquals(new RpglemaPlanningGenerationOutcome(4, 10, 6, 17), first);
        assertEquals(Set.of("PROGRAM", "INTEGRATION", "RULE", "RISK", "DATA_ACCESS", "FIELD_BOUNDARY", "MIGRATION_REGRESSION"),
                tests.stream().map(RpglemaTestSuggestionDO::getCaseType).collect(java.util.stream.Collectors.toSet()));
        assertEquals(1, items.stream().filter(i -> "PILOT".equals(i.getItemCategory())).count());
        assertEquals(List.of(1, 2, 3, 4, 5, 6), stages.stream().map(RpglemaRoadmapStageDO::getStageNo).toList());
        assertTrue(migrations.stream().allMatch(i -> i.getSuggestionNo().startsWith("MS-7-")));
        assertTrue(tests.stream().allMatch(i -> i.getCaseNo().startsWith("TC-7-")));

        assertEquals(new RpglemaPlanningGenerationOutcome(0, 0, 0, 0),
                service.generate(8L, 7L, 9L, "cn.fleet.app.orders"));

        var confirmation = new RpglemaPlanningConfirmReqVO(); confirmation.setConfirmStatus("CONFIRMED"); confirmation.setManualRemark(" reviewed ");
        service.confirmMigration(8L, migrations.get(0).getId(), confirmation, 9L);
        service.confirmTest(8L, tests.get(0).getId(), confirmation, 9L);
        assertEquals("CONFIRMED", migrations.get(0).getConfirmStatus()); assertEquals(9L, tests.get(0).getConfirmedBy());
        assertEquals("reviewed", migrations.get(0).getManualRemark()); assertNotNull(tests.get(0).getConfirmedTime());
        var stageUpdate = new RpglemaRoadmapStageUpdateReqVO(); stageUpdate.setStageStatus("IN_PROGRESS"); stageUpdate.setConfirmStatus("CONFIRMED");
        service.updateStage(8L, stages.get(0).getId(), stageUpdate, 9L);
        assertEquals("IN_PROGRESS", stages.get(0).getStageStatus()); assertEquals("CONFIRMED", stages.get(0).getConfirmStatus());

        var migrationUpdate = new RpglemaMigrationUpdateReqVO(); migrationUpdate.setTargetPackage(" cn.fleet.app.reviewed ");
        migrationUpdate.setTargetClassName("ReviewedService"); migrationUpdate.setSuggestionContent(" reviewed migration ");
        migrationUpdate.setManualRemark(" owner edit "); service.updateMigration(8L, migrations.get(0).getId(), migrationUpdate, 9L);
        assertEquals("cn.fleet.app.reviewed", migrations.get(0).getTargetPackage());
        assertEquals("ReviewedService", migrations.get(0).getTargetClassName()); assertEquals("owner edit", migrations.get(0).getManualRemark());

        var testUpdate = new RpglemaTestUpdateReqVO(); testUpdate.setCaseName("人工修订用例"); testUpdate.setPriority("HIGH");
        testUpdate.setTestObjective("修订目标"); service.updateTest(8L, tests.get(0).getId(), testUpdate, 9L);
        assertEquals("人工修订用例", tests.get(0).getCaseName()); assertEquals("HIGH", tests.get(0).getPriority());

        var itemUpdate = new RpglemaRoadmapItemUpdateReqVO(); itemUpdate.setItemCategory("DEFERRED");
        itemUpdate.setItemName("人工暂缓"); itemUpdate.setReason("等待依赖"); itemUpdate.setStageId(stages.get(2).getId());
        service.updateItem(8L, items.get(0).getId(), itemUpdate, 9L);
        assertEquals("DEFERRED", items.get(0).getItemCategory()); assertEquals(stages.get(2).getId(), items.get(0).getStageId());

        var pageRequest = new RpglemaPlanningPageReqVO(); pageRequest.setTaskId(7L); pageRequest.setPageNo(1); pageRequest.setPageSize(20);
        when(migrationMapper.selectPageByTaskId(7L, pageRequest)).thenReturn(new PageResult<RpglemaMigrationSuggestionDO>(List.of(migrations.get(0)), (long) migrations.size()));
        when(testMapper.selectPageByTaskId(7L, pageRequest)).thenReturn(new PageResult<RpglemaTestSuggestionDO>(List.of(tests.get(0)), (long) tests.size()));
        when(itemMapper.selectPageByTaskId(7L, pageRequest)).thenReturn(new PageResult<RpglemaRoadmapItemDO>(List.of(items.get(0)), (long) items.size()));
        assertEquals(migrations.size(), service.pageMigrations(8L, pageRequest, 9L).getTotal());
        assertEquals(tests.size(), service.pageTests(8L, pageRequest, 9L).getTotal());
        assertEquals(items.size(), service.pageItems(8L, pageRequest, 9L).getTotal());
        assertEquals(migrations.get(0).getSuggestionNo(), service.migrationDetail(8L, 7L, migrations.get(0).getId(), 9L).suggestionNo());
    }

    @Test void stableNumbersChangeAcrossTasksAndRemainStableWithinTask() {
        String first = RpglemaPlanningGenerationService.stableNo("MS", 7L, "PROGRAM", 1L);
        assertEquals(first, RpglemaPlanningGenerationService.stableNo("MS", 7L, "PROGRAM", 1L));
        assertNotEquals(first, RpglemaPlanningGenerationService.stableNo("MS", 8L, "PROGRAM", 1L));
    }

    private static <T> int insert(T value, List<T> target, long base) {
        long id = base + target.size();
        if (value instanceof RpglemaMigrationSuggestionDO item) item.setId(id);
        else if (value instanceof RpglemaTestSuggestionDO item) item.setId(id);
        else if (value instanceof RpglemaRoadmapStageDO item) item.setId(id);
        else if (value instanceof RpglemaRoadmapItemDO item) item.setId(id);
        target.add(value); return 1;
    }
}
