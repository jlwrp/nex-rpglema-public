package cn.fleet.app.rpglema.controller.admin.relation;

import cn.fleet.app.rpglema.controller.admin.relation.vo.*;
import cn.fleet.app.rpglema.service.relation.RpglemaRelationQueryService;
import cn.fleet.framework.common.pojo.CommonResult;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.common.util.object.BeanUtils;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/rpglema/projects/{projectId}/relations")
@Validated
public class RpglemaRelationController {
    @Resource private cn.fleet.app.rpglema.service.display.RpglemaReferenceNameService referenceNames;
    @Resource private RpglemaRelationQueryService relationService;

    @GetMapping("/copies/page")
    @PreAuthorize("@ss.hasPermission('rpglema:relation:query')")
    public CommonResult<PageResult<RpglemaCopyRelationRespVO>> getCopies(@PathVariable("projectId") Long projectId,
            @Valid RpglemaRelationPageReqVO request) {
        return success(referenceNames.enrich(projectId, BeanUtils.toBean(relationService.getCopyPage(projectId, request, getLoginUserId()),
                RpglemaCopyRelationRespVO.class)));
    }
    @GetMapping("/calls/page")
    @PreAuthorize("@ss.hasPermission('rpglema:relation:query')")
    public CommonResult<PageResult<RpglemaCallRelationRespVO>> getCalls(@PathVariable("projectId") Long projectId,
            @Valid RpglemaRelationPageReqVO request) {
        return success(referenceNames.enrich(projectId, BeanUtils.toBean(relationService.getCallPage(projectId, request, getLoginUserId()),
                RpglemaCallRelationRespVO.class)));
    }
    @GetMapping("/file-accesses/page")
    @PreAuthorize("@ss.hasPermission('rpglema:relation:query')")
    public CommonResult<PageResult<RpglemaFileAccessRelationRespVO>> getFileAccesses(
            @PathVariable("projectId") Long projectId,
            @Valid RpglemaRelationPageReqVO request) {
        return success(referenceNames.enrich(projectId, BeanUtils.toBean(relationService.getFileAccessPage(projectId, request, getLoginUserId()),
                RpglemaFileAccessRelationRespVO.class)));
    }
    @GetMapping("/db-files/page")
    @PreAuthorize("@ss.hasPermission('rpglema:relation:query')")
    public CommonResult<PageResult<RpglemaDbFileRelationRespVO>> getDbFiles(@PathVariable("projectId") Long projectId,
            @Valid RpglemaRelationPageReqVO request) {
        return success(referenceNames.enrich(projectId, BeanUtils.toBean(relationService.getDbFilePage(projectId, request, getLoginUserId()),
                RpglemaDbFileRelationRespVO.class)));
    }
}
