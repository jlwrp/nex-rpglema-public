package cn.fleet.app.rpglema.service.report;

import cn.fleet.app.rpglema.config.RpglemaStorageProperties;
import cn.fleet.app.rpglema.config.report.RpglemaReportProperties;
import cn.fleet.app.rpglema.controller.admin.report.vo.RpglemaReportGenerateReqVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaCallRelationDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaRelationProjectionManifestDO;
import cn.fleet.app.rpglema.dal.dataobject.report.RpglemaReportAggregateRow;
import cn.fleet.app.rpglema.dal.dataobject.report.RpglemaReportDO;
import cn.fleet.app.rpglema.dal.dataobject.planning.*;
import cn.fleet.app.rpglema.dal.dataobject.ai.RpglemaAiGenerationRecordDO;
import cn.fleet.app.rpglema.dal.dataobject.rule.RpglemaBusinessRuleCandidateDO;
import cn.fleet.app.rpglema.dal.dataobject.rule.RpglemaBusinessRuleDecisionDO;
import cn.fleet.app.rpglema.dal.dataobject.risk.RpglemaRiskCandidateDO;
import cn.fleet.app.rpglema.dal.dataobject.risk.RpglemaRiskDecisionDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.dal.mysql.report.RpglemaReportMapper;
import cn.fleet.app.rpglema.dal.mysql.report.RpglemaReportFactMapper;
import cn.fleet.app.rpglema.dal.mysql.rule.RpglemaBusinessRuleCandidateMapper;
import cn.fleet.app.rpglema.dal.mysql.rule.RpglemaBusinessRuleDecisionMapper;
import cn.fleet.app.rpglema.dal.mysql.risk.RpglemaRiskCandidateMapper;
import cn.fleet.app.rpglema.dal.mysql.risk.RpglemaRiskDecisionMapper;
import cn.fleet.app.rpglema.dal.mysql.planning.*;
import cn.fleet.app.rpglema.dal.mysql.ai.RpglemaAiGenerationRecordMapper;
import cn.fleet.app.rpglema.enums.analysis.RpglemaAnalysisTaskStatus;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.app.rpglema.storage.RpglemaSourceStorage;
import cn.fleet.framework.common.exception.ServiceException;
import cn.fleet.module.system.api.permission.PermissionApi;
import cn.fleet.framework.tenant.core.context.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaReportServiceImplTest {
    @TempDir private Path tempDir;
    @Mock private RpglemaProjectService projectService;
    @Mock private PermissionApi permissionApi;
    @Mock private RpglemaAnalysisTaskMapper taskMapper;
    @Mock private RpglemaRelationProjectionManifestMapper manifestMapper;
    @Mock private RpglemaProgramModelMapper programMapper;
    @Mock private RpglemaProcedureModelMapper procedureMapper;
    @Mock private RpglemaDbFileModelMapper dbFileMapper;
    @Mock private RpglemaDbFieldModelMapper dbFieldMapper;
    @Mock private RpglemaReportFactMapper factMapper;
    @Mock private RpglemaReportMapper reportMapper;
    @Mock private RpglemaBusinessRuleCandidateMapper ruleMapper;
    @Mock private RpglemaBusinessRuleDecisionMapper ruleDecisionMapper;
    @Mock private RpglemaRiskCandidateMapper riskMapper;
    @Mock private RpglemaRiskDecisionMapper riskDecisionMapper;
    @Mock private RpglemaMigrationSuggestionMapper migrationMapper;
    @Mock private RpglemaTestSuggestionMapper testMapper;
    @Mock private RpglemaRoadmapStageMapper roadmapStageMapper;
    @Mock private RpglemaRoadmapItemMapper roadmapItemMapper;
    @Mock private RpglemaObjectTagMapper objectTagMapper;
    @Mock private RpglemaAiGenerationRecordMapper aiMapper;
    private RpglemaSourceStorage storage;
    private RpglemaReportServiceImpl service;

    @BeforeEach
    void setUp() {
        RpglemaStorageProperties storageProperties = new RpglemaStorageProperties();
        storageProperties.setRootPath(tempDir.resolve("storage").toString());
        storage = new RpglemaSourceStorage(storageProperties);
        service = new RpglemaReportServiceImpl();
        ReflectionTestUtils.setField(service, "projectService", projectService);
        ReflectionTestUtils.setField(service, "permissionApi", permissionApi);
        ReflectionTestUtils.setField(service, "taskMapper", taskMapper);
        ReflectionTestUtils.setField(service, "manifestMapper", manifestMapper);
        ReflectionTestUtils.setField(service, "programMapper", programMapper);
        ReflectionTestUtils.setField(service, "procedureMapper", procedureMapper);
        ReflectionTestUtils.setField(service, "dbFileMapper", dbFileMapper);
        ReflectionTestUtils.setField(service, "dbFieldMapper", dbFieldMapper);
        ReflectionTestUtils.setField(service, "factMapper", factMapper);
        ReflectionTestUtils.setField(service, "reportMapper", reportMapper);
        ReflectionTestUtils.setField(service, "ruleMapper", ruleMapper);
        ReflectionTestUtils.setField(service, "ruleDecisionMapper", ruleDecisionMapper);
        ReflectionTestUtils.setField(service, "riskMapper", riskMapper);
        ReflectionTestUtils.setField(service, "riskDecisionMapper", riskDecisionMapper);
        ReflectionTestUtils.setField(service, "migrationMapper", migrationMapper);
        ReflectionTestUtils.setField(service, "testMapper", testMapper);
        ReflectionTestUtils.setField(service, "roadmapStageMapper", roadmapStageMapper);
        ReflectionTestUtils.setField(service, "roadmapItemMapper", roadmapItemMapper);
        ReflectionTestUtils.setField(service, "objectTagMapper", objectTagMapper);
        ReflectionTestUtils.setField(service, "aiMapper", aiMapper);
        ReflectionTestUtils.setField(service, "storage", storage);
        ReflectionTestUtils.setField(service, "properties", new RpglemaReportProperties());
        TenantContextHolder.setTenantId(7L);
    }

    @AfterEach
    void tearDown() { TenantContextHolder.clear(); }

    @Test
    void generatesEscapedImmutableCallReportAndVerifiesContent() throws Exception {
        stubProject(true);
        RpglemaAnalysisTaskDO task = task(RpglemaAnalysisTaskStatus.PARTIAL);
        when(taskMapper.selectById(41L)).thenReturn(task);
        RpglemaCallRelationDO later = call(81L, 11L, 21L, 1,
                "<script>alert(1)</script>|TARGET", "UNRESOLVED", 0);
        RpglemaCallRelationDO earlier = call(82L, 10L, 20L, 2,
                "FIRST", "AMBIGUOUS", 2);
        when(factMapper.countCalls(9L, 41L)).thenReturn(2L);
        when(factMapper.groupCallResolution(9L, 41L)).thenReturn(List.of(
                aggregate("AMBIGUOUS", null, 1L), aggregate("UNRESOLVED", null, 1L)));
        when(factMapper.groupCallType(9L, 41L)).thenReturn(List.of(aggregate("CALL", null, 2L)));
        when(factMapper.selectCallEvidence(9L, 41L, 100)).thenReturn(List.of(earlier, later));
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest(41L, 0, 2, 0, 0));
        doAnswer(invocation -> { invocation.<RpglemaReportDO>getArgument(0).setId(91L); return 1; })
                .when(reportMapper).insert(any(RpglemaReportDO.class));
        RpglemaReportGenerateReqVO request = request("调用<script>", "call");

        assertEquals(91L, service.generate(9L, request, 20L));

        ArgumentCaptor<RpglemaReportDO> captor = ArgumentCaptor.forClass(RpglemaReportDO.class);
        verify(reportMapper).insert(captor.capture());
        RpglemaReportDO report = captor.getValue();
        assertEquals("CALL", report.getReportType());
        assertFalse(Path.of(report.getMarkdownObjectKey()).isAbsolute());
        assertEquals(64, report.getInputDigest().length());
        assertEquals(2, report.getRenderedEvidenceRows());
        String markdown = Files.readString(storage.resolveObjectKey(report.getMarkdownObjectKey()));
        String html = Files.readString(storage.resolveObjectKey(report.getHtmlObjectKey()));
        assertTrue(markdown.contains("UNRESOLVED"));
        assertTrue(markdown.indexOf("FIRST") < markdown.indexOf("TARGET"));
        assertFalse(html.contains("<script>"));
        when(reportMapper.selectById(91L)).thenReturn(report);
        assertEquals(report.getMarkdownDigest(), service.getContent(9L, 91L, "markdown", 20L).getDigest());
    }

    @Test
    void systemDependenciesAreShownSeparatelyAndExcludedFromUnresolvedSummary() throws Exception {
        stubProject(true);
        when(taskMapper.selectById(41L)).thenReturn(task(RpglemaAnalysisTaskStatus.SUCCESS));
        when(factMapper.countCalls(9L,41L)).thenReturn(1L);
        when(factMapper.groupCallResolution(9L,41L)).thenReturn(List.of(aggregate("EXTERNAL",null,1L)));
        var relations=manifest(41L,0,1,0,0); relations.setProjectionVersion("RELATION-3");
        when(manifestMapper.selectByTaskId(41L)).thenReturn(relations);
        doAnswer(invocation -> { invocation.<RpglemaReportDO>getArgument(0).setId(91L); return 1; }).when(reportMapper).insert(any(RpglemaReportDO.class));
        service.generate(9L,request("系统依赖摘要","SUMMARY"),20L);
        var captor=ArgumentCaptor.forClass(RpglemaReportDO.class); verify(reportMapper).insert(captor.capture());
        String markdown=Files.readString(storage.resolveObjectKey(captor.getValue().getMarkdownObjectKey()));
        assertTrue(markdown.contains("EXTERNAL（已识别外部依赖）"));
        assertTrue(markdown.contains("未唯一解析的关系：0 条"));
        assertTrue(markdown.contains("| 调用 | 0 | 0 | 0 | 1 |"));
    }

    @Test
    void rejectsManifestCountMismatchWithoutPublishingObjects() throws Exception {
        stubProject(true);
        when(taskMapper.selectById(41L)).thenReturn(task(RpglemaAnalysisTaskStatus.SUCCESS));
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest(41L, 0, 1, 0, 0));

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.generate(9L, request("摘要", "SUMMARY"), 20L));

        assertEquals(REPORT_INPUT_INVALID.getCode(), error.getCode());
        verify(reportMapper, never()).insert(any(RpglemaReportDO.class));
        long files = 0;
        if (Files.exists(tempDir.resolve("storage"))) {
            try (Stream<Path> paths = Files.walk(tempDir.resolve("storage"))) {
                files = paths.filter(Files::isRegularFile).count();
            }
        }
        assertEquals(0L, files);
    }

    @Test
    void rejectsGenerationForRegularMember() {
        stubProject(false);

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.generate(9L, request("摘要", "SUMMARY"), 20L));

        assertEquals(PROJECT_ACCESS_DENIED.getCode(), error.getCode());
        verifyNoInteractions(taskMapper, manifestMapper, reportMapper);
    }

    @Test
    void detectsTamperedStoredContent() throws Exception {
        stubProject(true);
        when(taskMapper.selectById(41L)).thenReturn(task(RpglemaAnalysisTaskStatus.SUCCESS));
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest(41L, 0, 0, 0, 0));
        doAnswer(invocation -> { invocation.<RpglemaReportDO>getArgument(0).setId(92L); return 1; })
                .when(reportMapper).insert(any(RpglemaReportDO.class));
        service.generate(9L, request("摘要", "SUMMARY"), 20L);
        ArgumentCaptor<RpglemaReportDO> captor = ArgumentCaptor.forClass(RpglemaReportDO.class);
        verify(reportMapper).insert(captor.capture());
        RpglemaReportDO report = captor.getValue();
        when(reportMapper.selectById(92L)).thenReturn(report);
        Files.writeString(storage.resolveObjectKey(report.getMarkdownObjectKey()), "tampered");

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.getContent(9L, 92L, "MARKDOWN", 20L));
        assertEquals(REPORT_CONTENT_INVALID.getCode(), error.getCode());
    }

    @Test
    void generatesFullMigrationReportWithP1Sections() {
        stubProject(true);
        when(taskMapper.selectById(41L)).thenReturn(task(RpglemaAnalysisTaskStatus.SUCCESS));
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest(41L, 0, 0, 0, 0));
        doAnswer(invocation -> { invocation.<RpglemaReportDO>getArgument(0).setId(94L); return 1; })
                .when(reportMapper).insert(any(RpglemaReportDO.class));
        var migration = new RpglemaMigrationSuggestionDO(); migration.setId(501L); migration.setSuggestionNo("MS-41-A");
        migration.setSourceName("ORDERFLOW"); migration.setTargetLayer("SERVICE"); migration.setTargetClassName("OrderService");
        migration.setConfidence("HIGH"); migration.setConfirmStatus("PENDING");
        when(migrationMapper.selectListByTaskId(41L)).thenReturn(List.of(migration));
        var test = new RpglemaTestSuggestionDO(); test.setId(502L); test.setCaseNo("TC-41-A"); test.setCaseType("PROGRAM");
        test.setCaseName("订单回归"); test.setPriority("HIGH"); test.setConfirmStatus("PENDING");
        when(testMapper.selectListByTaskId(41L)).thenReturn(List.of(test));
        var stage = new RpglemaRoadmapStageDO(); stage.setId(503L); stage.setStageNo(1); stage.setStageName("源码整理");
        stage.setStageStatus("PENDING"); stage.setPriority("HIGH"); stage.setAcceptanceCriteria("缺口已确认"); stage.setConfirmStatus("PENDING");
        when(roadmapStageMapper.selectListByTaskId(41L)).thenReturn(List.of(stage));
        var roadmapItem = new RpglemaRoadmapItemDO(); roadmapItem.setId(504L); roadmapItem.setItemNo("RM-41-A");
        roadmapItem.setItemCategory("PILOT"); roadmapItem.setItemName("迁移试点"); roadmapItem.setPriority("HIGH");
        when(roadmapItemMapper.selectListByTaskId(41L)).thenReturn(List.of(roadmapItem));
        var rule = new RpglemaBusinessRuleCandidateDO(); rule.setId(505L); rule.setRuleNo("BR-41-A");
        rule.setRuleTitle("订单校验"); rule.setCertainty("HIGH"); when(ruleMapper.selectListByTaskId(41L)).thenReturn(List.of(rule));
        var risk = new RpglemaRiskCandidateDO(); risk.setId(506L); risk.setRiskNo("RK-41-A");
        risk.setRiskTitle("关键表写入"); risk.setRiskLevel("HIGH"); when(riskMapper.selectListByTaskId(41L)).thenReturn(List.of(risk));
        var ai = new RpglemaAiGenerationRecordDO(); ai.setId(507L); ai.setTargetType("PROGRAM"); ai.setTargetId(31L);
        ai.setGenerationType("SUMMARY"); ai.setGenerationStatus("SUCCESS"); ai.setConfirmStatus("PENDING");
        when(aiMapper.selectListByTaskId(41L)).thenReturn(List.of(ai));
        assertEquals(94L, service.generate(9L, request("完整报告", "FULL"), 20L));
        ArgumentCaptor<RpglemaReportDO> captor = ArgumentCaptor.forClass(RpglemaReportDO.class);
        verify(reportMapper).insert(captor.capture()); when(reportMapper.selectById(94L)).thenReturn(captor.getValue());
        String content = service.getContent(9L, 94L, "MARKDOWN", 20L).getContent();
        assertTrue(content.contains("P1 迁移完成度")); assertTrue(content.contains("六阶段路线图"));
        assertTrue(content.contains("AI 输出不替代人工结论")); assertTrue(content.contains("业务规则与风险事实"));
        assertTrue(content.contains("AI 尝试标识")); assertTrue(content.contains("| 507 | PROGRAM:31 |"));
        assertTrue(content.contains("待确认事项")); assertTrue(content.contains("| MIGRATION | MS-41-A | PENDING |"));
    }

    @Test
    void selectsNewestEligibleManifestTaskWhenTaskIdIsOmitted() {
        stubProject(true);
        RpglemaRelationProjectionManifestDO newest = manifest(42L, 0, 0, 0, 0);
        RpglemaRelationProjectionManifestDO eligible = manifest(41L, 0, 0, 0, 0);
        RpglemaAnalysisTaskDO running = task(RpglemaAnalysisTaskStatus.RUNNING);
        running.setId(42L);
        when(manifestMapper.selectListByProjectId(9L)).thenReturn(List.of(newest, eligible));
        when(taskMapper.selectById(42L)).thenReturn(running);
        when(taskMapper.selectById(41L)).thenReturn(task(RpglemaAnalysisTaskStatus.SUCCESS));
        when(manifestMapper.selectByTaskId(41L)).thenReturn(eligible);
        doAnswer(invocation -> { invocation.<RpglemaReportDO>getArgument(0).setId(93L); return 1; })
                .when(reportMapper).insert(any(RpglemaReportDO.class));
        RpglemaReportGenerateReqVO request = request("最新摘要", "SUMMARY");
        request.setTaskId(null);

        assertEquals(93L, service.generate(9L, request, 20L));

        ArgumentCaptor<RpglemaReportDO> captor = ArgumentCaptor.forClass(RpglemaReportDO.class);
        verify(reportMapper).insert(captor.capture());
        assertEquals(41L, captor.getValue().getTaskId());
    }

    @Test
    void manualConclusionsAreEscapedBoundToInputDigestAndNeverReplaceOriginalFacts() throws Exception {
        stubProject(true);
        when(taskMapper.selectById(41L)).thenReturn(task(RpglemaAnalysisTaskStatus.PARTIAL));
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest(41L,0,0,0,0));
        var rule = new RpglemaBusinessRuleCandidateDO(); rule.setId(501L); rule.setRuleNo("BR-41-A");
        rule.setRuleTitle("Generated rule"); rule.setCertainty("HIGH");
        var risk = new RpglemaRiskCandidateDO(); risk.setId(502L); risk.setRiskNo("RK-41-A");
        risk.setRiskTitle("Generated risk"); risk.setRiskLevel("HIGH");
        when(ruleMapper.selectListByTaskId(41L)).thenReturn(List.of(rule));
        when(riskMapper.selectListByTaskId(41L)).thenReturn(List.of(risk));
        var rd = new RpglemaBusinessRuleDecisionDO(); rd.setProjectId(9L); rd.setTaskId(41L); rd.setCandidateId(501L);
        rd.setDecisionStatus("CONFIRMED"); rd.setManualTitle("Human <script>alert(1)</script>|review");
        rd.setManualSummary("Human summary"); rd.setManualRemark("Reviewed independently");
        var kd = new RpglemaRiskDecisionDO(); kd.setProjectId(9L); kd.setTaskId(41L); kd.setCandidateId(502L);
        kd.setDecisionStatus("RESOLVED"); kd.setManualLevel("CRITICAL"); kd.setManualRemark("Technical resolution");
        when(ruleDecisionMapper.selectByCandidateIds(List.of(501L))).thenReturn(List.of(rd));
        when(riskDecisionMapper.selectByCandidateIds(List.of(502L))).thenReturn(List.of(kd));
        long[] sequence = {94L};
        doAnswer(i -> { i.<RpglemaReportDO>getArgument(0).setId(sequence[0]++); return 1; })
                .when(reportMapper).insert(any(RpglemaReportDO.class));
        service.generate(9L,request("Manual proof","FULL"),20L);
        var reports = ArgumentCaptor.forClass(RpglemaReportDO.class);
        verify(reportMapper).insert(reports.capture()); var first = reports.getValue();
        when(reportMapper.selectById(94L)).thenReturn(first);
        String markdown = service.getContent(9L,94L,"MARKDOWN",20L).getContent();
        String html = service.getContent(9L,94L,"HTML",20L).getContent();
        assertEquals("REPORT-5",first.getRendererVersion());
        assertTrue(first.getInputDescriptor().length() <= 2000);
        assertTrue(markdown.contains("Generated rule")); assertTrue(markdown.contains("Human summary"));
        assertTrue(markdown.contains("CONFIRMED")); assertTrue(markdown.contains("HIGH | CRITICAL | RESOLVED"));
        assertFalse(html.contains("<script>")); assertTrue(html.contains("Human summary"));
        assertEquals("Generated rule",rule.getRuleTitle()); assertEquals("HIGH",risk.getRiskLevel());
        rd.setManualTitle("Changed human conclusion");
        service.generate(9L,request("Second proof","FULL"),20L);
        verify(reportMapper,times(2)).insert(reports.capture());
        assertNotEquals(first.getInputDigest(),reports.getAllValues().getLast().getInputDigest());
        assertEquals(markdown,service.getContent(9L,94L,"MARKDOWN",20L).getContent());
    }

    @Test
    void reportRejectsManualConclusionsFromAnotherTaskBeforePublication() {
        stubProject(true);
        when(taskMapper.selectById(41L)).thenReturn(task(RpglemaAnalysisTaskStatus.SUCCESS));
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest(41L,0,0,0,0));
        var rule = new RpglemaBusinessRuleCandidateDO(); rule.setId(501L);
        when(ruleMapper.selectListByTaskId(41L)).thenReturn(List.of(rule));
        var foreign = new RpglemaBusinessRuleDecisionDO(); foreign.setProjectId(9L);
        foreign.setTaskId(42L); foreign.setCandidateId(501L); foreign.setManualTitle("Foreign");
        when(ruleDecisionMapper.selectByCandidateIds(List.of(501L))).thenReturn(List.of(foreign));
        assertEquals(REPORT_GENERATION_FAILED.getCode(),assertThrows(ServiceException.class,
                () -> service.generate(9L,request("Invalid proof","FULL"),20L)).getCode());
        verify(reportMapper,never()).insert(any(RpglemaReportDO.class));
    }

    @Test
    void comparesActualRenderedContentWithoutChangingStoredBytesOrUsingLatestTask() throws Exception {
        var migration = new RpglemaMigrationSuggestionDO(); migration.setId(501L);
        migration.setTargetClassName("Before");
        when(migrationMapper.selectListByTaskId(41L)).thenReturn(List.of(migration));
        var row = generateComparable("FULL");
        byte[] markdown = service.getDownload(9L, 91L, "MARKDOWN", 20L).content();
        byte[] html = service.getDownload(9L, 91L, "HTML", 20L).content();
        assertEquals(0, row.getGeneratedTime().getNano(), "Database timestamp precision must not cause a false change");
        assertEquals("MATCHED", service.compare(9L, 91L, 20L).getState());
        migration.setTargetClassName("After"); // same list size, different displayed content
        assertEquals("CHANGED", service.compare(9L, 91L, 20L).getState());
        assertArrayEquals(markdown, service.getDownload(9L, 91L, "MARKDOWN", 20L).content());
        assertArrayEquals(html, service.getDownload(9L, 91L, "HTML", 20L).content());
        verify(manifestMapper, never()).selectListByProjectId(anyLong());
        verify(reportMapper, never()).updateById(any(RpglemaReportDO.class));
    }

    @Test
    void detectsSameCountTestRoadmapAndManualDecisionEditsButLimitsComparisonToRenderedFields() {
        var test = new RpglemaTestSuggestionDO(); test.setId(501L); test.setCaseName("Before");
        var stage = new RpglemaRoadmapStageDO(); stage.setId(502L); stage.setAcceptanceCriteria("Before");
        var item = new RpglemaRoadmapItemDO(); item.setId(503L); item.setItemName("Before");
        var rule = new RpglemaBusinessRuleCandidateDO(); rule.setId(504L); rule.setRuleTitle("Original");
        var decision = new RpglemaBusinessRuleDecisionDO(); decision.setProjectId(9L); decision.setTaskId(41L);
        decision.setCandidateId(504L); decision.setManualSummary("Before");
        when(testMapper.selectListByTaskId(41L)).thenReturn(List.of(test));
        when(roadmapStageMapper.selectListByTaskId(41L)).thenReturn(List.of(stage));
        when(roadmapItemMapper.selectListByTaskId(41L)).thenReturn(List.of(item));
        when(ruleMapper.selectListByTaskId(41L)).thenReturn(List.of(rule));
        when(ruleDecisionMapper.selectByCandidateIds(List.of(504L))).thenReturn(List.of(decision));
        generateComparable("FULL");
        assertEquals("MATCHED", service.compare(9L, 91L, 20L).getState());
        test.setCaseName("After"); assertEquals("CHANGED", service.compare(9L, 91L, 20L).getState());
        test.setCaseName("Before"); stage.setAcceptanceCriteria("After"); assertEquals("CHANGED", service.compare(9L, 91L, 20L).getState());
        stage.setAcceptanceCriteria("Before"); item.setItemName("After"); assertEquals("CHANGED", service.compare(9L, 91L, 20L).getState());
        item.setItemName("Before"); decision.setManualSummary("After"); assertEquals("CHANGED", service.compare(9L, 91L, 20L).getState());
        decision.setManualSummary("Before"); test.setInputData("Not rendered by this report");
        var result = service.compare(9L, 91L, 20L);
        assertEquals("MATCHED", result.getState()); assertEquals("RENDERED_CONTENT_ONLY", result.getReason());
    }

    @Test
    void returnsUnknownForOldRendererWithoutReadingCurrentFactsOrRewritingReport() {
        var row = new RpglemaReportDO(); row.setId(91L); row.setProjectId(9L); row.setTaskId(41L);
        row.setRendererVersion("REPORT-4"); row.setReportStatus("COMPLETED");
        when(projectService.getProject(9L,20L)).thenReturn(new RpglemaProjectDO());
        when(reportMapper.selectById(91L)).thenReturn(row);
        var result = service.compare(9L,91L,20L);
        assertEquals("UNKNOWN",result.getState()); assertEquals("LEGACY_BASELINE",result.getReason());
        verifyNoInteractions(permissionApi, taskMapper, factMapper, migrationMapper);
        verify(reportMapper,never()).updateById(any(RpglemaReportDO.class));
    }

    @Test
    void permissionDenialDoesNotReadCurrentFactsOrRevealChangeState() {
        generateComparable("FULL");
        clearInvocations(taskMapper, manifestMapper, factMapper, ruleMapper, migrationMapper);
        when(permissionApi.hasAnyPermissions(20L,"rpglema:rule:query")).thenReturn(false);
        var result=service.compare(9L,91L,20L);
        assertEquals("UNKNOWN",result.getState()); assertEquals("PERMISSION_REQUIRED",result.getReason());
        verifyNoInteractions(taskMapper,manifestMapper,factMapper,ruleMapper,migrationMapper);
    }

    @Test
    void missingOriginalTaskAndInvalidBaselineStayUnknownWithoutFallback() {
        var row=generateComparable("SUMMARY");
        when(taskMapper.selectById(41L)).thenReturn(null);
        assertEquals("INPUT_UNAVAILABLE",service.compare(9L,91L,20L).getReason());
        row.setInputDescriptor("forged baseline");
        assertEquals("BASELINE_INVALID",service.compare(9L,91L,20L).getReason());
        verify(manifestMapper,never()).selectListByProjectId(anyLong());
    }

    @Test
    void comparisonRejectsForeignReportAndProjectDenialBeforeCompatibilityHandling() {
        var row=new RpglemaReportDO(); row.setProjectId(10L); row.setReportStatus("COMPLETED");
        when(projectService.getProject(9L,20L)).thenReturn(new RpglemaProjectDO());
        when(reportMapper.selectById(91L)).thenReturn(row);
        assertEquals(REPORT_NOT_EXISTS.getCode(),assertThrows(ServiceException.class,()->service.compare(9L,91L,20L)).getCode());
        when(projectService.getProject(9L,20L)).thenThrow(new IllegalStateException("denied"));
        assertThrows(IllegalStateException.class,()->service.compare(9L,91L,20L));
        verifyNoInteractions(permissionApi, taskMapper, factMapper);
    }

    @Test
    void tamperedReportNeverClaimsMatchedAndNonFullComparisonAvoidsPrivatePlanningReads() throws Exception {
        var row=generateComparable("CALL");
        assertEquals("MATCHED",service.compare(9L,91L,20L).getState());
        verifyNoInteractions(ruleMapper,riskMapper,migrationMapper,testMapper,roadmapStageMapper,objectTagMapper,aiMapper);
        Files.writeString(storage.resolveObjectKey(row.getHtmlObjectKey()),"tampered");
        assertEquals("UNKNOWN",service.compare(9L,91L,20L).getState());
    }

    private RpglemaReportDO generateComparable(String type) {
        stubProject(true);
        when(taskMapper.selectById(41L)).thenReturn(task(RpglemaAnalysisTaskStatus.PARTIAL));
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest(41L,0,0,0,0));
        when(permissionApi.hasAnyPermissions(eq(20L),anyString())).thenReturn(true);
        doAnswer(invocation->{invocation.<RpglemaReportDO>getArgument(0).setId(91L);return 1;}).when(reportMapper).insert(any(RpglemaReportDO.class));
        service.generate(9L,request("Comparable proof",type),20L);
        var capture=ArgumentCaptor.forClass(RpglemaReportDO.class); verify(reportMapper).insert(capture.capture());
        when(reportMapper.selectById(91L)).thenReturn(capture.getValue());
        return capture.getValue();
    }

    private void stubProject(boolean manager) {
        RpglemaProjectDO project = new RpglemaProjectDO(); project.setId(9L);
        project.setProjectCode("P0"); project.setProjectName("P0 项目");
        when(projectService.getProject(9L, 20L)).thenReturn(project);
        when(projectService.isProjectOwnerOrAdmin(9L, 20L)).thenReturn(manager);
    }

    private RpglemaAnalysisTaskDO task(String status) {
        RpglemaAnalysisTaskDO task = new RpglemaAnalysisTaskDO(); task.setId(41L); task.setProjectId(9L);
        task.setTaskNo("RPA-41"); task.setTaskStatus(status); task.setUploadBatchId(10L);
        task.setTotalFileCount(2); task.setSuccessFileCount(1); task.setPartialFileCount(1);
        task.setFailedFileCount(0); return task;
    }

    private RpglemaRelationProjectionManifestDO manifest(Long taskId, int copies, int calls, int accesses,
                                                         int dbRelations) {
        RpglemaRelationProjectionManifestDO row = new RpglemaRelationProjectionManifestDO();
        row.setProjectId(9L); row.setTaskId(taskId); row.setProjectionVersion("RELATION-1");
        row.setProjectionStatus("COMPLETED"); row.setCopyRelationCount(copies); row.setCallRelationCount(calls);
        row.setFileAccessRelationCount(accesses); row.setDbFileRelationCount(dbRelations);
        row.setTotalRelationCount(copies + calls + accesses + dbRelations);
        row.setRelationDigest("a".repeat(64)); return row;
    }

    private RpglemaCallRelationDO call(Long id, Long sourceFileId, Long parseResultId, int ordinal,
                                       String name, String status, int candidates) {
        RpglemaCallRelationDO row = new RpglemaCallRelationDO();
        row.setId(id); row.setProjectId(9L); row.setTaskId(41L); row.setSourceFileId(sourceFileId);
        row.setParseResultId(parseResultId); row.setFactOrdinal(ordinal); row.setCallerProgramId(31L);
        row.setCallName(name); row.setCallType("CALL"); row.setSourceLine(12);
        row.setResolutionStatus(status); row.setCandidateCount(candidates); return row;
    }

    private RpglemaReportAggregateRow aggregate(String first, String second, Long count) {
        RpglemaReportAggregateRow row = new RpglemaReportAggregateRow();
        row.setDimensionOne(first); row.setDimensionTwo(second); row.setRowCount(count); return row;
    }

    private RpglemaReportGenerateReqVO request(String name, String type) {
        RpglemaReportGenerateReqVO request = new RpglemaReportGenerateReqVO();
        request.setTaskId(41L); request.setReportName(name); request.setReportType(type); return request;
    }
}
