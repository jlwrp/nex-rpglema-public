package cn.fleet.app.rpglema.dal.dataobject.risk;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.time.LocalDateTime;

@TableName("rpglema_risk_decision")
@Data @EqualsAndHashCode(callSuper = true)
public class RpglemaRiskDecisionDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId; private Long taskId; private Long candidateId; private String decisionStatus;
    private String manualLevel; private String manualRemark; private Long handledBy; private LocalDateTime handledTime;
}
