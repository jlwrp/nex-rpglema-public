package cn.fleet.app.rpglema.controller.admin.risk.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpglemaRiskDecisionReqVO {
    @NotBlank private String decisionStatus;
    private String manualLevel;
    @Size(max = 1000) private String manualRemark;
}
