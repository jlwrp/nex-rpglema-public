package cn.fleet.app.rpglema.controller.admin.project;

import cn.fleet.app.rpglema.controller.admin.project.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.pojo.CommonResult;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.common.util.object.BeanUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - RPGLE-MA 项目")
@RestController
@RequestMapping("/rpglema/projects")
@Validated
public class RpglemaProjectController {

    @Resource
    private RpglemaProjectService projectService;

    @GetMapping("/page")
    @Operation(summary = "分页查询可访问项目")
    @PreAuthorize("@ss.hasPermission('rpglema:project:query')")
    public CommonResult<PageResult<RpglemaProjectRespVO>> getProjectPage(
            @Valid RpglemaProjectPageReqVO request) {
        return success(BeanUtils.toBean(projectService.getProjectPage(request, getLoginUserId()),
                RpglemaProjectRespVO.class));
    }

    @GetMapping("/{id}")
    @Operation(summary = "查询项目详情")
    @Parameter(name = "id", description = "项目 ID", required = true)
    @PreAuthorize("@ss.hasPermission('rpglema:project:query')")
    public CommonResult<RpglemaProjectDetailRespVO> getProject(@PathVariable("id") Long id) {
        RpglemaProjectDO project = projectService.getProject(id, getLoginUserId());
        RpglemaProjectDetailRespVO response = BeanUtils.toBean(project, RpglemaProjectDetailRespVO.class);
        boolean manager = projectService.isProjectOwnerOrAdmin(id, getLoginUserId());
        boolean viewer = projectService.hasProjectAccess(id, getLoginUserId());
        RpglemaProjectDetailRespVO.Permission permission = new RpglemaProjectDetailRespVO.Permission();
        permission.setCanEdit(manager);
        permission.setCanUpload(manager);
        permission.setCanAnalyze(manager);
        permission.setCanConfirm(manager);
        permission.setCanExportReport(viewer);
        response.setPermission(permission);
        return success(response);
    }

    @PostMapping
    @Operation(summary = "创建项目")
    @PreAuthorize("@ss.hasPermission('rpglema:project:create')")
    public CommonResult<Long> createProject(@Valid @RequestBody RpglemaProjectSaveReqVO request) {
        return success(projectService.createProject(request, getLoginUserId()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新项目")
    @PreAuthorize("@ss.hasPermission('rpglema:project:update')")
    public CommonResult<Boolean> updateProject(@PathVariable("id") Long id,
                                                @Valid @RequestBody RpglemaProjectSaveReqVO request) {
        projectService.updateProject(id, request, getLoginUserId());
        return success(true);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除项目（应用管理员）")
    @PreAuthorize("@ss.hasPermission('rpglema:project:delete')")
    public CommonResult<Boolean> deleteProject(@PathVariable("id") Long id) {
        projectService.deleteProject(id, getLoginUserId());
        return success(true);
    }

    @GetMapping("/{projectId}/members")
    @Operation(summary = "查询项目成员")
    @PreAuthorize("@ss.hasPermission('rpglema:project-member:manage')")
    public CommonResult<List<RpglemaProjectMemberRespVO>> getProjectMembers(
            @PathVariable("projectId") Long projectId) {
        return success(projectService.getProjectMembers(projectId, getLoginUserId()));
    }

    @PostMapping("/{projectId}/members")
    @Operation(summary = "新增或更新项目成员")
    @PreAuthorize("@ss.hasPermission('rpglema:project-member:manage')")
    public CommonResult<Long> saveProjectMember(@PathVariable("projectId") Long projectId,
                                                 @Valid @RequestBody RpglemaProjectMemberSaveReqVO request) {
        return success(projectService.saveProjectMember(projectId, request, getLoginUserId()));
    }

    @DeleteMapping("/{projectId}/members/{memberId}")
    @Operation(summary = "删除项目成员")
    @PreAuthorize("@ss.hasPermission('rpglema:project-member:manage')")
    public CommonResult<Boolean> deleteProjectMember(@PathVariable("projectId") Long projectId,
                                                      @PathVariable("memberId") Long memberId) {
        projectService.deleteProjectMember(projectId, memberId, getLoginUserId());
        return success(true);
    }

}
