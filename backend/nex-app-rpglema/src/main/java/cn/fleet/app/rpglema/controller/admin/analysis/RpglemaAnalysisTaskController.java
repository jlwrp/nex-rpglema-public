package cn.fleet.app.rpglema.controller.admin.analysis;

import cn.fleet.app.rpglema.controller.admin.analysis.vo.*;
import cn.fleet.app.rpglema.service.analysis.RpglemaAnalysisTaskService;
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
@RequestMapping("/rpglema/projects/{projectId}/analysis-tasks")
@Validated
public class RpglemaAnalysisTaskController {
    @Resource private cn.fleet.app.rpglema.service.display.RpglemaReferenceNameService referenceNames;
    @Resource private RpglemaAnalysisTaskService taskService;
    @Resource private cn.fleet.app.rpglema.service.analysis.RpglemaTaskInputService taskInputs;
    @Resource private cn.fleet.app.rpglema.service.analysis.RpglemaFileStructureQueryService structures;

    @PostMapping
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:run')")
    public CommonResult<Long> create(@PathVariable("projectId") Long projectId,
                                     @Valid @RequestBody RpglemaAnalysisTaskCreateReqVO request) {
        return success(taskService.createTask(projectId, request, getLoginUserId()));
    }

    @GetMapping("/page")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query')")
    public CommonResult<PageResult<RpglemaAnalysisTaskRespVO>> page(
            @PathVariable("projectId") Long projectId, @Valid RpglemaAnalysisTaskPageReqVO request) {
        request.setProjectId(projectId);
        var page = BeanUtils.toBean(taskService.getTaskPage(request, getLoginUserId()), RpglemaAnalysisTaskRespVO.class);
        enrichInputs(projectId, page.getList());
        return success(referenceNames.enrich(projectId, page));
    }

    @GetMapping("/{taskId}")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query')")
    public CommonResult<RpglemaAnalysisTaskRespVO> get(@PathVariable("projectId") Long projectId,
                                                        @PathVariable("taskId") Long taskId) {
        var task = BeanUtils.toBean(taskService.getTask(projectId, taskId, getLoginUserId()), RpglemaAnalysisTaskRespVO.class);
        enrichInputs(projectId, java.util.List.of(task));
        return success(referenceNames.enrich(projectId, task));
    }

    private void enrichInputs(Long projectId, java.util.List<RpglemaAnalysisTaskRespVO> rows) {
        if (rows == null || rows.isEmpty()) return;
        var batches = rows.stream().map(RpglemaAnalysisTaskRespVO::getUploadBatchId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        var inputs = taskInputs.describe(projectId, batches, getLoginUserId());
        for (var row : rows) {
            var input = inputs.get(row.getUploadBatchId());
            row.setInputType(input == null ? (row.getUploadBatchId() == null ? "UNKNOWN" : "LEGACY_BATCH") : input.type());
            if (input != null) {
                row.setSourceVersionId(input.versionId());
                row.setSourceVersionName(input.versionName());
            }
        }
    }

    @GetMapping("/{taskId}/logs")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query')")
    public CommonResult<PageResult<RpglemaAnalysisTaskLogRespVO>> logs(
            @PathVariable("projectId") Long projectId, @PathVariable("taskId") Long taskId,
            @Valid RpglemaAnalysisTaskLogPageReqVO request) {
        request.setTaskId(taskId);
        return success(referenceNames.enrich(projectId, BeanUtils.toBean(taskService.getTaskLogPage(projectId, request, getLoginUserId()),
                RpglemaAnalysisTaskLogRespVO.class)));
    }

    @GetMapping("/{taskId}/file-structures")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') && @ss.hasPermission('rpglema:source:query')")
    public CommonResult<cn.fleet.app.rpglema.service.analysis.RpglemaFileStructureQueryService.Result> structures(
            @PathVariable("projectId") Long projectId, @PathVariable("taskId") Long taskId) {
        return success(structures.query(projectId, taskId, getLoginUserId()));
    }

    @PostMapping("/{taskId}/rerun")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:run')")
    public CommonResult<Long> rerun(@PathVariable("projectId") Long projectId,
                                     @PathVariable("taskId") Long taskId) {
        return success(taskService.rerunTask(projectId, taskId, getLoginUserId()));
    }
}
