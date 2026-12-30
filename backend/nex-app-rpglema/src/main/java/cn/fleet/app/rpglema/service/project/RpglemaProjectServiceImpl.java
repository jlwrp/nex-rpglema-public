package cn.fleet.app.rpglema.service.project;

import cn.fleet.app.rpglema.controller.admin.project.vo.RpglemaProjectMemberRespVO;
import cn.fleet.app.rpglema.controller.admin.project.vo.RpglemaProjectMemberSaveReqVO;
import cn.fleet.app.rpglema.controller.admin.project.vo.RpglemaProjectPageReqVO;
import cn.fleet.app.rpglema.controller.admin.project.vo.RpglemaProjectSaveReqVO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectMemberDO;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMemberMapper;
import cn.fleet.app.rpglema.enums.project.RpglemaProjectRole;
import cn.fleet.app.rpglema.enums.project.RpglemaProjectStatus;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.common.util.object.BeanUtils;
import cn.fleet.module.system.api.permission.PermissionApi;
import cn.fleet.module.system.api.user.AdminUserApi;
import cn.fleet.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
@Validated
public class RpglemaProjectServiceImpl implements RpglemaProjectService {

    public static final String PROJECT_ADMIN_PERMISSION = "rpglema:project:admin";
    private static final String DEFAULT_SOURCE_ORIGIN = "LOCAL_UPLOAD";

    @Resource
    private RpglemaProjectMapper projectMapper;
    @Resource
    private RpglemaProjectMemberMapper projectMemberMapper;
    @Resource
    private PermissionApi permissionApi;
    @Resource
    private AdminUserApi adminUserApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createProject(RpglemaProjectSaveReqVO request, Long loginUserId) {
        adminUserApi.validateUser(loginUserId);
        validateProjectCodeUnique(null, request.getProjectCode());
        RpglemaProjectDO project = BeanUtils.toBean(request, RpglemaProjectDO.class);
        project.setProjectCode(request.getProjectCode().trim());
        project.setSourceOrigin(defaultIfBlank(request.getSourceOrigin(), DEFAULT_SOURCE_ORIGIN));
        project.setProjectStatus(RpglemaProjectStatus.CREATED);
        projectMapper.insert(project);

        RpglemaProjectMemberDO owner = new RpglemaProjectMemberDO();
        owner.setProjectId(project.getId());
        owner.setUserId(loginUserId);
        owner.setProjectRole(RpglemaProjectRole.PROJECT_OWNER);
        owner.setEnabled(true);
        projectMemberMapper.insert(owner);
        return project.getId();
    }

    @Override
    public void updateProject(Long id, RpglemaProjectSaveReqVO request, Long loginUserId) {
        validateProjectManagePermission(id, loginUserId);
        validateProjectCodeUnique(id, request.getProjectCode());
        RpglemaProjectDO update = BeanUtils.toBean(request, RpglemaProjectDO.class);
        update.setId(id);
        update.setProjectCode(request.getProjectCode().trim());
        update.setSourceOrigin(defaultIfBlank(request.getSourceOrigin(), DEFAULT_SOURCE_ORIGIN));
        projectMapper.updateById(update);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProject(Long id, Long loginUserId) {
        lockProject(id);
        if (!isApplicationAdmin(loginUserId)) {
            throw exception(PROJECT_ACCESS_DENIED);
        }
        projectMapper.deleteById(id);
        projectMemberMapper.selectListByProjectId(id)
                .forEach(member -> projectMemberMapper.deleteById(member.getId()));
    }

    @Override
    public RpglemaProjectDO getProject(Long id, Long loginUserId) {
        validateProjectAccess(id, loginUserId);
        return validateProjectExists(id);
    }

    @Override
    public PageResult<RpglemaProjectDO> getProjectPage(RpglemaProjectPageReqVO request, Long loginUserId) {
        if (isApplicationAdmin(loginUserId)) {
            return projectMapper.selectProjectPage(request, null);
        }
        Collection<Long> projectIds = getAccessibleProjectIds(loginUserId);
        if (projectIds.isEmpty()) {
            return PageResult.empty();
        }
        return projectMapper.selectProjectPage(request, projectIds);
    }

    @Override
    public List<RpglemaProjectMemberRespVO> getProjectMembers(Long projectId, Long loginUserId) {
        validateProjectManagePermission(projectId, loginUserId);
        List<RpglemaProjectMemberDO> members = projectMemberMapper.selectListByProjectId(projectId);
        Set<Long> userIds = members.stream().map(RpglemaProjectMemberDO::getUserId).collect(Collectors.toSet());
        Map<Long, AdminUserRespDTO> users = userIds.isEmpty() ? Collections.emptyMap()
                : adminUserApi.getUserMap(userIds);
        return BeanUtils.toBean(members, RpglemaProjectMemberRespVO.class, response -> {
            AdminUserRespDTO user = users.get(response.getUserId());
            if (user != null) {
                response.setNickname(user.getNickname());
            }
        });
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveProjectMember(Long projectId, RpglemaProjectMemberSaveReqVO request, Long loginUserId) {
        RpglemaProjectDO project = lockProject(projectId);
        requireProjectManager(projectId, loginUserId);
        validateProjectRole(request.getProjectRole());
        adminUserApi.validateUser(request.getUserId());

        RpglemaProjectMemberDO member = projectMemberMapper.selectByProjectIdAndUserId(projectId,
                request.getUserId());
        if (member == null) {
            member = BeanUtils.toBean(request, RpglemaProjectMemberDO.class);
            member.setProjectId(projectId);
            Long removedId = projectMemberMapper.selectRemovedId(project.getTenantId(), projectId,
                    request.getUserId());
            if (removedId != null) {
                member.setId(removedId);
                member.setTenantId(project.getTenantId());
                member.setUpdater(String.valueOf(loginUserId));
                if (projectMemberMapper.restoreRemoved(member) != 1) {
                    throw exception(PROJECT_MEMBER_NOT_EXISTS);
                }
                return removedId;
            }
            projectMemberMapper.insert(member);
            return member.getId();
        }
        if (isEnabledOwner(member)
                && (!RpglemaProjectRole.PROJECT_OWNER.equals(request.getProjectRole())
                || !Boolean.TRUE.equals(request.getEnabled()))) {
            ensureAnotherEnabledOwner(projectId, member.getId());
        }
        member.setProjectRole(request.getProjectRole());
        member.setEnabled(request.getEnabled());
        member.setRemark(request.getRemark());
        projectMemberMapper.updateById(member);
        return member.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteProjectMember(Long projectId, Long memberId, Long loginUserId) {
        lockProject(projectId);
        requireProjectManager(projectId, loginUserId);
        RpglemaProjectMemberDO member = projectMemberMapper.selectById(memberId);
        if (member == null || !projectId.equals(member.getProjectId())) {
            throw exception(PROJECT_MEMBER_NOT_EXISTS);
        }
        if (isEnabledOwner(member)) {
            ensureAnotherEnabledOwner(projectId, memberId);
        }
        projectMemberMapper.deleteById(memberId);
    }

    @Override
    public boolean hasProjectAccess(Long projectId, Long userId) {
        if (isApplicationAdmin(userId)) {
            return true;
        }
        RpglemaProjectMemberDO member = projectMemberMapper.selectByProjectIdAndUserId(projectId, userId);
        return member != null && Boolean.TRUE.equals(member.getEnabled());
    }

    @Override
    public boolean isProjectOwnerOrAdmin(Long projectId, Long userId) {
        if (isApplicationAdmin(userId)) {
            return true;
        }
        RpglemaProjectMemberDO member = projectMemberMapper.selectByProjectIdAndUserId(projectId, userId);
        return isEnabledOwner(member);
    }

    @Override
    public Collection<Long> getAccessibleProjectIds(Long userId) {
        if (userId == null) {
            return Collections.emptySet();
        }
        return projectMemberMapper.selectEnabledListByUserId(userId).stream()
                .map(RpglemaProjectMemberDO::getProjectId).collect(Collectors.toSet());
    }

    private boolean isApplicationAdmin(Long userId) {
        return userId != null && permissionApi.hasAnyPermissions(userId, PROJECT_ADMIN_PERMISSION);
    }

    private void validateProjectAccess(Long projectId, Long userId) {
        validateProjectExists(projectId);
        if (!hasProjectAccess(projectId, userId)) {
            throw exception(PROJECT_ACCESS_DENIED);
        }
    }

    private void validateProjectManagePermission(Long projectId, Long userId) {
        validateProjectExists(projectId);
        requireProjectManager(projectId, userId);
    }

    private void requireProjectManager(Long projectId, Long userId) {
        if (!isProjectOwnerOrAdmin(projectId, userId)) {
            throw exception(PROJECT_ACCESS_DENIED);
        }
    }

    private RpglemaProjectDO lockProject(Long id) {
        RpglemaProjectDO project = projectMapper.selectByIdForUpdate(id);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private RpglemaProjectDO validateProjectExists(Long id) {
        RpglemaProjectDO project = projectMapper.selectById(id);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private void validateProjectCodeUnique(Long id, String projectCode) {
        RpglemaProjectDO existing = projectMapper.selectByProjectCode(projectCode.trim());
        if (existing != null && (id == null || !id.equals(existing.getId()))) {
            throw exception(PROJECT_CODE_DUPLICATE);
        }
    }

    private void validateProjectRole(String projectRole) {
        if (!RpglemaProjectRole.VALUES.contains(projectRole)) {
            throw exception(PROJECT_ROLE_INVALID);
        }
    }

    private void ensureAnotherEnabledOwner(Long projectId, Long excludedMemberId) {
        boolean hasAnotherOwner = projectMemberMapper.selectListByProjectId(projectId).stream()
                .anyMatch(candidate -> !candidate.getId().equals(excludedMemberId) && isEnabledOwner(candidate));
        if (!hasAnotherOwner) {
            throw exception(PROJECT_OWNER_REQUIRED);
        }
    }

    private boolean isEnabledOwner(RpglemaProjectMemberDO member) {
        return member != null && Boolean.TRUE.equals(member.getEnabled())
                && RpglemaProjectRole.PROJECT_OWNER.equals(member.getProjectRole());
    }

    private String defaultIfBlank(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

}
