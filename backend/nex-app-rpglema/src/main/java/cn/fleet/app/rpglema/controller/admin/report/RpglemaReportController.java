package cn.fleet.app.rpglema.controller.admin.report;

import cn.fleet.app.rpglema.controller.admin.report.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.report.RpglemaReportDO;
import cn.fleet.app.rpglema.service.report.RpglemaReportService;
import cn.fleet.framework.common.pojo.CommonResult;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.common.util.object.BeanUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static cn.fleet.framework.common.pojo.CommonResult.success;
import static cn.fleet.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - RPGLE-MA 报告")
@RestController
@RequestMapping("/rpglema/projects/{projectId}/reports")
@Validated
public class RpglemaReportController {
    @Resource private cn.fleet.app.rpglema.service.display.RpglemaReferenceNameService referenceNames;
    @Resource private RpglemaReportService reportService;

    @PostMapping
    @Operation(summary = "生成确定性分析报告")
    @PreAuthorize("@ss.hasPermission('rpglema:report:generate')")
    public CommonResult<Long> generate(@PathVariable("projectId") Long projectId,
                                       @Valid @RequestBody RpglemaReportGenerateReqVO request) {
        return success(reportService.generate(projectId, request, getLoginUserId()));
    }

    @GetMapping("/page")
    @Operation(summary = "分页查询报告")
    @PreAuthorize("@ss.hasPermission('rpglema:report:query')")
    public CommonResult<PageResult<RpglemaReportRespVO>> page(@PathVariable("projectId") Long projectId,
                                                              @Valid RpglemaReportPageReqVO request) {
        PageResult<RpglemaReportDO> page = reportService.getPage(projectId, request, getLoginUserId());
        return success(referenceNames.enrich(projectId, new PageResult<>(page.getList().stream().map(this::toResp).toList(), page.getTotal())));
    }

    @GetMapping("/{reportId}")
    @Operation(summary = "查询报告元数据")
    @PreAuthorize("@ss.hasPermission('rpglema:report:query')")
    public CommonResult<RpglemaReportRespVO> get(@PathVariable("projectId") Long projectId,
                                                 @PathVariable("reportId") Long reportId) {
        return success(referenceNames.enrich(projectId, toResp(reportService.get(projectId, reportId, getLoginUserId()))));
    }

    @GetMapping("/{reportId}/comparison")
    @Operation(summary = "只读比较报告与其原任务当前内容")
    @PreAuthorize("@ss.hasPermission('rpglema:report:query')")
    public CommonResult<RpglemaReportComparisonRespVO> comparison(@PathVariable("projectId") Long projectId,
                                                                  @PathVariable("reportId") Long reportId) {
        return success(reportService.compare(projectId, reportId, getLoginUserId()));
    }

    @GetMapping("/{reportId}/content")
    @Operation(summary = "读取已校验报告内容")
    @PreAuthorize("@ss.hasPermission('rpglema:report:query')")
    public CommonResult<RpglemaReportContentRespVO> content(@PathVariable("projectId") Long projectId,
                                                            @PathVariable("reportId") Long reportId,
                                                            @RequestParam("format") String format) {
        return success(reportService.getContent(projectId, reportId, format, getLoginUserId()));
    }

    @GetMapping("/{reportId}/download")
    @Operation(summary = "下载已校验报告")
    @PreAuthorize("@ss.hasPermission('rpglema:report:export')")
    public void download(@PathVariable("projectId") Long projectId,
                         @PathVariable("reportId") Long reportId,
                         @RequestParam("format") String format,
                         HttpServletResponse response) throws IOException {
        RpglemaReportService.DownloadFile file = reportService.getDownload(projectId, reportId, format,
                getLoginUserId());
        response.setContentType(file.contentType());
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''"
                + URLEncoder.encode(file.fileName(), StandardCharsets.UTF_8).replace("+", "%20"));
        response.getOutputStream().write(file.content());
    }

    private RpglemaReportRespVO toResp(RpglemaReportDO row) {
        RpglemaReportRespVO response = BeanUtils.toBean(row, RpglemaReportRespVO.class);
        response.setFormats(List.of("MARKDOWN", "HTML"));
        return response;
    }
}
