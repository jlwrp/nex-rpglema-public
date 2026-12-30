package cn.fleet.app.rpglema.controller.admin.rule.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpglemaBusinessRuleDecisionReqVO {
    @NotBlank private String decisionStatus;
    @Size(max = 255) private String manualTitle;
    @Size(max = 1000) private String manualSummary;
    @Size(max = 1000) private String manualRemark;
}
