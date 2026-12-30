package cn.fleet.app.rpglema.service.relation;

import cn.fleet.app.rpglema.controller.admin.relation.vo.RpglemaRelationPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.enums.analysis.RpglemaAnalysisTaskStatus;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.pojo.PageResult;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.Set;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.RELATION_RESULT_NOT_EXISTS;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
public class RpglemaRelationQueryServiceImpl implements RpglemaRelationQueryService {
    private static final Set<String> USABLE = Set.of(RpglemaAnalysisTaskStatus.SUCCESS,
            RpglemaAnalysisTaskStatus.PARTIAL);
    @Resource private RpglemaProjectService projectService;
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaRelationProjectionManifestMapper manifestMapper;
    @Resource private RpglemaCopyRelationMapper copyMapper;
    @Resource private RpglemaCallRelationMapper callMapper;
    @Resource private RpglemaFileAccessRelationMapper fileAccessMapper;
    @Resource private RpglemaDbFileRelationMapper dbFileRelationMapper;

    @Override
    public PageResult<RpglemaCopyRelationDO> getCopyPage(Long projectId, RpglemaRelationPageReqVO request,
                                                         Long userId) {
        prepare(projectId, request, userId); return copyMapper.selectPageByTask(request);
    }
    @Override
    public PageResult<RpglemaCallRelationDO> getCallPage(Long projectId, RpglemaRelationPageReqVO request,
                                                         Long userId) {
        prepare(projectId, request, userId);
        // Platform XSS filtering HTML-escapes '&'. Restore only a legal CL variable
        // identifier, then pass it through the mapper's bound LIKE parameter.
        String name = request.getName();
        if (name != null && name.trim().matches("&amp;[A-Za-z0-9_#$@]+"))
            request.setName("&" + name.trim().substring(5));
        return callMapper.selectPageByTask(request);
    }
    @Override
    public PageResult<RpglemaFileAccessRelationDO> getFileAccessPage(Long projectId,
            RpglemaRelationPageReqVO request, Long userId) {
        prepare(projectId, request, userId); return fileAccessMapper.selectPageByTask(request);
    }
    @Override
    public PageResult<RpglemaDbFileRelationDO> getDbFilePage(Long projectId, RpglemaRelationPageReqVO request,
                                                             Long userId) {
        prepare(projectId, request, userId); return dbFileRelationMapper.selectPageByTask(request);
    }

    private void prepare(Long projectId, RpglemaRelationPageReqVO request, Long userId) {
        projectService.getProject(projectId, userId);
        Long taskId = request.getTaskId() == null ? latestUsableTask(projectId) : request.getTaskId();
        RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        RpglemaRelationProjectionManifestDO manifest = manifestMapper.selectByTaskId(taskId);
        if (task == null || !projectId.equals(task.getProjectId()) || !USABLE.contains(task.getTaskStatus())
                || manifest == null || !"COMPLETED".equals(manifest.getProjectionStatus())
                || !projectId.equals(manifest.getProjectId())) throw exception(RELATION_RESULT_NOT_EXISTS);
        request.setProjectId(projectId); request.setTaskId(taskId);
    }

    private Long latestUsableTask(Long projectId) {
        for (RpglemaRelationProjectionManifestDO manifest : manifestMapper.selectListByProjectId(projectId)) {
            RpglemaAnalysisTaskDO task = taskMapper.selectById(manifest.getTaskId());
            if (task != null && projectId.equals(task.getProjectId()) && USABLE.contains(task.getTaskStatus())) {
                return task.getId();
            }
        }
        throw exception(RELATION_RESULT_NOT_EXISTS);
    }
}
