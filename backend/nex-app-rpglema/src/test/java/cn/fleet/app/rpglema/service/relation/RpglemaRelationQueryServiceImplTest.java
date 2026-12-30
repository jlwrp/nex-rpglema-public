package cn.fleet.app.rpglema.service.relation;

import cn.fleet.app.rpglema.controller.admin.relation.vo.RpglemaRelationPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaRelationProjectionManifestDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.enums.analysis.RpglemaAnalysisTaskStatus;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.exception.ServiceException;
import cn.fleet.framework.common.pojo.PageResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.RELATION_RESULT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaRelationQueryServiceImplTest {
    @Mock private RpglemaProjectService projectService;
    @Mock private RpglemaAnalysisTaskMapper taskMapper;
    @Mock private RpglemaRelationProjectionManifestMapper manifestMapper;
    @Mock private RpglemaCopyRelationMapper copyMapper;
    @Mock private RpglemaCallRelationMapper callMapper;
    @Mock private RpglemaFileAccessRelationMapper fileAccessMapper;
    @Mock private RpglemaDbFileRelationMapper dbFileRelationMapper;
    private RpglemaRelationQueryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RpglemaRelationQueryServiceImpl();
        ReflectionTestUtils.setField(service, "projectService", projectService);
        ReflectionTestUtils.setField(service, "taskMapper", taskMapper);
        ReflectionTestUtils.setField(service, "manifestMapper", manifestMapper);
        ReflectionTestUtils.setField(service, "copyMapper", copyMapper);
        ReflectionTestUtils.setField(service, "callMapper", callMapper);
        ReflectionTestUtils.setField(service, "fileAccessMapper", fileAccessMapper);
        ReflectionTestUtils.setField(service, "dbFileRelationMapper", dbFileRelationMapper);
    }

    @Test
    void omittedTaskSelectsLatestTerminalManifestAfterProjectAccessCheck() {
        when(manifestMapper.selectListByProjectId(9L)).thenReturn(List.of(manifest(42L), manifest(41L)));
        when(taskMapper.selectById(42L)).thenReturn(task(42L, RpglemaAnalysisTaskStatus.RUNNING));
        when(taskMapper.selectById(41L)).thenReturn(task(41L, RpglemaAnalysisTaskStatus.PARTIAL));
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest(41L));
        when(copyMapper.selectPageByTask(any())).thenReturn(new PageResult<>(List.of(), 0L));
        RpglemaRelationPageReqVO request = new RpglemaRelationPageReqVO();

        service.getCopyPage(9L, request, 20L);

        assertEquals(41L, request.getTaskId());
        verify(projectService).getProject(9L, 20L);
    }

    @Test
    void explicitOldModelOnlyTaskIsRejected() {
        when(taskMapper.selectById(40L)).thenReturn(task(40L, RpglemaAnalysisTaskStatus.SUCCESS));
        when(manifestMapper.selectByTaskId(40L)).thenReturn(null);
        RpglemaRelationPageReqVO request = new RpglemaRelationPageReqVO(); request.setTaskId(40L);

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.getCallPage(9L, request, 20L));

        assertEquals(RELATION_RESULT_NOT_EXISTS.getCode(), error.getCode());
        verify(projectService).getProject(9L, 20L);
        verify(callMapper, never()).selectPageByTask(any());
    }

    @Test
    void restoresEscapedClIdentifierForBoundSearchAfterPermissionCheck() {
        when(taskMapper.selectById(41L)).thenReturn(task(41L,RpglemaAnalysisTaskStatus.PARTIAL));
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest(41L));
        when(callMapper.selectPageByTask(any())).thenReturn(new PageResult<>(List.of(),0L));
        for (String name : List.of("&amp;PGM","&PGM","QCMDEXC","&amp;<script>")) {
            var request=new RpglemaRelationPageReqVO(); request.setTaskId(41L); request.setName(name);
            service.getCallPage(9L,request,20L);
            assertEquals(name.equals("&amp;PGM") ? "&PGM" : name,request.getName());
        }
        verify(projectService,times(4)).getProject(9L,20L);
    }

    private RpglemaRelationProjectionManifestDO manifest(Long taskId) {
        RpglemaRelationProjectionManifestDO row = new RpglemaRelationProjectionManifestDO();
        row.setProjectId(9L); row.setTaskId(taskId); row.setProjectionStatus("COMPLETED"); return row;
    }
    private RpglemaAnalysisTaskDO task(Long id, String status) {
        RpglemaAnalysisTaskDO row = new RpglemaAnalysisTaskDO(); row.setId(id); row.setProjectId(9L);
        row.setTaskStatus(status); return row;
    }
}
