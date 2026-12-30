package cn.fleet.app.rpglema.controller.admin.rule.vo;

import lombok.Data;

@Data
public class RpglemaBusinessRuleSummaryRespVO {
    private Long taskId;
    private String taskStatus;
    private String state;
    private String projectionVersion;
    private Integer candidateCount;
    private Integer pendingCount;
    private Integer confirmedCount;
    private Integer rejectedCount;
    private String ruleDigest;
}
