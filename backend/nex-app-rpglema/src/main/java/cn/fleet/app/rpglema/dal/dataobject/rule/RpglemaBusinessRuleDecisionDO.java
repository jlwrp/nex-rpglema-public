package cn.fleet.app.rpglema.dal.dataobject.rule;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@TableName("rpglema_business_rule_decision")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaBusinessRuleDecisionDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private Long candidateId;
    private String decisionStatus;
    private String manualTitle;
    private String manualSummary;
    private String manualRemark;
    private Long decidedBy;
    private LocalDateTime decidedTime;
}
