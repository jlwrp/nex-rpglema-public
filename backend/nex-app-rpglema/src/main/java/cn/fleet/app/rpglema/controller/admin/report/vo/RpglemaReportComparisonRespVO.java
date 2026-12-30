package cn.fleet.app.rpglema.controller.admin.report.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
@Schema(description = "报告与其原任务当前可比较内容的一致性；不改变历史报告")
public class RpglemaReportComparisonRespVO {
    private Long reportId;
    private Long taskId;
    @Schema(description = "MATCHED / CHANGED / UNKNOWN")
    private String state;
    @Schema(description = "比较范围或无法比较的原因")
    private String reason;
    private LocalDateTime checkedTime;
}
