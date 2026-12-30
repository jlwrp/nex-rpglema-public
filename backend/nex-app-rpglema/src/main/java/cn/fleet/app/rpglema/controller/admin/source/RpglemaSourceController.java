package cn.fleet.app.rpglema.controller.admin.source;

import cn.fleet.app.rpglema.controller.admin.source.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaUploadBatchDO;
import cn.fleet.app.rpglema.service.source.RpglemaSourceService;
import cn.fleet.framework.common.pojo.CommonResult;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.common.util.object.BeanUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - RPGLE-MA 源码")
@RestController
@RequestMapping("/rpglema/projects/{projectId}/sources")
@Validated
public class RpglemaSourceController {

    @Resource
    private RpglemaSourceService sourceService;

    @PostMapping("/upload-zip")
    @Operation(summary = "上传 ZIP 源码包")
    @PreAuthorize("@ss.hasPermission('rpglema:source:upload')")
    public CommonResult<RpglemaUploadBatchRespVO> uploadZip(@PathVariable("projectId") Long projectId,
                                                             @RequestParam("file") MultipartFile file) {
        return success(BeanUtils.toBean(sourceService.uploadZip(projectId, file, getLoginUserId()),
                RpglemaUploadBatchRespVO.class));
    }

    @PostMapping("/upload-directory")
    @Operation(summary = "上传浏览器目录源码")
    @PreAuthorize("@ss.hasPermission('rpglema:source:upload')")
    public CommonResult<RpglemaUploadBatchRespVO> uploadDirectory(@PathVariable("projectId") Long projectId,
                                                                   @RequestParam("files") MultipartFile[] files,
                                                                   @RequestParam("relativePaths") String[] paths) {
        return success(BeanUtils.toBean(sourceService.uploadDirectory(projectId, files, paths, getLoginUserId()),
                RpglemaUploadBatchRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "分页查询源码文件")
    @PreAuthorize("@ss.hasPermission('rpglema:source:query')")
    public CommonResult<PageResult<RpglemaSourceFileRespVO>> getSourceFilePage(
            @PathVariable("projectId") Long projectId, @Valid RpglemaSourceFilePageReqVO request) {
        request.setProjectId(projectId);
        return success(BeanUtils.toBean(sourceService.getSourceFilePage(request, getLoginUserId()),
                RpglemaSourceFileRespVO.class));
    }

    @GetMapping("/tree")
    @Operation(summary = "查询源码目录树")
    @PreAuthorize("@ss.hasPermission('rpglema:source:query')")
    public CommonResult<List<RpglemaSourceTreeNodeRespVO>> getSourceTree(
            @PathVariable("projectId") Long projectId) {
        return success(sourceService.getSourceTree(projectId, getLoginUserId()));
    }

    @GetMapping("/batches")
    @Operation(summary = "查询上传批次")
    @PreAuthorize("@ss.hasPermission('rpglema:source:query')")
    public CommonResult<List<RpglemaUploadBatchRespVO>> getUploadBatches(
            @PathVariable("projectId") Long projectId) {
        return success(BeanUtils.toBean(sourceService.getUploadBatches(projectId, getLoginUserId()),
                RpglemaUploadBatchRespVO.class));
    }

    @GetMapping("/{sourceFileId}")
    @Operation(summary = "查询源码文件详情")
    @PreAuthorize("@ss.hasPermission('rpglema:source:query')")
    public CommonResult<RpglemaSourceFileRespVO> getSourceFile(@PathVariable("projectId") Long projectId,
                                                                @PathVariable("sourceFileId") Long sourceFileId) {
        RpglemaSourceFileDO source = sourceService.getSourceFile(projectId, sourceFileId, getLoginUserId());
        return success(BeanUtils.toBean(source, RpglemaSourceFileRespVO.class));
    }

    @GetMapping("/{sourceFileId}/content")
    @Operation(summary = "分段读取源码内容")
    @PreAuthorize("@ss.hasPermission('rpglema:source:query')")
    public CommonResult<RpglemaSourceContentRespVO> getSourceContent(
            @PathVariable("projectId") Long projectId,
            @PathVariable("sourceFileId") Long sourceFileId,
            @RequestParam(value = "line", required = false) Integer line,
            @RequestParam(value = "endLine", required = false) Integer endLine) {
        return success(sourceService.getSourceContent(projectId, sourceFileId, line, endLine, getLoginUserId()));
    }

    @PutMapping("/{sourceFileId}")
    @Operation(summary = "人工修正源码文件元数据")
    @PreAuthorize("@ss.hasPermission('rpglema:source:update')")
    public CommonResult<Boolean> updateSourceFile(@PathVariable("projectId") Long projectId,
                                                   @PathVariable("sourceFileId") Long sourceFileId,
                                                   @Valid @RequestBody RpglemaSourceFileUpdateReqVO request) {
        sourceService.updateSourceFile(projectId, sourceFileId, request, getLoginUserId());
        return success(true);
    }

}
