package cn.fleet.app.rpglema.controller.admin.lineage;
import cn.fleet.app.rpglema.controller.admin.lineage.vo.*;
import cn.fleet.app.rpglema.service.lineage.RpglemaLineageQueryService;
import cn.fleet.framework.common.pojo.CommonResult;
import cn.fleet.framework.common.pojo.PageResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/rpglema/projects/{projectId}/lineage")
@Validated
public class RpglemaLineageController {
    @Resource private cn.fleet.app.rpglema.service.display.RpglemaReferenceNameService referenceNames;
    @Resource private RpglemaLineageQueryService service;
    @GetMapping("/summary")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') && @ss.hasPermission('rpglema:relation:query')")
    public CommonResult<RpglemaLineageSummaryRespVO> summary(@PathVariable("projectId") Long projectId,
            @RequestParam("taskId") @Positive Long taskId) {
        return success(referenceNames.enrich(projectId, service.summary(projectId, taskId, getLoginUserId())));
    }
    @GetMapping("/evidence/page")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') && @ss.hasPermission('rpglema:relation:query')")
    public CommonResult<PageResult<RpglemaLineageEvidenceRespVO>> page(@PathVariable("projectId") Long projectId,
            @Valid RpglemaLineagePageReqVO request) {
        return success(referenceNames.enrich(projectId, service.page(projectId, request, getLoginUserId())));
    }
    @GetMapping("/evidence/{evidenceId}")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') && @ss.hasPermission('rpglema:relation:query') && @ss.hasPermission('rpglema:source:query')")
    public CommonResult<RpglemaLineageDetailRespVO> detail(@PathVariable("projectId") Long projectId,
            @RequestParam("taskId") @Positive Long taskId, @PathVariable("evidenceId") @Positive Long evidenceId) {
        return success(referenceNames.enrich(projectId, service.detail(projectId, taskId, evidenceId, getLoginUserId())));
    }
}
