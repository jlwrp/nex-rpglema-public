package cn.fleet.app.rpglema.controller.admin.rule.vo;

import cn.fleet.framework.common.pojo.PageParam;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaBusinessRulePageReqVO extends PageParam {
    @NotNull @Positive private Long taskId;
    @Positive private Long ownerProgramId;
    private String ruleType;
    private String certainty;
    private String decisionStatus;
    private String keyword;
}
