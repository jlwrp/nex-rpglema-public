package cn.fleet.app.rpglema.controller.admin.planning;

import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaPlanningGenerateReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaPlanningPageReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaPlanningSnapshotRespVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaMigrationUpdateReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaObjectTagSaveReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaObjectTagRespVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaPlanningConfirmReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaRoadmapItemUpdateReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaRoadmapStageUpdateReqVO;
import cn.fleet.app.rpglema.controller.admin.planning.vo.RpglemaTestUpdateReqVO;
import cn.fleet.app.rpglema.service.planning.RpglemaObjectTagService;
import cn.fleet.app.rpglema.service.planning.RpglemaPlanningGenerationOutcome;
import cn.fleet.app.rpglema.service.planning.RpglemaPlanningGenerationService;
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
@RequestMapping("/rpglema/projects/{projectId}/planning")
@Validated
public class RpglemaPlanningController {
    @Resource private RpglemaPlanningGenerationService service;
    @Resource private RpglemaObjectTagService tagService;

    @PostMapping("/generate")
    @PreAuthorize("@ss.hasPermission('rpglema:migration:manage') and @ss.hasPermission('rpglema:test:manage') and @ss.hasPermission('rpglema:roadmap:manage')")
    public CommonResult<RpglemaPlanningGenerationOutcome> generate(@PathVariable("projectId") Long projectId,
            @Valid @RequestBody RpglemaPlanningGenerateReqVO request) {
        return success(service.generate(projectId, request.getTaskId(), getLoginUserId(), request.getBasePackage()));
    }

    @GetMapping("/snapshot")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:migration:query') and @ss.hasPermission('rpglema:test:query') and @ss.hasPermission('rpglema:roadmap:query')")
    public CommonResult<RpglemaPlanningSnapshotRespVO> snapshot(@PathVariable("projectId") Long projectId,
            @RequestParam("taskId") Long taskId) {
        return success(RpglemaPlanningSnapshotRespVO.of(taskId,
                java.util.List.of(),
                java.util.List.of(),
                service.getStages(projectId, taskId, getLoginUserId()),
                java.util.List.of()));
    }

    @GetMapping("/migrations/page")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:migration:query')")
    public CommonResult<PageResult<RpglemaPlanningSnapshotRespVO.Migration>> migrationPage(
            @PathVariable("projectId") Long projectId, @Valid RpglemaPlanningPageReqVO request) {
        return success(service.pageMigrations(projectId, request, getLoginUserId()));
    }

    @GetMapping("/migrations/{id}")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:migration:query')")
    public CommonResult<RpglemaPlanningSnapshotRespVO.Migration> migrationDetail(
            @PathVariable("projectId") Long projectId, @PathVariable("id") Long id,
            @RequestParam("taskId") Long taskId) {
        return success(service.migrationDetail(projectId, taskId, id, getLoginUserId()));
    }

    @GetMapping("/tests/page")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:test:query')")
    public CommonResult<PageResult<RpglemaPlanningSnapshotRespVO.TestCase>> testPage(
            @PathVariable("projectId") Long projectId, @Valid RpglemaPlanningPageReqVO request) {
        return success(service.pageTests(projectId, request, getLoginUserId()));
    }

    @GetMapping("/tests/{id}")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:test:query')")
    public CommonResult<RpglemaPlanningSnapshotRespVO.TestCase> testDetail(
            @PathVariable("projectId") Long projectId, @PathVariable("id") Long id,
            @RequestParam("taskId") Long taskId) {
        return success(service.testDetail(projectId, taskId, id, getLoginUserId()));
    }

    @GetMapping("/items/page")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:roadmap:query')")
    public CommonResult<PageResult<RpglemaPlanningSnapshotRespVO.Item>> itemPage(
            @PathVariable("projectId") Long projectId, @Valid RpglemaPlanningPageReqVO request) {
        return success(service.pageItems(projectId, request, getLoginUserId()));
    }

    @GetMapping("/tags")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:tag:query')")
    public CommonResult<PageResult<RpglemaObjectTagRespVO>> tags(@PathVariable("projectId") Long projectId,
            @Valid RpglemaPlanningPageReqVO request) {
        return success(tagService.page(projectId, request, getLoginUserId()));
    }

    @PostMapping("/tags") @PreAuthorize("@ss.hasPermission('rpglema:tag:manage')")
    public CommonResult<Long> createTag(@PathVariable("projectId") Long projectId,
            @Valid @RequestBody RpglemaObjectTagSaveReqVO request) {
        return success(tagService.create(projectId, request, getLoginUserId()));
    }

    @PutMapping("/tags/{tagId}") @PreAuthorize("@ss.hasPermission('rpglema:tag:manage')")
    public CommonResult<Boolean> updateTag(@PathVariable("projectId") Long projectId, @PathVariable("tagId") Long tagId,
            @Valid @RequestBody RpglemaObjectTagSaveReqVO request) {
        tagService.update(projectId, tagId, request, getLoginUserId()); return success(true);
    }

    @DeleteMapping("/tags/{tagId}") @PreAuthorize("@ss.hasPermission('rpglema:tag:manage')")
    public CommonResult<Boolean> deleteTag(@PathVariable("projectId") Long projectId, @PathVariable("tagId") Long tagId) {
        tagService.delete(projectId, tagId, getLoginUserId()); return success(true);
    }

    @PutMapping("/migrations/{id}/confirmation") @PreAuthorize("@ss.hasPermission('rpglema:migration:manage')")
    public CommonResult<Boolean> confirmMigration(@PathVariable("projectId") Long projectId, @PathVariable("id") Long id,
            @Valid @RequestBody RpglemaPlanningConfirmReqVO request) {
        service.confirmMigration(projectId, id, request, getLoginUserId()); return success(true);
    }

    @PutMapping("/migrations/{id}") @PreAuthorize("@ss.hasPermission('rpglema:migration:manage')")
    public CommonResult<Boolean> updateMigration(@PathVariable("projectId") Long projectId, @PathVariable("id") Long id,
            @Valid @RequestBody RpglemaMigrationUpdateReqVO request) {
        service.updateMigration(projectId, id, request, getLoginUserId()); return success(true);
    }

    @PutMapping("/tests/{id}/confirmation") @PreAuthorize("@ss.hasPermission('rpglema:test:manage')")
    public CommonResult<Boolean> confirmTest(@PathVariable("projectId") Long projectId, @PathVariable("id") Long id,
            @Valid @RequestBody RpglemaPlanningConfirmReqVO request) {
        service.confirmTest(projectId, id, request, getLoginUserId()); return success(true);
    }

    @PutMapping("/tests/{id}") @PreAuthorize("@ss.hasPermission('rpglema:test:manage')")
    public CommonResult<Boolean> updateTest(@PathVariable("projectId") Long projectId, @PathVariable("id") Long id,
            @Valid @RequestBody RpglemaTestUpdateReqVO request) {
        service.updateTest(projectId, id, request, getLoginUserId()); return success(true);
    }

    @PutMapping("/stages/{id}") @PreAuthorize("@ss.hasPermission('rpglema:roadmap:manage')")
    public CommonResult<Boolean> updateStage(@PathVariable("projectId") Long projectId, @PathVariable("id") Long id,
            @Valid @RequestBody RpglemaRoadmapStageUpdateReqVO request) {
        service.updateStage(projectId, id, request, getLoginUserId()); return success(true);
    }

    @PutMapping("/items/{id}") @PreAuthorize("@ss.hasPermission('rpglema:roadmap:manage')")
    public CommonResult<Boolean> updateItem(@PathVariable("projectId") Long projectId, @PathVariable("id") Long id,
            @Valid @RequestBody RpglemaRoadmapItemUpdateReqVO request) {
        service.updateItem(projectId, id, request, getLoginUserId()); return success(true);
    }
}
