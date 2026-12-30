package cn.fleet.app.rpglema.service.project;

import cn.fleet.app.rpglema.controller.admin.project.vo.RpglemaProjectMemberSaveReqVO;
import cn.fleet.app.rpglema.controller.admin.project.vo.RpglemaProjectSaveReqVO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectMemberDO;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMemberMapper;
import cn.fleet.app.rpglema.enums.project.RpglemaProjectRole;
import cn.fleet.framework.common.exception.ServiceException;
import cn.fleet.module.system.api.permission.PermissionApi;
import cn.fleet.module.system.api.user.AdminUserApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaProjectServiceImplTest {

    @Mock
    private RpglemaProjectMapper projectMapper;
    @Mock
    private RpglemaProjectMemberMapper projectMemberMapper;
    @Mock
    private PermissionApi permissionApi;
    @Mock
    private AdminUserApi adminUserApi;
    @InjectMocks
    private RpglemaProjectServiceImpl service;

    @Test
    void createProjectCreatesAuthenticatedOwnerAndFrozenDefaults() {
        doAnswer(invocation -> {
            ((RpglemaProjectDO) invocation.getArgument(0)).setId(8L);
            return 1;
        }).when(projectMapper).insert(any(RpglemaProjectDO.class));

        Long projectId = service.createProject(validProject(), 20L);

        assertEquals(8L, projectId);
        verify(adminUserApi).validateUser(20L);
        ArgumentCaptor<RpglemaProjectDO> projectCaptor = ArgumentCaptor.forClass(RpglemaProjectDO.class);
        verify(projectMapper).insert(projectCaptor.capture());
        assertEquals("DEMO", projectCaptor.getValue().getProjectCode());
        assertEquals("LOCAL_UPLOAD", projectCaptor.getValue().getSourceOrigin());
        assertEquals("CREATED", projectCaptor.getValue().getProjectStatus());
        ArgumentCaptor<RpglemaProjectMemberDO> memberCaptor = ArgumentCaptor.forClass(RpglemaProjectMemberDO.class);
        verify(projectMemberMapper).insert(memberCaptor.capture());
        assertEquals(8L, memberCaptor.getValue().getProjectId());
        assertEquals(20L, memberCaptor.getValue().getUserId());
        assertEquals(RpglemaProjectRole.PROJECT_OWNER, memberCaptor.getValue().getProjectRole());
        assertTrue(memberCaptor.getValue().getEnabled());
    }

    @Test
    void viewerCannotUpdateProjectEvenWithControllerPermission() {
        when(projectMapper.selectById(8L)).thenReturn(project(8L));
        when(permissionApi.hasAnyPermissions(30L, RpglemaProjectServiceImpl.PROJECT_ADMIN_PERMISSION))
                .thenReturn(false);
        when(projectMemberMapper.selectByProjectIdAndUserId(8L, 30L))
                .thenReturn(member(2L, 8L, 30L, RpglemaProjectRole.VIEWER, true));

        assertServiceError(() -> service.updateProject(8L, validProject(), 30L), PROJECT_ACCESS_DENIED.getCode());
        verify(projectMapper, never()).updateById(any(RpglemaProjectDO.class));
    }

    @Test
    void applicationAdminCanAccessAndDeleteAcrossProjects() {
        when(projectMapper.selectByIdForUpdate(8L)).thenReturn(project(8L));
        when(permissionApi.hasAnyPermissions(99L, RpglemaProjectServiceImpl.PROJECT_ADMIN_PERMISSION))
                .thenReturn(true);
        when(projectMemberMapper.selectListByProjectId(8L)).thenReturn(List.of(
                member(1L, 8L, 20L, RpglemaProjectRole.PROJECT_OWNER, true)));

        service.deleteProject(8L, 99L);

        verify(projectMapper).deleteById(8L);
        verify(projectMemberMapper).deleteById(1L);
        verify(projectMemberMapper, never()).selectByProjectIdAndUserId(8L, 99L);
    }

    @Test
    void ownerCannotDeleteProjectWithoutApplicationAdminPermission() {
        when(projectMapper.selectByIdForUpdate(8L)).thenReturn(project(8L));
        when(permissionApi.hasAnyPermissions(20L, RpglemaProjectServiceImpl.PROJECT_ADMIN_PERMISSION))
                .thenReturn(false);

        assertServiceError(() -> service.deleteProject(8L, 20L), PROJECT_ACCESS_DENIED.getCode());
        verify(projectMapper, never()).deleteById(8L);
    }

    @Test
    void lastEnabledOwnerCannotBeDeleted() {
        RpglemaProjectMemberDO owner = member(1L, 8L, 20L, RpglemaProjectRole.PROJECT_OWNER, true);
        when(projectMapper.selectByIdForUpdate(8L)).thenReturn(project(8L));
        when(permissionApi.hasAnyPermissions(20L, RpglemaProjectServiceImpl.PROJECT_ADMIN_PERMISSION))
                .thenReturn(false);
        when(projectMemberMapper.selectByProjectIdAndUserId(8L, 20L)).thenReturn(owner);
        when(projectMemberMapper.selectById(1L)).thenReturn(owner);
        when(projectMemberMapper.selectListByProjectId(8L)).thenReturn(List.of(owner));

        assertServiceError(() -> service.deleteProjectMember(8L, 1L, 20L), PROJECT_OWNER_REQUIRED.getCode());
        verify(projectMemberMapper, never()).deleteById(1L);
    }

    @Test
    void invalidProjectRoleIsRejectedBeforeUserMutation() {
        when(projectMapper.selectByIdForUpdate(8L)).thenReturn(project(8L));
        when(permissionApi.hasAnyPermissions(20L, RpglemaProjectServiceImpl.PROJECT_ADMIN_PERMISSION))
                .thenReturn(false);
        when(projectMemberMapper.selectByProjectIdAndUserId(8L, 20L))
                .thenReturn(member(1L, 8L, 20L, RpglemaProjectRole.PROJECT_OWNER, true));
        RpglemaProjectMemberSaveReqVO request = new RpglemaProjectMemberSaveReqVO();
        request.setUserId(30L);
        request.setProjectRole("EDITOR");
        request.setEnabled(true);

        assertServiceError(() -> service.saveProjectMember(8L, request, 20L), PROJECT_ROLE_INVALID.getCode());
        verify(adminUserApi, never()).validateUser(30L);
        verify(projectMemberMapper, never()).insert(any(RpglemaProjectMemberDO.class));
    }

    @Test
    void readdingRemovedMemberRestoresOriginalIdWithRequestedRoleAndStatus() {
        RpglemaProjectDO project = project(8L);
        project.setTenantId(7L);
        when(projectMapper.selectByIdForUpdate(8L)).thenReturn(project);
        when(permissionApi.hasAnyPermissions(99L, RpglemaProjectServiceImpl.PROJECT_ADMIN_PERMISSION))
                .thenReturn(true);
        when(projectMemberMapper.selectRemovedId(7L, 8L, 30L)).thenReturn(2L);
        when(projectMemberMapper.restoreRemoved(any())).thenReturn(1);
        RpglemaProjectMemberSaveReqVO request = new RpglemaProjectMemberSaveReqVO();
        request.setUserId(30L);
        request.setProjectRole(RpglemaProjectRole.VIEWER);
        request.setEnabled(false);

        assertEquals(2L, service.saveProjectMember(8L, request, 99L));

        ArgumentCaptor<RpglemaProjectMemberDO> restored = ArgumentCaptor.forClass(RpglemaProjectMemberDO.class);
        verify(projectMemberMapper).restoreRemoved(restored.capture());
        assertEquals(2L, restored.getValue().getId());
        assertEquals(7L, restored.getValue().getTenantId());
        assertEquals(8L, restored.getValue().getProjectId());
        assertEquals(30L, restored.getValue().getUserId());
        assertEquals(RpglemaProjectRole.VIEWER, restored.getValue().getProjectRole());
        assertFalse(restored.getValue().getEnabled());
        verify(adminUserApi).validateUser(30L);
        verify(projectMemberMapper, never()).insert(any(RpglemaProjectMemberDO.class));
    }

    private RpglemaProjectSaveReqVO validProject() {
        RpglemaProjectSaveReqVO request = new RpglemaProjectSaveReqVO();
        request.setProjectCode(" DEMO ");
        request.setProjectName("Demo project");
        return request;
    }

    private RpglemaProjectDO project(Long id) {
        RpglemaProjectDO project = new RpglemaProjectDO();
        project.setId(id);
        return project;
    }

    private RpglemaProjectMemberDO member(Long id, Long projectId, Long userId, String role, boolean enabled) {
        RpglemaProjectMemberDO member = new RpglemaProjectMemberDO();
        member.setId(id);
        member.setProjectId(projectId);
        member.setUserId(userId);
        member.setProjectRole(role);
        member.setEnabled(enabled);
        return member;
    }

    private void assertServiceError(Runnable action, int expectedCode) {
        ServiceException exception = assertThrows(ServiceException.class, action::run);
        assertEquals(expectedCode, exception.getCode());
    }

}
