package cn.fleet.app.rpglema.controller.admin.relation;

import cn.fleet.app.rpglema.controller.admin.relation.vo.*;
import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceContentRespVO;
import cn.fleet.app.rpglema.service.relation.RpglemaDependencyService;
import cn.fleet.framework.common.pojo.CommonResult;
import cn.fleet.framework.common.pojo.PageResult;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/rpglema/projects/{projectId}/dependencies")
@Validated
@PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:relation:query') and @ss.hasPermission('rpglema:model:query')")
public class RpglemaDependencyController {
    @Resource private RpglemaDependencyService service;

    @GetMapping("/objects")
    public CommonResult<PageResult<RpglemaDependencyResultRespVO.Node>> objects(
            @PathVariable("projectId") Long projectId, @RequestParam("taskId") Long taskId,
            @RequestParam("type") @Pattern(regexp = "PROGRAM|COPY|DB_FILE") String type,
            @RequestParam(value = "keyword", defaultValue = "") @Size(max = 255) String keyword,
            @RequestParam(value = "pageNo", defaultValue = "1") @Min(1) @Max(100000) int pageNo) {
        return success(service.objects(projectId, taskId, type, keyword, pageNo, getLoginUserId()));
    }

    @GetMapping
    public CommonResult<RpglemaDependencyResultRespVO> query(@PathVariable("projectId") Long projectId,
            @Valid RpglemaDependencyReqVO request) {
        return success(service.query(projectId, request, getLoginUserId()));
    }

    @GetMapping("/source")
    @PreAuthorize("@ss.hasPermission('rpglema:analysis:query') and @ss.hasPermission('rpglema:relation:query') and @ss.hasPermission('rpglema:model:query') and @ss.hasPermission('rpglema:source:query')")
    public CommonResult<RpglemaSourceContentRespVO> source(@PathVariable("projectId") Long projectId,
            @RequestParam("taskId") Long taskId, @RequestParam("sourceFileId") Long sourceFileId,
            @RequestParam(value = "line", defaultValue = "1") @Min(1) int line) {
        return success(service.source(projectId, taskId, sourceFileId, line, getLoginUserId()));
    }
}
