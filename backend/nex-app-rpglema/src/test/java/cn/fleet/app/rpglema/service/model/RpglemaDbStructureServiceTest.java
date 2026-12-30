package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.app.rpglema.dal.dataobject.relation.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.exception.ServiceException;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.tenant.core.context.TenantContextHolder;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaDbStructureServiceTest {
    @Mock private RpglemaProjectService projectService;
    @Mock private RpglemaAnalysisTaskMapper taskMapper;
    @Mock private RpglemaDbFileModelMapper modelMapper;
    @Mock private RpglemaDbFieldModelMapper fieldMapper;
    @Mock private RpglemaDbFileRelationMapper relationMapper;
    @Mock private RpglemaRelationProjectionManifestMapper manifestMapper;
    @Mock private RpglemaModelQueryService modelService;
    @InjectMocks private RpglemaDbStructureService service;
    @BeforeEach void tenant() { TenantContextHolder.setTenantId(1L); }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void lfKeepsEveryBaseIncludingAmbiguousAndDoesNotInheritPfFields() {
        available(); var request = request("LF");
        when(modelMapper.selectPage(eq(request), any(QueryWrapper.class))).thenReturn(new PageResult<>(List.of(model(10L, "DDS_LF")), 31L));
        when(relationMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of(
                relation(1L, 10L, 20L, "RESOLVED"), relation(2L, 10L, 21L, "RESOLVED"), relation(3L, 10L, null, "AMBIGUOUS")));
        when(modelMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of(model(20L, "DDS_PF"), model(21L, "DDS_PF")));
        var key = new RpglemaDbFieldModelDO(); key.setId(50L); key.setDbFileId(10L); key.setProjectId(7L); key.setTaskId(5L);
        key.setFieldName("ACCESS_KEY"); key.setKeyDirection("DESC");
        when(fieldMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of(key));
        var page = service.page(7L, request, 3L); var row = page.getList().getFirst();
        assertEquals(31L, page.getTotal()); assertEquals(2, row.getResolvedBaseCount());
        assertTrue(row.isNeedsReview()); assertEquals(3, row.getBaseRelations().size());
        assertEquals("AMBIGUOUS", row.getBaseRelations().getLast().getResolutionStatus());
        assertEquals("ACCESS_KEY", row.getAccessKeys().getFirst().getFieldName());
        assertEquals("DESC", row.getAccessKeys().getFirst().getKeyDirection());
    }

    @Test void pfCountsDistinctExistingLfModelsRatherThanRelationRows() {
        available(); var request = request("PF");
        when(modelMapper.selectPage(eq(request), any(QueryWrapper.class))).thenReturn(new PageResult<>(List.of(model(20L, "DDS_PF")), 1L));
        when(relationMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of(
                relation(1L, 10L, 20L, "RESOLVED"), relation(2L, 10L, 20L, "RESOLVED"), relation(3L, 99L, 20L, "RESOLVED")));
        when(modelMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of(model(10L, "DDS_LF")));
        assertEquals(1L, service.page(7L, request, 3L).getList().getFirst().getAssociatedLfCount());
        verifyNoInteractions(fieldMapper);
    }

    @Test void lfWithoutRelationsRemainsVisibleForReview() {
        available(); var request = request("ATTENTION");
        when(modelMapper.selectPage(eq(request), any(QueryWrapper.class))).thenReturn(new PageResult<>(List.of(model(10L, "DDS_LF")), 1L));
        var row = service.page(7L, request, 3L).getList().getFirst();
        assertTrue(row.isNeedsReview()); assertEquals(0, row.getResolvedBaseCount()); assertTrue(row.getBaseRelations().isEmpty());
    }

    @Test void unpublishedRelationsAreUnknownInsteadOfClaimingNoLinkedLf() {
        task(); var request = request("PF");
        when(modelMapper.selectPage(eq(request), any(QueryWrapper.class))).thenReturn(new PageResult<>(List.of(model(20L, "DDS_PF")), 1L));
        var page = service.page(7L, request, 3L);
        assertFalse(page.isRelationsAvailable()); assertNull(page.getList().getFirst().getAssociatedLfCount());
        verifyNoInteractions(relationMapper, fieldMapper);
    }

    @Test void foreignAndRunningTasksCannotReadModels() {
        var foreign = new RpglemaAnalysisTaskDO(); foreign.setProjectId(8L); foreign.setTaskStatus("SUCCESS");
        when(taskMapper.selectById(5L)).thenReturn(foreign);
        assertThrows(ServiceException.class, () -> service.page(7L, request("PF"), 3L));
        foreign.setProjectId(7L); foreign.setTaskStatus("RUNNING");
        assertThrows(ServiceException.class, () -> service.page(7L, request("PF"), 3L));
        verify(projectService, times(2)).getProject(7L, 3L); verifyNoInteractions(modelMapper, relationMapper);
    }

    @Test void parentMustBeAnAuthorizedPhysicalFileInTheSelectedTask() {
        available(); var request = request("LF"); request.setParentPfId(10L);
        when(modelService.getDbFile(7L, 10L, 5L, 3L)).thenReturn(model(10L, "DDS_LF"));
        assertThrows(ServiceException.class, () -> service.page(7L, request, 3L));
        verifyNoInteractions(modelMapper, relationMapper);
    }

    @Test void attentionQueryRetainsAllScopeBoundariesAndBindsLiteralSearch() {
        var query = RpglemaDbStructureQueries.models(7L, 5L, 1L, "ATTENTION", null, "LF_%'", true);
        String sql = query.getSqlSegment();
        assertTrue(sql.contains("NOT EXISTS")); assertTrue(sql.contains("r.tenant_id=")); assertTrue(sql.contains("r.task_id="));
        assertTrue(sql.contains("r.project_id=")); assertTrue(sql.contains("p.tenant_id=r.tenant_id"));
        assertTrue(sql.contains("p.object_type='DDS_PF'")); assertFalse(sql.contains("LF_%'"));
        assertTrue(query.getParamNameValuePairs().values().contains("%LF\\_\\%'%"));
    }

    @Test void childQueryRequiresResolvedRelationshipAndValidPfTarget() {
        String sql = RpglemaDbStructureQueries.models(7L, 5L, 1L, "LF", 20L, null, true).getSqlSegment();
        assertTrue(sql.contains("r.resolution_status='RESOLVED'")); assertTrue(sql.contains("p.deleted=0"));
        assertTrue(sql.contains("r.target_db_file_id="));
        assertThrows(IllegalStateException.class, () -> RpglemaDbStructureQueries.models(7L, 5L, null, "PF", null, null, true));
    }

    private void task() {
        var task = new RpglemaAnalysisTaskDO(); task.setId(5L); task.setProjectId(7L); task.setTaskStatus("PARTIAL");
        when(taskMapper.selectById(5L)).thenReturn(task);
    }
    private void available() {
        task(); var manifest = new RpglemaRelationProjectionManifestDO(); manifest.setTaskId(5L); manifest.setProjectId(7L); manifest.setProjectionStatus("COMPLETED");
        when(manifestMapper.selectByTaskId(5L)).thenReturn(manifest);
    }
    private RpglemaDbStructurePageReqVO request(String view) {
        var req = new RpglemaDbStructurePageReqVO(); req.setTaskId(5L); req.setView(view); req.setPageNo(2); req.setPageSize(20); return req;
    }
    private RpglemaDbFileModelDO model(Long id, String type) {
        var model = new RpglemaDbFileModelDO(); model.setId(id); model.setProjectId(7L); model.setTaskId(5L); model.setObjectType(type); model.setObjectName("FILE" + id); return model;
    }
    private RpglemaDbFileRelationDO relation(Long id, Long lfId, Long pfId, String status) {
        var row = new RpglemaDbFileRelationDO(); row.setId(id); row.setSourceDbFileId(lfId); row.setTargetDbFileId(pfId);
        row.setProjectId(7L); row.setTaskId(5L); row.setResolutionStatus(status); return row;
    }
}
