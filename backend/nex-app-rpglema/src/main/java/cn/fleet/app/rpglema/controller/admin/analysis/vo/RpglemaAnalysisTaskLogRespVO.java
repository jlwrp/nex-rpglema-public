package cn.fleet.app.rpglema.controller.admin.analysis.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RpglemaAnalysisTaskLogRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private Long id;
    private Long projectId;
    private Long taskId;
    private Long sourceFileId;
    private String logLevel;
    private String stage;
    private String message;
    private String detail;
    private Integer lineNo;
    private LocalDateTime createTime;
}
