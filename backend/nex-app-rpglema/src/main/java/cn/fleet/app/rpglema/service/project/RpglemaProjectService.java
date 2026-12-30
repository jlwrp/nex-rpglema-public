package cn.fleet.app.rpglema.service.project;

import cn.fleet.app.rpglema.controller.admin.project.vo.RpglemaProjectMemberRespVO;
import cn.fleet.app.rpglema.controller.admin.project.vo.RpglemaProjectMemberSaveReqVO;
import cn.fleet.app.rpglema.controller.admin.project.vo.RpglemaProjectPageReqVO;
import cn.fleet.app.rpglema.controller.admin.project.vo.RpglemaProjectSaveReqVO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.framework.common.pojo.PageResult;

import java.util.Collection;
import java.util.List;

public interface RpglemaProjectService {

    Long createProject(RpglemaProjectSaveReqVO request, Long loginUserId);

    void updateProject(Long id, RpglemaProjectSaveReqVO request, Long loginUserId);

    void deleteProject(Long id, Long loginUserId);

    RpglemaProjectDO getProject(Long id, Long loginUserId);

    PageResult<RpglemaProjectDO> getProjectPage(RpglemaProjectPageReqVO request, Long loginUserId);

    List<RpglemaProjectMemberRespVO> getProjectMembers(Long projectId, Long loginUserId);

    Long saveProjectMember(Long projectId, RpglemaProjectMemberSaveReqVO request, Long loginUserId);

    void deleteProjectMember(Long projectId, Long memberId, Long loginUserId);

    boolean hasProjectAccess(Long projectId, Long userId);

    boolean isProjectOwnerOrAdmin(Long projectId, Long userId);

    Collection<Long> getAccessibleProjectIds(Long userId);

}
