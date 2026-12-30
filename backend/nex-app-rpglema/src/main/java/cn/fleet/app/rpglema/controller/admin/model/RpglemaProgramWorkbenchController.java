package cn.fleet.app.rpglema.controller.admin.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.*;
import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceContentRespVO;
import cn.fleet.app.rpglema.service.model.RpglemaProgramWorkbenchService;
import cn.fleet.framework.common.pojo.CommonResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController @Validated
@RequestMapping("/rpglema/projects/{projectId}/models/programs/{programId}/workbench")
public class RpglemaProgramWorkbenchController {
    @Resource private RpglemaProgramWorkbenchService service;
    @GetMapping("/structure")
    @PreAuthorize("@ss.hasPermission('rpglema:model:query')")
    public CommonResult<RpglemaProgramWorkbenchRespVO> structure(@PathVariable("projectId") Long project,
            @PathVariable("programId") Long program, @Valid RpglemaProgramWorkbenchReqVO req) {
        req.setKind("STRUCTURE"); return success(service.page(project, program, req, getLoginUserId()));
    }
    @GetMapping("/dependencies")
    @PreAuthorize("@ss.hasPermission('rpglema:model:query') && @ss.hasPermission('rpglema:relation:query')")
    public CommonResult<RpglemaProgramWorkbenchRespVO> dependencies(@PathVariable("projectId") Long project,
            @PathVariable("programId") Long program, @Valid RpglemaProgramWorkbenchReqVO req) {
        return success(service.page(project, program, req, getLoginUserId()));
    }
    @GetMapping("/parameters")
    @PreAuthorize("@ss.hasPermission('rpglema:model:query')")
    public CommonResult<RpglemaProgramWorkbenchRespVO> parameters(@PathVariable("projectId") Long project,
            @PathVariable("programId") Long program, @Valid RpglemaProgramWorkbenchReqVO req) {
        req.setKind("PARAMETERS"); return success(service.page(project, program, req, getLoginUserId()));
    }
    @GetMapping("/source")
    @PreAuthorize("@ss.hasPermission('rpglema:model:query') && @ss.hasPermission('rpglema:source:query')")
    public CommonResult<RpglemaSourceContentRespVO> source(@PathVariable("projectId") Long project,
            @PathVariable("programId") Long program, @RequestParam("taskId") @Positive Long task,
            @RequestParam("sourceFileId") @Positive Long source, @RequestParam(value="line", defaultValue="1") @Positive Integer line,
            @RequestParam(value="endLine", defaultValue="500") @Positive Integer end) {
        return success(service.content(project, program, task, source, line, end, getLoginUserId()));
    }
}
