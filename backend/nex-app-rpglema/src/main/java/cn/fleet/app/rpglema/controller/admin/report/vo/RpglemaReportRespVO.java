package cn.fleet.app.rpglema.controller.admin.report.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class RpglemaReportRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private Long id;
    private Long projectId;
    private Long taskId;
    private String reportNo;
    private String reportName;
    private String reportType;
    private String rendererVersion;
    private String reportStatus;
    private String projectCode;
    private String projectName;
    private Long generatedBy;
    private LocalDateTime generatedTime;
    private String relationProjectionVersion;
    private String relationDigest;
    private String inputDigest;
    private Long markdownBytes;
    private String markdownDigest;
    private Long htmlBytes;
    private String htmlDigest;
    private Integer renderedEvidenceRows;
    private List<String> formats;
}
