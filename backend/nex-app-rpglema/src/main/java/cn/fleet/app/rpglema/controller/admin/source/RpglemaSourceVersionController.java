package cn.fleet.app.rpglema.controller.admin.source;

import cn.fleet.app.rpglema.service.source.*;
import cn.fleet.app.rpglema.dal.dataobject.source.*;
import cn.fleet.framework.common.pojo.CommonResult;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.List;
import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@RestController
@RequestMapping("/rpglema/projects/{projectId}/source-versions")
public class RpglemaSourceVersionController {
    @Resource private RpglemaSourceVersionService versions;
    @Resource private RpglemaSourceImportJobService jobs;

    @GetMapping("/jobs")
    @PreAuthorize("@ss.hasPermission('rpglema:source:query')")
    public CommonResult<List<RpglemaSourceImportJobDO>> jobs(@PathVariable("projectId") Long projectId) {
        return success(jobs.list(projectId,getLoginUserId()));
    }
    @PostMapping("/jobs")
    @PreAuthorize("@ss.hasPermission('rpglema:source:upload')")
    public CommonResult<Long> createJob(@PathVariable("projectId") Long projectId,
            @RequestParam(value="name",required=false) String name,@RequestParam("mode") RpglemaSourceVersionDiff.Mode mode) {
        return success(jobs.create(projectId,name,mode,getLoginUserId()));
    }

    @GetMapping
    @PreAuthorize("@ss.hasPermission('rpglema:source:query')")
    public CommonResult<List<RpglemaSourceVersionDO>> list(@PathVariable("projectId") Long projectId) {
        var rows=versions.list(projectId,getLoginUserId());
        rows.forEach(row->row.setManifestJson(null));return success(rows);
    }
    @PostMapping("/import")
    @PreAuthorize("@ss.hasPermission('rpglema:source:upload')")
    public CommonResult<Long> ingest(@PathVariable("projectId") Long projectId,
            @RequestParam(value="name",required=false) String name,@RequestParam("mode") RpglemaSourceVersionDiff.Mode mode,
            @RequestParam("jobId") Long jobId,
            @RequestParam(value="archive",required=false) MultipartFile archive,
            @RequestParam(value="files",required=false) MultipartFile[] incoming,
            @RequestParam(value="relativePaths",required=false) String[] paths) {
        Long userId=getLoginUserId();jobs.begin(projectId,jobId,name,mode,userId);
        Long versionId;
        try { versionId=versions.importDraft(projectId,name,mode,archive,incoming,paths,userId); }
        catch (RuntimeException error) { jobs.finish(projectId,jobId,null,false,userId);throw error; }
        jobs.finish(projectId,jobId,versionId,true,userId);return success(versionId);
    }
    @PostMapping("/{versionId}/publish")
    @PreAuthorize("@ss.hasPermission('rpglema:source:upload')")
    public CommonResult<Boolean> publish(@PathVariable("projectId") Long projectId,@PathVariable("versionId") Long versionId) {
        versions.publish(projectId,versionId,getLoginUserId());return success(true);
    }

    @PostMapping("/metadata/{fileId}")
    @PreAuthorize("@ss.hasPermission('rpglema:source:update')")
    public CommonResult<Long> metadata(@PathVariable("projectId") Long projectId,@PathVariable("fileId") Long fileId,
            @jakarta.validation.Valid @RequestBody cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceFileUpdateReqVO request) {
        return success(versions.prepareMetadata(projectId,fileId,request,getLoginUserId()));
    }
}
