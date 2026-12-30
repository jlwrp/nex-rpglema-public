package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.RpglemaProgramModelPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProgramModelDO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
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

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.MODEL_RESULT_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaModelQueryServiceImplTest {
    @Mock private RpglemaProjectService projectService;
    @Mock private RpglemaAnalysisTaskMapper taskMapper;
    @Mock private RpglemaProgramModelMapper programMapper;
    @Mock private RpglemaProcedureModelMapper procedureMapper;
    @Mock private RpglemaDbFileModelMapper dbFileMapper;
    @Mock private RpglemaDbFieldModelMapper dbFieldMapper;
    private RpglemaModelQueryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RpglemaModelQueryServiceImpl();
        ReflectionTestUtils.setField(service, "projectService", projectService);
        ReflectionTestUtils.setField(service, "taskMapper", taskMapper);
        ReflectionTestUtils.setField(service, "programMapper", programMapper);
        ReflectionTestUtils.setField(service, "procedureMapper", procedureMapper);
        ReflectionTestUtils.setField(service, "dbFileMapper", dbFileMapper);
        ReflectionTestUtils.setField(service, "dbFieldMapper", dbFieldMapper);
    }

    @Test
    void omittedTaskUsesLatestUsableTaskAfterProjectAccessCheck() {
        RpglemaProjectDO project = new RpglemaProjectDO();
        project.setId(9L);
        project.setLatestTaskId(41L);
        when(projectService.getProject(9L, 20L)).thenReturn(project);
        when(taskMapper.selectById(41L)).thenReturn(task(41L, 9L, RpglemaAnalysisTaskStatus.PARTIAL));
        when(programMapper.selectPageByTask(any())).thenReturn(new PageResult<>(List.of(), 0L));
        RpglemaProgramModelPageReqVO request = new RpglemaProgramModelPageReqVO();

        service.getProgramPage(9L, request, 20L);

        assertEquals(41L, request.getTaskId());
        verify(projectService).getProject(9L, 20L);
    }

    @Test
    void foreignOrActiveTaskCannotBeUsedForModelQuery() {
        RpglemaProjectDO project = new RpglemaProjectDO();
        project.setId(9L);
        when(projectService.getProject(9L, 20L)).thenReturn(project);
        when(taskMapper.selectById(42L)).thenReturn(task(42L, 10L, RpglemaAnalysisTaskStatus.SUCCESS));

        ServiceException foreign = assertThrows(ServiceException.class,
                () -> service.getProgram(9L, 1L, 42L, 20L));
        assertEquals(MODEL_RESULT_NOT_EXISTS.getCode(), foreign.getCode());

        when(taskMapper.selectById(43L)).thenReturn(task(43L, 9L, RpglemaAnalysisTaskStatus.RUNNING));
        ServiceException active = assertThrows(ServiceException.class,
                () -> service.getProgram(9L, 1L, 43L, 20L));
        assertEquals(MODEL_RESULT_NOT_EXISTS.getCode(), active.getCode());
        verify(programMapper, never()).selectById(anyLong());
    }

    private RpglemaAnalysisTaskDO task(Long id, Long projectId, String status) {
        RpglemaAnalysisTaskDO task = new RpglemaAnalysisTaskDO();
        task.setId(id);
        task.setProjectId(projectId);
        task.setTaskStatus(status);
        return task;
    }
}
