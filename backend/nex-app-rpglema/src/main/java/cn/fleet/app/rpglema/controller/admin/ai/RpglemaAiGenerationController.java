package cn.fleet.app.rpglema.controller.admin.ai;

import cn.fleet.app.rpglema.controller.admin.ai.vo.*;
import cn.fleet.app.rpglema.service.ai.RpglemaAiGenerationService;
import cn.fleet.framework.common.pojo.CommonResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/rpglema/projects/{projectId}/ai")
@Validated
public class RpglemaAiGenerationController {
    @Resource private cn.fleet.app.rpglema.service.display.RpglemaReferenceNameService referenceNames;
    @Resource private RpglemaAiGenerationService service;

    @GetMapping("/status")
    @PreAuthorize("@ss.hasPermission('rpglema:ai:query')")
    public CommonResult<RpglemaAiStatusRespVO> status(@PathVariable("projectId") Long projectId) {
        return success(service.status(projectId, getLoginUserId()));
    }

    @GetMapping("/records")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:ai:query')")
    public CommonResult<List<RpglemaAiRecordRespVO>> records(@PathVariable("projectId") Long projectId,
                                                              @RequestParam("taskId") Long taskId) {
        return success(referenceNames.enrich(projectId, service.records(projectId, taskId, getLoginUserId()).stream().map(RpglemaAiRecordRespVO::of).toList()));
    }

    @PostMapping("/generate")
    @PreAuthorize("@ss.hasPermission('rpglema:ai:generate')")
    public CommonResult<RpglemaAiRecordRespVO> generate(@PathVariable("projectId") Long projectId,
                                                        @Valid @RequestBody RpglemaAiGenerateReqVO request) {
        return success(referenceNames.enrich(projectId, RpglemaAiRecordRespVO.of(service.generate(projectId, request, getLoginUserId()))));
    }

    @PostMapping("/records/{recordId}/retry")
    @PreAuthorize("@ss.hasPermission('rpglema:ai:generate')")
    public CommonResult<RpglemaAiRecordRespVO> retry(@PathVariable("projectId") Long projectId,
                                                     @PathVariable("recordId") Long recordId) {
        return success(referenceNames.enrich(projectId, RpglemaAiRecordRespVO.of(service.retry(projectId, recordId, getLoginUserId()))));
    }

    @PutMapping("/records/{recordId}/confirmation")
    @PreAuthorize("@ss.hasPermission('rpglema:ai:confirm')")
    public CommonResult<Boolean> confirm(@PathVariable("projectId") Long projectId,
                                         @PathVariable("recordId") Long recordId,
                                         @Valid @RequestBody RpglemaAiConfirmReqVO request) {
        service.confirm(projectId, recordId, request, getLoginUserId()); return success(true);
    }
}
