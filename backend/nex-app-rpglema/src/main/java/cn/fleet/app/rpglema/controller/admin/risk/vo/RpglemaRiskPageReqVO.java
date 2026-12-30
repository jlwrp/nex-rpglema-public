package cn.fleet.app.rpglema.controller.admin.risk.vo;

import cn.fleet.framework.common.pojo.PageParam;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaRiskPageReqVO extends PageParam {
    @NotNull private Long taskId;
    private String riskCategory; private String riskLevel; private String decisionStatus; private String keyword;
}
