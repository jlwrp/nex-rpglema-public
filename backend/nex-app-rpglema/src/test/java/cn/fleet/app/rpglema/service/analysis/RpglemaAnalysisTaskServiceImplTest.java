package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.controller.admin.analysis.vo.RpglemaAnalysisTaskCreateReqVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaUploadBatchDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskLogMapper;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaUploadBatchMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceFileMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.exception.ServiceException;
import cn.fleet.framework.tenant.core.context.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaAnalysisTaskServiceImplTest {

    @Mock private RpglemaAnalysisTaskMapper taskMapper;
    @Mock private RpglemaAnalysisTaskLogMapper logMapper;
    @Mock private RpglemaProjectMapper projectMapper;
    @Mock private RpglemaUploadBatchMapper uploadBatchMapper;
    @Mock private RpglemaSourceFileMapper sourceFileMapper;
    @Mock private RpglemaProjectService projectService;
    @Mock private ApplicationEventPublisher eventPublisher;
    private RpglemaAnalysisTaskServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RpglemaAnalysisTaskServiceImpl();
        ReflectionTestUtils.setField(service, "taskMapper", taskMapper);
        ReflectionTestUtils.setField(service, "logMapper", logMapper);
        ReflectionTestUtils.setField(service, "projectMapper", projectMapper);
        ReflectionTestUtils.setField(service, "uploadBatchMapper", uploadBatchMapper);
        ReflectionTestUtils.setField(service, "sourceFileMapper", sourceFileMapper);
        ReflectionTestUtils.setField(service, "projectService", projectService);
        ReflectionTestUtils.setField(service, "eventPublisher", eventPublisher);
        TenantContextHolder.setTenantId(7L);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void ownerCreatesPendingTaskAndPublishesTenantEvent() {
        stubManageableProject();
        when(taskMapper.selectActiveCount(eq(9L), any())).thenReturn(0L);
        doAnswer(invocation -> {
            ((RpglemaAnalysisTaskDO) invocation.getArgument(0)).setId(41L);
            return 1;
        }).when(taskMapper).insert(any(RpglemaAnalysisTaskDO.class));
        RpglemaAnalysisTaskCreateReqVO request = new RpglemaAnalysisTaskCreateReqVO();
        request.setTaskName("基线分析");

        assertEquals(41L, service.createTask(9L, request, 20L));

        ArgumentCaptor<RpglemaAnalysisTaskCreatedEvent> event =
                ArgumentCaptor.forClass(RpglemaAnalysisTaskCreatedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals(41L, event.getValue().taskId());
        assertEquals(7L, event.getValue().tenantId());
    }

    @Test
    void rerunCreatesTaskInsideDeclaredTransactionAndPublishesTenantEvent() throws Exception {
        stubManageableProject();
        RpglemaAnalysisTaskDO source = new RpglemaAnalysisTaskDO();
        source.setId(40L);
        source.setProjectId(9L);
        source.setTaskName("基线分析");
        source.setUploadBatchId(30L);
        when(taskMapper.selectById(40L)).thenReturn(source);
        when(projectService.hasProjectAccess(9L, 20L)).thenReturn(true);
        when(taskMapper.selectActiveCount(eq(9L), any())).thenReturn(0L);
        RpglemaUploadBatchDO batch = new RpglemaUploadBatchDO();
        batch.setId(30L);
        batch.setProjectId(9L);
        batch.setUploadStatus("SUCCESS"); batch.setFileCount(1);
        when(uploadBatchMapper.selectById(30L)).thenReturn(batch);
        when(sourceFileMapper.selectCountByProjectIdAndUploadBatchId(9L,30L)).thenReturn(1L);
        doAnswer(invocation -> {
            ((RpglemaAnalysisTaskDO) invocation.getArgument(0)).setId(42L);
            return 1;
        }).when(taskMapper).insert(any(RpglemaAnalysisTaskDO.class));

        assertEquals(42L, service.rerunTask(9L, 40L, 20L));

        ArgumentCaptor<RpglemaAnalysisTaskDO> task = ArgumentCaptor.forClass(RpglemaAnalysisTaskDO.class);
        verify(taskMapper).insert(task.capture());
        assertEquals("基线分析（重新执行）", task.getValue().getTaskName());
        assertEquals(30L, task.getValue().getUploadBatchId());
        ArgumentCaptor<RpglemaAnalysisTaskCreatedEvent> event =
                ArgumentCaptor.forClass(RpglemaAnalysisTaskCreatedEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals(42L, event.getValue().taskId());
        assertEquals(7L, event.getValue().tenantId());

        Method rerunMethod = RpglemaAnalysisTaskServiceImpl.class.getMethod(
                "rerunTask", Long.class, Long.class, Long.class);
        Transactional transaction = rerunMethod.getAnnotation(Transactional.class);
        assertNotNull(transaction, "rerun must open a transaction for the AFTER_COMMIT listener");
        assertArrayEquals(new Class<?>[] {Exception.class}, transaction.rollbackFor());
    }

    @Test
    void viewerCannotRunAndOnlyOneTaskMayBeActive() {
        RpglemaProjectDO project = project(9L);
        when(projectMapper.selectById(9L)).thenReturn(project);
        when(projectService.isProjectOwnerOrAdmin(9L, 30L)).thenReturn(false);
        assertServiceError(() -> service.createTask(9L, new RpglemaAnalysisTaskCreateReqVO(), 30L),
                PROJECT_ACCESS_DENIED.getCode());

        reset(projectMapper, projectService);
        stubManageableProject();
        when(taskMapper.selectActiveCount(eq(9L), any())).thenReturn(1L);
        assertServiceError(() -> service.createTask(9L, new RpglemaAnalysisTaskCreateReqVO(), 20L),
                ANALYSIS_TASK_RUNNING.getCode());
    }

    @Test
    void rejectsUploadBatchOwnedByAnotherProject() {
        stubManageableProject();
        when(taskMapper.selectActiveCount(eq(9L), any())).thenReturn(0L);
        RpglemaUploadBatchDO batch = new RpglemaUploadBatchDO();
        batch.setId(31L);
        batch.setProjectId(10L);
        when(uploadBatchMapper.selectById(31L)).thenReturn(batch);
        RpglemaAnalysisTaskCreateReqVO request = new RpglemaAnalysisTaskCreateReqVO();
        request.setUploadBatchId(31L);

        assertServiceError(() -> service.createTask(9L, request, 20L), ANALYSIS_BATCH_NOT_EXISTS.getCode());
    }

    @Test
    void replacedOrPartiallyReplacedBatchIsRejectedBeforeTaskAndEventCreation() {
        stubManageableProject();
        var batch = new RpglemaUploadBatchDO(); batch.setId(30L); batch.setProjectId(9L);
        batch.setUploadStatus("SUCCESS"); batch.setFileCount(2);
        when(uploadBatchMapper.selectById(30L)).thenReturn(batch);
        var request = new RpglemaAnalysisTaskCreateReqVO(); request.setUploadBatchId(30L);
        for (long remaining : new long[]{0,1}) {
            when(sourceFileMapper.selectCountByProjectIdAndUploadBatchId(9L,30L)).thenReturn(remaining);
            assertServiceError(() -> service.createTask(9L,request,20L),ANALYSIS_BATCH_SOURCE_UNAVAILABLE.getCode());
        }
        verify(taskMapper,never()).insert(any(RpglemaAnalysisTaskDO.class));
        verify(eventPublisher,never()).publishEvent(any());
    }

    @Test
    void emptyProjectCannotCreateUnboundAnalysis() {
        stubManageableProject();
        when(sourceFileMapper.selectCountByProjectIdAndUploadBatchId(9L,null)).thenReturn(0L);
        assertServiceError(() -> service.createTask(9L,new RpglemaAnalysisTaskCreateReqVO(),20L),ANALYSIS_SOURCE_EMPTY.getCode());
        verify(taskMapper,never()).insert(any(RpglemaAnalysisTaskDO.class));
    }

    private void stubManageableProject() {
        RpglemaProjectDO project = project(9L);
        when(projectMapper.selectById(9L)).thenReturn(project);
        when(projectService.isProjectOwnerOrAdmin(9L, 20L)).thenReturn(true);
        when(projectMapper.selectByIdForUpdate(9L)).thenReturn(project);
        lenient().when(sourceFileMapper.selectCountByProjectIdAndUploadBatchId(9L,null)).thenReturn(1L);
    }

    private RpglemaProjectDO project(Long id) {
        RpglemaProjectDO project = new RpglemaProjectDO();
        project.setId(id);
        return project;
    }

    private void assertServiceError(Runnable action, int expectedCode) {
        ServiceException error = assertThrows(ServiceException.class, action::run);
        assertEquals(expectedCode, error.getCode());
    }
}
