package cn.fleet.app.rpglema.controller.admin.rule;

import cn.fleet.app.rpglema.controller.admin.rule.vo.*;
import cn.fleet.app.rpglema.service.rule.RpglemaBusinessRuleQueryService;
import cn.fleet.framework.common.pojo.CommonResult;
import cn.fleet.framework.common.pojo.PageResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/rpglema/projects/{projectId}/business-rules")
@Validated
public class RpglemaBusinessRuleController {
    @Resource private cn.fleet.app.rpglema.service.display.RpglemaReferenceNameService referenceNames;
    @Resource private RpglemaBusinessRuleQueryService service;

    @GetMapping("/summary")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:rule:query')")
    public CommonResult<RpglemaBusinessRuleSummaryRespVO> summary(@PathVariable("projectId") Long projectId,
            @RequestParam("taskId") Long taskId) { return success(referenceNames.enrich(projectId, service.summary(projectId, taskId, getLoginUserId()))); }

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:rule:query')")
    public CommonResult<PageResult<RpglemaBusinessRuleRespVO>> page(@PathVariable("projectId") Long projectId,
            @Valid RpglemaBusinessRulePageReqVO request) {
        return success(referenceNames.enrich(projectId, service.page(projectId, request, getLoginUserId())));
    }

    @GetMapping("/{candidateId}")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:rule:query') and @ss.hasPermission('rpglema:source:query')")
    public CommonResult<RpglemaBusinessRuleDetailRespVO> detail(@PathVariable("projectId") Long projectId,
            @RequestParam("taskId") Long taskId, @PathVariable("candidateId") Long candidateId) {
        return success(referenceNames.enrich(projectId, service.detail(projectId, taskId, candidateId, getLoginUserId())));
    }

    @PutMapping("/{candidateId}/decision")
    @PreAuthorize("@ss.hasPermission('rpglema:rule:confirm')")
    public CommonResult<Boolean> decide(@PathVariable("projectId") Long projectId,
            @RequestParam("taskId") Long taskId, @PathVariable("candidateId") Long candidateId,
            @Valid @RequestBody RpglemaBusinessRuleDecisionReqVO request) {
        service.decide(projectId, taskId, candidateId, request, getLoginUserId()); return success(true);
    }
}
