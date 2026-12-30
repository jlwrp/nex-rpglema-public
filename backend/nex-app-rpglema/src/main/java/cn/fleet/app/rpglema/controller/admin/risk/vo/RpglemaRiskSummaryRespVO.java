package cn.fleet.app.rpglema.controller.admin.risk.vo;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class RpglemaRiskSummaryRespVO {
    private Long taskId; private String taskStatus; private String state; private String projectionVersion;
    private Integer riskCount; private Integer criticalCount; private Integer highCount; private Integer mediumCount;
    private Integer lowCount; private Integer pendingCount; private Integer confirmedCount; private Integer ignoredCount;
    private Integer resolvedCount; private BigDecimal riskScore; private String riskDigest;
}
