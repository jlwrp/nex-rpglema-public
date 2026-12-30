package cn.fleet.app.rpglema.controller.admin.report.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpglemaReportGenerateReqVO {
    private Long taskId;
    @NotBlank @Size(max = 128)
    private String reportName;
    @NotBlank
    private String reportType;
}
