package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.enums.analysis.RpglemaAnalysisTaskStatus;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.pojo.PageResult;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.MODEL_RESULT_NOT_EXISTS;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
public class RpglemaModelQueryServiceImpl implements RpglemaModelQueryService {
    private static final Set<String> USABLE_TASK_STATUSES = Set.of(RpglemaAnalysisTaskStatus.SUCCESS,
            RpglemaAnalysisTaskStatus.PARTIAL);

    @Resource private RpglemaProjectService projectService;
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaProcedureModelMapper procedureMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper;
    @Resource private RpglemaDbFieldModelMapper dbFieldMapper;

    @Override
    public PageResult<RpglemaProgramModelDO> getProgramPage(Long projectId,
            RpglemaProgramModelPageReqVO request, Long loginUserId) {
        Long taskId = resolveUsableTask(projectId, request.getTaskId(), loginUserId);
        request.setProjectId(projectId);
        request.setTaskId(taskId);
        return programMapper.selectPageByTask(request);
    }

    @Override
    public RpglemaProgramModelDO getProgram(Long projectId, Long programId, Long taskId, Long loginUserId) {
        Long resolvedTaskId = resolveUsableTask(projectId, taskId, loginUserId);
        RpglemaProgramModelDO program = programMapper.selectById(programId);
        if (program == null || !projectId.equals(program.getProjectId())
                || !resolvedTaskId.equals(program.getTaskId())) throw exception(MODEL_RESULT_NOT_EXISTS);
        return program;
    }

    @Override
    public List<RpglemaProcedureModelDO> getProcedures(Long projectId, Long programId, Long taskId,
                                                       Long loginUserId) {
        getProgram(projectId, programId, taskId, loginUserId);
        return procedureMapper.selectListByProgramId(programId);
    }

    @Override
    public PageResult<RpglemaDbFileModelDO> getDbFilePage(Long projectId,
            RpglemaDbFileModelPageReqVO request, Long loginUserId) {
        Long taskId = resolveUsableTask(projectId, request.getTaskId(), loginUserId);
        request.setProjectId(projectId);
        request.setTaskId(taskId);
        return dbFileMapper.selectPageByTask(request);
    }

    @Override
    public RpglemaDbFileModelDO getDbFile(Long projectId, Long dbFileId, Long taskId, Long loginUserId) {
        Long resolvedTaskId = resolveUsableTask(projectId, taskId, loginUserId);
        RpglemaDbFileModelDO dbFile = dbFileMapper.selectById(dbFileId);
        if (dbFile == null || !projectId.equals(dbFile.getProjectId())
                || !resolvedTaskId.equals(dbFile.getTaskId())) throw exception(MODEL_RESULT_NOT_EXISTS);
        return dbFile;
    }

    @Override
    public PageResult<RpglemaDbFieldModelDO> getDbFieldPage(Long projectId, Long dbFileId,
            RpglemaDbFieldModelPageReqVO request, Long loginUserId) {
        RpglemaDbFileModelDO dbFile = getDbFile(projectId, dbFileId, request.getTaskId(), loginUserId);
        request.setProjectId(projectId);
        request.setTaskId(dbFile.getTaskId());
        request.setDbFileId(dbFileId);
        return dbFieldMapper.selectPageByDbFile(request);
    }

    private Long resolveUsableTask(Long projectId, Long requestedTaskId, Long loginUserId) {
        RpglemaProjectDO project = projectService.getProject(projectId, loginUserId);
        Long taskId = requestedTaskId == null ? project.getLatestTaskId() : requestedTaskId;
        if (taskId == null) throw exception(MODEL_RESULT_NOT_EXISTS);
        RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        if (task == null || !projectId.equals(task.getProjectId())
                || !USABLE_TASK_STATUSES.contains(task.getTaskStatus())) throw exception(MODEL_RESULT_NOT_EXISTS);
        return taskId;
    }
}
