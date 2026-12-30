package cn.fleet.app.rpglema.controller.admin.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.*;
import cn.fleet.app.rpglema.service.model.RpglemaModelQueryService;
import cn.fleet.framework.common.pojo.CommonResult;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.common.util.object.BeanUtils;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/rpglema/projects/{projectId}/models")
@Validated
public class RpglemaModelController {
    @Resource private cn.fleet.app.rpglema.service.display.RpglemaReferenceNameService referenceNames;
    @Resource private RpglemaModelQueryService modelService;
    @Resource private cn.fleet.app.rpglema.service.model.RpglemaLfDocumentationService lfDocumentation;
    @Resource private cn.fleet.app.rpglema.service.model.RpglemaDdsDocumentationService documentation;
    @Resource private cn.fleet.app.rpglema.service.model.RpglemaDbStructureService structureService;

    @GetMapping("/db-structure/page")
    @PreAuthorize("@ss.hasPermission('rpglema:model:query') && @ss.hasPermission('rpglema:relation:query')")
    public CommonResult<RpglemaDbStructurePageRespVO> getDbStructurePage(
            @PathVariable("projectId") Long projectId, @Valid RpglemaDbStructurePageReqVO request) {
        var page = structureService.page(projectId, request, getLoginUserId());
        documentation.files(page.getList());
        documentation.fields(page.getList().stream().flatMap(row -> row.getAccessKeys().stream()).toList());
        lfDocumentation.inherit(page.getList().stream().flatMap(row -> row.getAccessKeys().stream()).toList(), getLoginUserId());
        referenceNames.enrich(projectId, page.getList());
        referenceNames.enrich(projectId, page.getList().stream().flatMap(row -> row.getBaseRelations().stream()).toList());
        return success(page);
    }

    @GetMapping("/programs/page")
    @PreAuthorize("@ss.hasPermission('rpglema:model:query')")
    public CommonResult<PageResult<RpglemaProgramModelRespVO>> getProgramPage(
            @PathVariable("projectId") Long projectId, @Valid RpglemaProgramModelPageReqVO request) {
        return success(referenceNames.enrich(projectId, BeanUtils.toBean(modelService.getProgramPage(projectId, request, getLoginUserId()),
                RpglemaProgramModelRespVO.class)));
    }

    @GetMapping("/programs/{programId}")
    @PreAuthorize("@ss.hasPermission('rpglema:model:query')")
    public CommonResult<RpglemaProgramModelRespVO> getProgram(@PathVariable("projectId") Long projectId,
            @PathVariable("programId") Long programId,
            @RequestParam(value = "taskId", required = false) Long taskId) {
        return success(referenceNames.enrich(projectId, BeanUtils.toBean(modelService.getProgram(projectId, programId, taskId, getLoginUserId()),
                RpglemaProgramModelRespVO.class)));
    }

    @GetMapping("/programs/{programId}/procedures")
    @PreAuthorize("@ss.hasPermission('rpglema:model:query')")
    public CommonResult<List<RpglemaProcedureModelRespVO>> getProcedures(@PathVariable("projectId") Long projectId,
            @PathVariable("programId") Long programId,
            @RequestParam(value = "taskId", required = false) Long taskId) {
        return success(referenceNames.enrich(projectId, BeanUtils.toBean(modelService.getProcedures(projectId, programId, taskId, getLoginUserId()),
                RpglemaProcedureModelRespVO.class)));
    }

    @GetMapping("/db-files/page")
    @PreAuthorize("@ss.hasPermission('rpglema:model:query')")
    public CommonResult<PageResult<RpglemaDbFileModelRespVO>> getDbFilePage(
            @PathVariable("projectId") Long projectId, @Valid RpglemaDbFileModelPageReqVO request) {
        var page = BeanUtils.toBean(modelService.getDbFilePage(projectId, request, getLoginUserId()), RpglemaDbFileModelRespVO.class);
        documentation.files(page.getList());
        return success(referenceNames.enrich(projectId, page));
    }

    @GetMapping("/db-files/{dbFileId}")
    @PreAuthorize("@ss.hasPermission('rpglema:model:query')")
    public CommonResult<RpglemaDbFileModelRespVO> getDbFile(@PathVariable("projectId") Long projectId,
            @PathVariable("dbFileId") Long dbFileId,
            @RequestParam(value = "taskId", required = false) Long taskId) {
        var row = BeanUtils.toBean(modelService.getDbFile(projectId, dbFileId, taskId, getLoginUserId()), RpglemaDbFileModelRespVO.class);
        documentation.files(List.of(row));
        return success(referenceNames.enrich(projectId, row));
    }

    @GetMapping("/db-files/{dbFileId}/fields/page")
    @PreAuthorize("@ss.hasPermission('rpglema:model:query')")
    public CommonResult<PageResult<RpglemaDbFieldModelRespVO>> getDbFields(
            @PathVariable("projectId") Long projectId,
            @PathVariable("dbFileId") Long dbFileId, @Valid RpglemaDbFieldModelPageReqVO request) {
        var page = BeanUtils.toBean(modelService.getDbFieldPage(projectId, dbFileId, request, getLoginUserId()), RpglemaDbFieldModelRespVO.class);
        documentation.fields(page.getList());
        lfDocumentation.inherit(page.getList(), getLoginUserId());
        documentation.allowEditing(projectId, page.getList(), getLoginUserId());
        return success(referenceNames.enrich(projectId, page));
    }

    @PutMapping("/db-files/{dbFileId}/fields/{fieldId}/note")
    @PreAuthorize("@ss.hasPermission('rpglema:model:query') && @ss.hasPermission('rpglema:model:maintain')")
    public CommonResult<RpglemaDbFieldModelRespVO> saveFieldNote(@PathVariable("projectId") Long projectId,
            @PathVariable("dbFileId") Long dbFileId, @PathVariable("fieldId") Long fieldId,
            @Valid @RequestBody RpglemaFieldNoteSaveReqVO request) {
        var row = documentation.save(projectId, dbFileId, fieldId, request, getLoginUserId());
        lfDocumentation.inherit(List.of(row), getLoginUserId());
        return success(row);
    }
}
