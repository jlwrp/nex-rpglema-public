package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.config.RpglemaStorageProperties;
import cn.fleet.app.rpglema.config.analysis.RpglemaAnalysisProperties;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskLogMapper;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceFileMapper;
import cn.fleet.app.rpglema.enums.analysis.RpglemaAnalysisTaskStatus;
import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;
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
import cn.fleet.framework.tenant.core.context.TenantContextHolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaAnalysisTaskRunnerTest {

    @TempDir private Path tempDir;
    @Mock private RpglemaAnalysisTaskMapper taskMapper;
    @Mock private RpglemaAnalysisTaskLogMapper logMapper;
    @Mock private RpglemaSourceParseResultMapper parseResultMapper;
    @Mock private RpglemaSourceFileMapper sourceFileMapper;
    @Mock private RpglemaProjectMapper projectMapper;
    @Mock private RpglemaModelProjectionService modelProjectionService;
    @Mock private RpglemaRelationProjectionService relationProjectionService;
    @Mock private RpglemaSemanticSnapshotService semanticSnapshotService;
    @Mock private RpglemaLineageProjectionService lineageProjectionService;
    @Mock private RpglemaBusinessRuleProjectionService businessRuleProjectionService;
    @Mock private RpglemaRiskProjectionService riskProjectionService;
    private RpglemaAnalysisTaskRunner runner;
    private final List<RpglemaSourceParseResultDO> results = new ArrayList<>();

    @BeforeEach
    void setUp() {
        RpglemaStorageProperties storageProperties = new RpglemaStorageProperties();
        storageProperties.setRootPath(tempDir.resolve("storage").toString());
        runner = new RpglemaAnalysisTaskRunner();
        ReflectionTestUtils.setField(runner, "taskMapper", taskMapper);
        ReflectionTestUtils.setField(runner, "logMapper", logMapper);
        ReflectionTestUtils.setField(runner, "parseResultMapper", parseResultMapper);
        ReflectionTestUtils.setField(runner, "sourceFileMapper", sourceFileMapper);
        ReflectionTestUtils.setField(runner, "projectMapper", projectMapper);
        ReflectionTestUtils.setField(runner, "storage", new RpglemaSourceStorage(storageProperties));
        ReflectionTestUtils.setField(runner, "storageProperties", storageProperties);
        ReflectionTestUtils.setField(runner, "analysisProperties", new RpglemaAnalysisProperties());
        ReflectionTestUtils.setField(runner, "parser", new RpglemaLightSourceParser());
        ReflectionTestUtils.setField(runner, "modelProjectionService", modelProjectionService);
        ReflectionTestUtils.setField(runner, "relationProjectionService", relationProjectionService);
        ReflectionTestUtils.setField(runner, "semanticSnapshotService", semanticSnapshotService);
        ReflectionTestUtils.setField(runner, "lineageProjectionService", lineageProjectionService);
        ReflectionTestUtils.setField(runner, "businessRuleProjectionService", businessRuleProjectionService);
        ReflectionTestUtils.setField(runner, "riskProjectionService", riskProjectionService);
    }

    @Test
    void overlappingSemanticAndProjectionPartialsAreCountedOnceWithImmutableSnapshots() throws Exception {
        doAnswer(invocation -> {
            RpglemaSourceParseResultDO result = invocation.getArgument(0);
            result.setId(100L + results.size());
            results.add(result);
            return 1;
        }).when(parseResultMapper).insert(any(RpglemaSourceParseResultDO.class));
        RpglemaAnalysisTaskDO task = new RpglemaAnalysisTaskDO();
        task.setId(41L);
        task.setProjectId(9L);
        task.setTaskStatus(RpglemaAnalysisTaskStatus.PENDING);
        task.setProgress(0);
        when(taskMapper.selectById(41L)).thenAnswer(invocation -> {
            assertEquals(7L, TenantContextHolder.getTenantId());
            return task;
        });

        RpglemaSourceStorage storage = (RpglemaSourceStorage) ReflectionTestUtils.getField(runner, "storage");
        Path sourcePath = storage.resolveObjectKey("tenants/7/projects/9/uploads/demo/DEMO.RPGLE");
        Files.createDirectories(sourcePath.getParent());
        Files.writeString(sourcePath, "**free\ncall 'WORKER';\n*inlr=*on;\n");
        RpglemaSourceFileDO supported = source(51L, RpglemaSourceFileType.RPGLE,
                "tenants/7/projects/9/uploads/demo/DEMO.RPGLE");
        RpglemaSourceFileDO unsupported = source(52L, RpglemaSourceFileType.OTHER,
                "tenants/7/projects/9/uploads/demo/UNSUPPORTED.unknown");
        unsupported.setRelativePath("demo/UNSUPPORTED.unknown");
        when(sourceFileMapper.selectListByProjectId(9L)).thenReturn(List.of(supported, unsupported));
        when(semanticSnapshotService.supports(RpglemaSourceFileType.RPGLE)).thenReturn(true);
        when(semanticSnapshotService.capture(eq(task), eq(supported), any(RpglemaSourceParseResultDO.class), anyString()))
                .thenReturn(RpglemaSemanticCaptureOutcome.partial("SEMANTIC_RESULT_LIMIT"));
        when(modelProjectionService.project(task)).thenReturn(new RpglemaModelProjectionOutcome(
                Set.of(51L), 1, 0, 0, 0, List.of()));
        when(relationProjectionService.project(task)).thenReturn(new RpglemaRelationProjectionOutcome(
                Set.of(51L), 0, 1, 0, 0, List.of()));
        when(lineageProjectionService.project(task)).thenReturn(new RpglemaLineageProjectionOutcome(
                Set.of(51L), 1, 1, 0, 0, 0, 0, 0, 0, List.of()));
        when(businessRuleProjectionService.project(task)).thenReturn(new RpglemaBusinessRuleProjectionOutcome(2));
        when(riskProjectionService.project(task)).thenReturn(new RpglemaRiskProjectionOutcome(3,
                java.math.BigDecimal.valueOf(12).setScale(2)));

        runner.onTaskCreated(new RpglemaAnalysisTaskCreatedEvent(41L, 7L));

        assertEquals(RpglemaAnalysisTaskStatus.PARTIAL, task.getTaskStatus());
        assertEquals(100, task.getProgress());
        assertEquals(0, task.getSuccessFileCount());
        assertEquals(2, task.getPartialFileCount());
        assertEquals(2, task.getSuccessFileCount() + task.getPartialFileCount() + task.getFailedFileCount());
        assertEquals(2, results.size());
        assertTrue(results.stream().anyMatch(result ->
                "SUCCESS".equals(result.getParseStatus()) && result.getResultJson() != null));
        assertTrue(results.stream().anyMatch(result -> "UNSUPPORTED".equals(result.getParseStatus())));
        verify(sourceFileMapper, times(2)).updateById(any(RpglemaSourceFileDO.class));
        verify(modelProjectionService).project(task);
        verify(relationProjectionService).project(task);
        verify(lineageProjectionService).project(task);
        verify(businessRuleProjectionService).project(task);
        verify(riskProjectionService).project(task);
        verify(semanticSnapshotService).capture(eq(task), eq(supported), any(RpglemaSourceParseResultDO.class),
                anyString());
    }

    @Test
    void legacyOtherBinderIsParsedAndPublishedWithoutReupload() throws Exception {
        doAnswer(invocation -> {
            RpglemaSourceParseResultDO row = invocation.getArgument(0);
            row.setId(100L); results.add(row); return 1;
        }).when(parseResultMapper).insert(any(RpglemaSourceParseResultDO.class));
        var task = new RpglemaAnalysisTaskDO(); task.setId(41L); task.setProjectId(9L);
        task.setTaskStatus(RpglemaAnalysisTaskStatus.PENDING); task.setProgress(0);
        when(taskMapper.selectById(41L)).thenReturn(task);
        var storage = (RpglemaSourceStorage) ReflectionTestUtils.getField(runner, "storage");
        String key = "tenants/7/projects/9/uploads/demo/SERVICE.bnd.txt";
        Path path = storage.resolveObjectKey(key); Files.createDirectories(path.getParent());
        Files.writeString(path, "STRPGMEXP PGMLVL(*CURRENT) SIGNATURE('v1')\nEXPORT SYMBOL('Entry')\nENDPGMEXP\n");
        var file = source(51L, RpglemaSourceFileType.OTHER, key);
        file.setRelativePath("demo/SERVICE.bnd.txt");
        when(sourceFileMapper.selectListByProjectId(9L)).thenReturn(List.of(file));
        when(modelProjectionService.project(task)).thenReturn(new RpglemaModelProjectionOutcome(Set.of(), 0, 0, 0, 0, List.of()));
        when(relationProjectionService.project(task)).thenReturn(new RpglemaRelationProjectionOutcome(Set.of(), 0, 0, 0, 0, List.of()));
        when(lineageProjectionService.project(task)).thenReturn(new RpglemaLineageProjectionOutcome(Set.of(), 0, 0, 0, 0, 0, 0, 0, 0, List.of()));
        when(businessRuleProjectionService.project(task)).thenReturn(new RpglemaBusinessRuleProjectionOutcome(0));
        when(riskProjectionService.project(task)).thenReturn(new RpglemaRiskProjectionOutcome(0, java.math.BigDecimal.ZERO));
        runner.onTaskCreated(new RpglemaAnalysisTaskCreatedEvent(41L, 7L));
        assertEquals(RpglemaAnalysisTaskStatus.SUCCESS, task.getTaskStatus());
        assertEquals(1, task.getSuccessFileCount()); assertEquals(1, results.size());
        var row = results.getFirst();
        assertEquals("BND", row.getObjectType()); assertEquals("SUCCESS", row.getParseStatus());
        assertTrue(RpglemaParserSnapshots.valid(row));
        var parsed = cn.fleet.framework.common.util.json.JsonUtils.parseObject(row.getResultJson(), RpglemaLightParseResult.class);
        assertEquals("STRUCTURE_ONLY", parsed.getAnalysisScope());
        assertEquals("demo/SERVICE.bnd.txt", parsed.getSourceRelativePath());
        assertFalse(parsed.getStructureFacts().getBindings().isEmpty());
        assertTrue(parsed.getFields().isEmpty()); assertTrue(parsed.getCalls().isEmpty());
    }

    @Test
    void noSourceFilesFinishAsFailedInsteadOfRemainingActive() {
        RpglemaAnalysisTaskDO task = new RpglemaAnalysisTaskDO();
        task.setId(42L);
        task.setProjectId(9L);
        task.setTaskStatus(RpglemaAnalysisTaskStatus.PENDING);
        task.setProgress(0);
        when(taskMapper.selectById(42L)).thenReturn(task);
        when(sourceFileMapper.selectListByProjectId(9L)).thenReturn(List.of());

        runner.onTaskCreated(new RpglemaAnalysisTaskCreatedEvent(42L, 7L));

        assertEquals(RpglemaAnalysisTaskStatus.FAILED, task.getTaskStatus());
        assertNotNull(task.getEndTime());
        assertTrue(task.getErrorMessage().contains("项目暂无可分析源码"));
    }

    @Test
    void batchChangedWhileQueuedFailsWithClearReasonBeforeParsing() {
        var task=new RpglemaAnalysisTaskDO(); task.setId(42L); task.setProjectId(9L);
        task.setTaskStatus(RpglemaAnalysisTaskStatus.PENDING); task.setProgress(0);
        task.setUploadBatchId(31L); task.setTotalFileCount(2);
        when(taskMapper.selectById(42L)).thenReturn(task);
        when(sourceFileMapper.selectListByProjectIdAndUploadBatchId(9L,31L)).thenReturn(List.of(source(11L,"RPGLE","unused")));
        runner.onTaskCreated(new RpglemaAnalysisTaskCreatedEvent(42L,7L));
        assertEquals(RpglemaAnalysisTaskStatus.FAILED,task.getTaskStatus());
        assertTrue(task.getErrorMessage().contains("源码已被后续上传替换"));
        verify(modelProjectionService,never()).project(any());
        verify(parseResultMapper,never()).insert(any(RpglemaSourceParseResultDO.class));
    }

    private RpglemaSourceFileDO source(Long id, String type, String objectKey) {
        RpglemaSourceFileDO source = new RpglemaSourceFileDO();
        source.setId(id);
        source.setProjectId(9L);
        source.setUploadBatchId(31L);
        source.setFileName(id + ".source");
        source.setMemberName("OBJ" + id);
        source.setFileType(type);
        source.setEncoding("UTF-8");
        source.setStorageObjectKey(objectKey);
        source.setChecksum("a".repeat(64));
        try {
            var storage=(RpglemaSourceStorage)ReflectionTestUtils.getField(runner,"storage");
            var path=storage.resolveObjectKey(objectKey);
            if (Files.exists(path)) source.setChecksum(RpglemaCopyContext.hash(Files.readAllBytes(path)));
        } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
        return source;
    }
    @Test
    void changedSourceBytesCannotPublishFactsUnderTheUploadedChecksum() throws Exception {
        var storage=(RpglemaSourceStorage)ReflectionTestUtils.getField(runner,"storage");
        var path=storage.resolveObjectKey("tenants/7/projects/9/uploads/demo/TAMPER.RPGLE");
        Files.createDirectories(path.getParent());Files.writeString(path,"**free\nreturn;");
        var file=source(51L,RpglemaSourceFileType.RPGLE,"tenants/7/projects/9/uploads/demo/TAMPER.RPGLE");
        Files.writeString(path,"**free\ncall 'CHANGED';\nreturn;");
        var task=new RpglemaAnalysisTaskDO();task.setId(41L);task.setProjectId(9L);
        var context=new RpglemaCopyContext(List.of(file),ignored->null,new RpglemaLightSourceParser(),100,10000);
        Object result=ReflectionTestUtils.invokeMethod(runner,"parseFile",task,file,context);
        assertEquals("FAILED",result.toString());
        verify(parseResultMapper).insert(argThat((RpglemaSourceParseResultDO row)->"FAILED".equals(row.getParseStatus()) && row.getResultJson()==null));
        verifyNoInteractions(semanticSnapshotService);
    }
}
