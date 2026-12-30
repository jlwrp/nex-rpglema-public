package cn.fleet.app.rpglema.service.planning;

import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaObjectTagSaveReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaObjectTagRespVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaPlanningPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProgramModelDO;
import cn.fleet.app.rpglema.dal.dataobject.planning.RpglemaObjectTagDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProgramModelMapper;
import cn.fleet.app.rpglema.dal.mysql.planning.RpglemaObjectTagMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.pojo.PageResult;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
public class RpglemaObjectTagService {
    @Resource private RpglemaObjectTagMapper tagMapper;
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper;
    @Resource private RpglemaProjectService projectService;

    public List<RpglemaObjectTagDO> list(Long projectId, Long taskId, Long userId) {
        requireTask(projectId, taskId, userId); return tagMapper.selectListByTaskId(projectId, taskId);
    }

    public PageResult<RpglemaObjectTagRespVO> page(Long projectId, RpglemaPlanningPageReqVO request, Long userId) {
        validatePage(request); requireTask(projectId, request.getTaskId(), userId);
        PageResult<RpglemaObjectTagDO> page = tagMapper.selectPageByTaskId(projectId, request.getTaskId(), request);
        return new PageResult<>(page.getList().stream().map(RpglemaObjectTagRespVO::of).toList(), page.getTotal());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(Long projectId, RpglemaObjectTagSaveReqVO request, Long userId) {
        requireOwner(projectId, request.getTaskId(), userId); validateObject(projectId, request);
        RpglemaObjectTagDO item = new RpglemaObjectTagDO(); apply(item, projectId, request); tagMapper.insert(item); return item.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(Long projectId, Long id, RpglemaObjectTagSaveReqVO request, Long userId) {
        requireOwner(projectId, request.getTaskId(), userId); RpglemaObjectTagDO existing = requireTag(projectId, id);
        if (!request.getTaskId().equals(existing.getTaskId())) throw exception(OBJECT_TAG_INVALID);
        validateObject(projectId, request); apply(existing, projectId, request); tagMapper.updateById(existing);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long projectId, Long id, Long userId) {
        RpglemaObjectTagDO existing = requireTag(projectId, id); requireOwner(projectId, existing.getTaskId(), userId); tagMapper.deleteById(id);
    }

    private void validateObject(Long projectId, RpglemaObjectTagSaveReqVO request) {
        if ("PROGRAM".equals(request.getObjectType())) {
            RpglemaProgramModelDO value = request.getObjectId() == null ? null : programMapper.selectById(request.getObjectId());
            if (value == null || !projectId.equals(value.getProjectId()) || !request.getTaskId().equals(value.getTaskId())
                    || !request.getObjectName().equals(value.getProgramName())) throw exception(OBJECT_TAG_INVALID);
        } else if ("DB_FILE".equals(request.getObjectType())) {
            RpglemaDbFileModelDO value = request.getObjectId() == null ? null : dbFileMapper.selectById(request.getObjectId());
            if (value == null || !projectId.equals(value.getProjectId()) || !request.getTaskId().equals(value.getTaskId())
                    || !request.getObjectName().equals(value.getObjectName())) throw exception(OBJECT_TAG_INVALID);
        } else if (request.getObjectId() != null) {
            throw exception(OBJECT_TAG_INVALID);
        }
    }

    private void apply(RpglemaObjectTagDO item, Long projectId, RpglemaObjectTagSaveReqVO request) {
        item.setProjectId(projectId); item.setTaskId(request.getTaskId()); item.setObjectType(request.getObjectType());
        item.setObjectId(request.getObjectId()); item.setObjectName(request.getObjectName().trim()); item.setTagType(request.getTagType().trim());
        item.setTagValue(trim(request.getTagValue())); item.setRemark(trim(request.getRemark()));
    }
    private RpglemaObjectTagDO requireTag(Long projectId, Long id) {
        RpglemaObjectTagDO value = tagMapper.selectById(id);
        if (value == null || !projectId.equals(value.getProjectId())) throw exception(OBJECT_TAG_NOT_EXISTS); return value;
    }
    private void requireOwner(Long projectId, Long taskId, Long userId) {
        requireTask(projectId, taskId, userId);
        if (!projectService.isProjectOwnerOrAdmin(projectId, userId)) throw exception(PROJECT_ACCESS_DENIED);
    }
    private void requireTask(Long projectId, Long taskId, Long userId) {
        projectService.getProject(projectId, userId); RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        if (task == null || !projectId.equals(task.getProjectId())) throw exception(ANALYSIS_TASK_NOT_EXISTS);
    }
    private static String trim(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private static void validatePage(RpglemaPlanningPageReqVO request) {
        if (request.getTaskId() == null || request.getPageNo() == null || request.getPageNo() < 1
                || request.getPageSize() == null || request.getPageSize() < 1 || request.getPageSize() > 50) {
            throw exception(OBJECT_TAG_INVALID);
        }
    }
}
