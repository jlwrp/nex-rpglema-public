package cn.fleet.app.rpglema.service.lineage;
import cn.fleet.app.rpglema.controller.admin.lineage.RpglemaLineageController;
import cn.fleet.app.rpglema.controller.admin.lineage.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.lineage.*;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.util.ReflectionTestUtils;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class RpglemaLineageQueryServiceTest {
    @Mock RpglemaProjectService projectService;
    @Mock RpglemaAnalysisTaskMapper taskMapper;
    @Mock RpglemaLineageProjectionManifestMapper manifestMapper;
    @Mock RpglemaLineageEvidenceMapper evidenceMapper;
    @Mock RpglemaProgramModelMapper programMapper;
    @Mock RpglemaDbFileModelMapper dbFileMapper;
    @Mock RpglemaDbFieldModelMapper dbFieldMapper;
    @Mock RpglemaLineageExplanationService explanationService;
    RpglemaLineageQueryService service;
    @BeforeEach void setup() {
        service = new RpglemaLineageQueryService();
        ReflectionTestUtils.setField(service, "projectService", projectService);
        ReflectionTestUtils.setField(service, "taskMapper", taskMapper);
        ReflectionTestUtils.setField(service, "manifestMapper", manifestMapper);
        ReflectionTestUtils.setField(service, "evidenceMapper", evidenceMapper);
        ReflectionTestUtils.setField(service, "programMapper", programMapper);
        ReflectionTestUtils.setField(service, "dbFileMapper", dbFileMapper);
        ReflectionTestUtils.setField(service, "dbFieldMapper", dbFieldMapper);
        ReflectionTestUtils.setField(service, "explanationService", explanationService);
    }
    void published() {
        task("PARTIAL", 9L);
        RpglemaLineageProjectionManifestDO row = new RpglemaLineageProjectionManifestDO();
        row.setTaskId(41L); row.setProjectId(9L); row.setProjectionVersion("LINEAGE-1");
        row.setProjectionStatus("COMPLETED"); row.setTotalEvidenceCount(0);
        when(manifestMapper.selectByTaskId(41L)).thenReturn(row);
    }
    void task(String status, Long project) {
        RpglemaAnalysisTaskDO task = new RpglemaAnalysisTaskDO();
        task.setId(41L); task.setProjectId(project); task.setTaskStatus(status);
        when(taskMapper.selectById(41L)).thenReturn(task);
    }
    @Test void publishedZeroIsNotMissingAndKeepsPartialStatus() {
        published(); var result = service.summary(9L, 41L, 1L);
        assertEquals("AVAILABLE", result.getState()); assertEquals("PARTIAL", result.getTaskStatus());
        assertEquals(0, result.getTotalEvidenceCount()); verifyNoInteractions(evidenceMapper);
    }
    @Test void oldUsableTaskWithoutManifestIsNotPublished() {
        task("SUCCESS", 9L);
        assertEquals("NOT_PUBLISHED", service.summary(9L, 41L, 1L).getState());
        verifyNoInteractions(evidenceMapper);
    }
    @Test void newAndHistoricalLineageVersionsRemainReadable() {
        task("SUCCESS",9L);
        for(String version:List.of("LINEAGE-1","LINEAGE-2")) {
            var manifest=new RpglemaLineageProjectionManifestDO();manifest.setTaskId(41L);manifest.setProjectId(9L);
            manifest.setProjectionVersion(version);manifest.setProjectionStatus("COMPLETED");
            when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest);
            assertEquals("AVAILABLE",service.summary(9L,41L,1L).getState());
        }
    }
    @Test void runningTaskDoesNotReadManifestOrResidualEvidence() {
        task("RUNNING", 9L);
        assertEquals("TASK_NOT_USABLE", service.summary(9L, 41L, 1L).getState());
        verifyNoInteractions(manifestMapper, evidenceMapper);
    }
    @Test void unsupportedVersionCannotReturnOrQueryEvidence() {
        task("SUCCESS", 9L);
        var manifest = new RpglemaLineageProjectionManifestDO(); manifest.setTaskId(41L);
        manifest.setProjectId(9L); manifest.setProjectionVersion("LINEAGE-999"); manifest.setProjectionStatus("COMPLETED");
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest);
        assertEquals("UNSUPPORTED_VERSION", service.summary(9L, 41L, 1L).getState());
        var request = new RpglemaLineagePageReqVO(); request.setTaskId(41L);
        assertThrows(RuntimeException.class, () -> service.page(9L, request, 1L));
        verifyNoInteractions(evidenceMapper);
    }
    @Test void foreignProjectTaskIsRejectedBeforeManifest() {
        task("SUCCESS", 10L);
        assertThrows(RuntimeException.class, () -> service.summary(9L, 41L, 1L));
        verifyNoInteractions(manifestMapper, evidenceMapper);
    }
    @Test void missingTaskIdAndUnlimitedPageAreRejectedWithoutFallback() {
        assertThrows(RuntimeException.class, () -> service.summary(9L, null, 1L));
        var request = new RpglemaLineagePageReqVO(); request.setTaskId(41L); request.setPageSize(-1);
        assertThrows(RuntimeException.class, () -> service.page(9L, request, 1L));
        request.setPageSize(101);
        assertThrows(RuntimeException.class, () -> service.page(9L, request, 1L));
        request.setPageSize(20); request.setRelationType("GUESS");
        assertThrows(RuntimeException.class, () -> service.page(9L, request, 1L));
        verifyNoInteractions(projectService, taskMapper, evidenceMapper);
    }
    @Test void pageUsesBoundedQueryAndNeverSerializesSourceContent() {
        published(); var row = evidence(); row.setStatementText("secret statement"); row.setExpressionText("secret expression");
        var request = new RpglemaLineagePageReqVO(); request.setTaskId(41L);
        when(evidenceMapper.selectEvidencePage(9L, request)).thenReturn(new PageResult<>(List.of(row), 1L));
        var result = service.page(9L, request, 1L);
        String json = JsonUtils.toJsonString(result);
        assertFalse(json.contains("secret")); assertFalse(json.contains("statementText"));
        assertEquals(1, result.getTotal()); verify(evidenceMapper, never()).selectListByTaskId(anyLong());
    }
    @Test void detailReplaysStoredTextAndTruncatesAtUtf8Boundary() {
        published(); var row = evidence(); row.setStatementText("中😀".repeat(15000)); row.setExpressionText("<script>alert(1)</script>");
        when(evidenceMapper.selectEvidence(9L, 41L, 7L)).thenReturn(row);
        var result = service.detail(9L, 41L, 7L, 1L);
        assertTrue(result.isStatementTruncated()); assertEquals(105000, result.getStatementOriginalBytes());
        assertTrue(result.getStatementText().getBytes(StandardCharsets.UTF_8).length <= 65536);
        assertFalse(Character.isHighSurrogate(result.getStatementText().charAt(result.getStatementText().length() - 1)));
        assertEquals("<script>alert(1)</script>", result.getExpressionText());
    }
    @Test void foreignDetailCannotPassEvenIfMapperReturnsIt() {
        published(); var row = evidence(); row.setTaskId(42L);
        when(evidenceMapper.selectEvidence(9L, 41L, 7L)).thenReturn(row);
        assertThrows(RuntimeException.class, () -> service.detail(9L, 41L, 7L, 1L));
    }
    @Test void detailRequiresSourcePermissionInAdditionToTaskAndRelationPermissions() throws Exception {
        String policy = RpglemaLineageController.class.getMethod("detail", Long.class, Long.class, Long.class)
                .getAnnotation(PreAuthorize.class).value();
        assertTrue(policy.contains("rpglema:source:query")); assertTrue(policy.contains("rpglema:analysis:query"));
        assertTrue(policy.contains("rpglema:relation:query"));
    }
    RpglemaLineageEvidenceDO evidence() {
        var row = new RpglemaLineageEvidenceDO(); row.setId(7L); row.setProjectId(9L); row.setTaskId(41L); return row;
    }
}
