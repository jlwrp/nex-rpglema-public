package cn.fleet.app.rpglema.controller.admin.graph;

import cn.fleet.app.rpglema.controller.admin.graph.vo.RpglemaGraphReqVO;
import cn.fleet.app.rpglema.controller.admin.graph.vo.RpglemaGraphResultRespVO;
import cn.fleet.app.rpglema.service.graph.RpglemaGraphQueryService;
import cn.fleet.framework.common.pojo.CommonResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/rpglema/projects/{projectId}/graph")
@Validated
public class RpglemaGraphController {
    @Resource private RpglemaGraphQueryService service;

    @GetMapping
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:graph:query')")
    public CommonResult<RpglemaGraphResultRespVO> query(@PathVariable("projectId") Long projectId,
                                                        @Valid RpglemaGraphReqVO request) {
        return success(service.query(projectId, request, getLoginUserId()));
    }
}
