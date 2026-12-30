package cn.fleet.app.rpglema.controller.admin.overview;

import cn.fleet.app.rpglema.controller.admin.overview.vo.RpglemaProjectOverviewRespVO;
import cn.fleet.app.rpglema.controller.admin.overview.vo.RpglemaWorkbenchOverviewRespVO;
import cn.fleet.app.rpglema.service.overview.RpglemaOverviewService;
import cn.fleet.framework.common.pojo.CommonResult;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/rpglema")
public class RpglemaOverviewController {
    @Resource private RpglemaOverviewService service;

    @GetMapping("/workbench/overview") @PreAuthorize("@ss.hasPermission('rpglema:project:query') and @ss.hasPermission('rpglema:overview:query')")
    public CommonResult<RpglemaWorkbenchOverviewRespVO> workbench() { return success(service.workbench(getLoginUserId())); }

    @GetMapping("/projects/{projectId}/overview")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:overview:query')")
    public CommonResult<RpglemaProjectOverviewRespVO> project(@PathVariable("projectId") Long projectId,
                                                              @RequestParam("taskId") Long taskId) {
        return success(service.project(projectId, taskId, getLoginUserId()));
    }
}
