package cn.fleet.app.rpglema.controller.admin.risk;

import cn.fleet.app.rpglema.controller.admin.risk.vo.*;
import cn.fleet.app.rpglema.service.risk.RpglemaRiskQueryService;
import cn.fleet.framework.common.pojo.CommonResult;
import cn.fleet.framework.common.pojo.PageResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController @RequestMapping("/rpglema/projects/{projectId}/risks") @Validated
public class RpglemaRiskController {
    @Resource private cn.fleet.app.rpglema.service.display.RpglemaReferenceNameService referenceNames;
    @Resource private RpglemaRiskQueryService service;
    @GetMapping("/summary") @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:risk:query')")
    public CommonResult<RpglemaRiskSummaryRespVO> summary(@PathVariable("projectId") Long projectId, @RequestParam("taskId") Long taskId) {
        return success(referenceNames.enrich(projectId, service.summary(projectId, taskId, getLoginUserId()))); }
    @GetMapping("/page") @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:risk:query')")
    public CommonResult<PageResult<RpglemaRiskRespVO>> page(@PathVariable("projectId") Long projectId, @Valid RpglemaRiskPageReqVO request) {
        return success(referenceNames.enrich(projectId, service.page(projectId, request, getLoginUserId()))); }
    @GetMapping("/{candidateId}") @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:risk:query') and @ss.hasPermission('rpglema:source:query')")
    public CommonResult<RpglemaRiskDetailRespVO> detail(@PathVariable("projectId") Long projectId, @RequestParam("taskId") Long taskId,
            @PathVariable("candidateId") Long candidateId) { return success(referenceNames.enrich(projectId, service.detail(projectId, taskId, candidateId, getLoginUserId()))); }
    @PutMapping("/{candidateId}/decision") @PreAuthorize("@ss.hasPermission('rpglema:risk:handle')")
    public CommonResult<BigDecimal> handle(@PathVariable("projectId") Long projectId, @RequestParam("taskId") Long taskId,
            @PathVariable("candidateId") Long candidateId, @Valid @RequestBody RpglemaRiskDecisionReqVO request) {
        return success(service.handle(projectId, taskId, candidateId, request, getLoginUserId())); }
    @PostMapping("/recalculate") @PreAuthorize("@ss.hasPermission('rpglema:risk:handle')")
    public CommonResult<BigDecimal> recalculate(@PathVariable("projectId") Long projectId, @RequestParam("taskId") Long taskId) {
        return success(service.recalculate(projectId, taskId, getLoginUserId())); }
}
