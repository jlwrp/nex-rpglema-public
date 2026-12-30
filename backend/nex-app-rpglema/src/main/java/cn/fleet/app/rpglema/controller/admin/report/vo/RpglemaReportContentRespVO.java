package cn.fleet.app.rpglema.controller.admin.report.vo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class RpglemaReportContentRespVO {
    private Long reportId;
    private String format;
    private String content;
    private String digest;
    private LocalDateTime generatedTime;
}
