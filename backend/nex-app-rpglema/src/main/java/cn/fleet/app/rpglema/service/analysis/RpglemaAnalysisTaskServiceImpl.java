package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.controller.admin.analysis.vo.RpglemaAnalysisTaskCreateReqVO;
import cn.fleet.app.rpglema.controller.admin.analysis.vo.RpglemaAnalysisTaskLogPageReqVO;
import cn.fleet.app.rpglema.controller.admin.analysis.vo.RpglemaAnalysisTaskPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskLogDO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaUploadBatchDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskLogMapper;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaUploadBatchMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceFileMapper;
import cn.fleet.app.rpglema.enums.analysis.RpglemaAnalysisTaskStatus;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.tenant.core.context.TenantContextHolder;
import jakarta.annotation.Resource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
public class RpglemaAnalysisTaskServiceImpl implements RpglemaAnalysisTaskService {
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaAnalysisTaskLogMapper logMapper;
    @Resource private RpglemaProjectMapper projectMapper;
    @Resource private RpglemaUploadBatchMapper uploadBatchMapper;
    @Resource private RpglemaSourceFileMapper sourceFileMapper;
    @Resource private RpglemaProjectService projectService;
    @Resource private ApplicationEventPublisher eventPublisher;
    @Resource private cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceVersionMapper sourceVersions;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createTask(Long projectId, RpglemaAnalysisTaskCreateReqVO request, Long loginUserId) {
        validateProjectManage(projectId, loginUserId);
        RpglemaProjectDO project = projectMapper.selectByIdForUpdate(projectId);
        if (project == null) throw exception(PROJECT_NOT_EXISTS);
        if (taskMapper.selectActiveCount(projectId, RpglemaAnalysisTaskStatus.ACTIVE) > 0) {
            throw exception(ANALYSIS_TASK_RUNNING);
        }
        long sourceCount = validateBatch(projectId, request.getUploadBatchId());
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null || tenantId <= 0) throw exception(ANALYSIS_TENANT_REQUIRED);

        RpglemaAnalysisTaskDO task = new RpglemaAnalysisTaskDO();
        task.setProjectId(projectId);
        task.setTaskNo("RPA-" + UUID.randomUUID().toString().replace("-", ""));
        task.setTaskName(defaultTaskName(request.getTaskName()));
        task.setTaskStatus(RpglemaAnalysisTaskStatus.PENDING);
        task.setProgress(0);
        task.setCurrentStage("等待执行");
        task.setUploadBatchId(request.getUploadBatchId());
        task.setTotalFileCount(Math.toIntExact(sourceCount));
        taskMapper.insert(task);
        addLog(task, "INFO", "QUEUED", "分析任务已进入执行队列");
        eventPublisher.publishEvent(new RpglemaAnalysisTaskCreatedEvent(task.getId(), tenantId));
        return task.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long rerunTask(Long projectId, Long taskId, Long loginUserId) {
        RpglemaAnalysisTaskDO source = getTask(projectId, taskId, loginUserId);
        RpglemaAnalysisTaskCreateReqVO request = new RpglemaAnalysisTaskCreateReqVO();
        request.setTaskName(truncate(source.getTaskName() + "（重新执行）", 128));
        request.setUploadBatchId(source.getUploadBatchId());
        return createTask(projectId, request, loginUserId);
    }

    @Override
    public PageResult<RpglemaAnalysisTaskDO> getTaskPage(RpglemaAnalysisTaskPageReqVO request, Long loginUserId) {
        validateProjectAccess(request.getProjectId(), loginUserId);
        return taskMapper.selectTaskPage(request);
    }

    @Override
    public RpglemaAnalysisTaskDO getTask(Long projectId, Long taskId, Long loginUserId) {
        validateProjectAccess(projectId, loginUserId);
        RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        if (task == null || !projectId.equals(task.getProjectId())) throw exception(ANALYSIS_TASK_NOT_EXISTS);
        return task;
    }

    @Override
    public PageResult<RpglemaAnalysisTaskLogDO> getTaskLogPage(Long projectId,
            RpglemaAnalysisTaskLogPageReqVO request, Long loginUserId) {
        getTask(projectId, request.getTaskId(), loginUserId);
        return logMapper.selectLogPage(request);
    }

    private long validateBatch(Long projectId, Long uploadBatchId) {
        if (uploadBatchId == null) {
            Long scope = sourceFileMapper.currentScope(projectId);
            if (scope != null && scope != 0L) throw exception(ANALYSIS_BATCH_SOURCE_UNAVAILABLE);
            long count = sourceFileMapper.selectCountByProjectIdAndUploadBatchId(projectId, null);
            if (count == 0) throw exception(ANALYSIS_SOURCE_EMPTY);
            return count;
        }
        RpglemaUploadBatchDO batch = uploadBatchMapper.selectById(uploadBatchId);
        if (batch == null || !projectId.equals(batch.getProjectId())) throw exception(ANALYSIS_BATCH_NOT_EXISTS);
        long count = sourceFileMapper.selectCountByProjectIdAndUploadBatchId(projectId, uploadBatchId);
        if (!"SUCCESS".equals(batch.getUploadStatus()) || batch.getFileCount() == null
                || count == 0 || count != batch.getFileCount()) throw exception(ANALYSIS_BATCH_SOURCE_UNAVAILABLE);
        var sourceRows = sourceFileMapper.selectListByProjectIdAndUploadBatchId(projectId, uploadBatchId);
        if (sourceRows != null && sourceRows.stream().anyMatch(f -> f.getSourceVersionId()!=null && f.getSourceVersionId()!=0L)
                && sourceVersions.selectByProject(projectId).stream().noneMatch(v -> "PUBLISHED".equals(v.getVersionStatus()) && uploadBatchId.equals(v.getAnalysisBatchId())))
            throw exception(ANALYSIS_BATCH_SOURCE_UNAVAILABLE);
        return count;
    }

    private void validateProjectAccess(Long projectId, Long userId) {
        if (projectMapper.selectById(projectId) == null) throw exception(PROJECT_NOT_EXISTS);
        if (!projectService.hasProjectAccess(projectId, userId)) throw exception(PROJECT_ACCESS_DENIED);
    }

    private void validateProjectManage(Long projectId, Long userId) {
        if (projectMapper.selectById(projectId) == null) throw exception(PROJECT_NOT_EXISTS);
        if (!projectService.isProjectOwnerOrAdmin(projectId, userId)) throw exception(PROJECT_ACCESS_DENIED);
    }

    private void addLog(RpglemaAnalysisTaskDO task, String level, String stage, String message) {
        RpglemaAnalysisTaskLogDO log = new RpglemaAnalysisTaskLogDO();
        log.setProjectId(task.getProjectId());
        log.setTaskId(task.getId());
        log.setLogLevel(level);
        log.setStage(stage);
        log.setMessage(message);
        logMapper.insert(log);
    }

    private String defaultTaskName(String value) {
        return value == null || value.isBlank() ? "源码轻量分析" : value.trim();
    }

    private String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
