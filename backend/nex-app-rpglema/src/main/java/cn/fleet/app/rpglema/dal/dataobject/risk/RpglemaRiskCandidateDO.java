package cn.fleet.app.rpglema.dal.dataobject.risk;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_risk_candidate")
@Data @EqualsAndHashCode(callSuper = true)
public class RpglemaRiskCandidateDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId; private Long taskId; private Long sourceFileId; private Long ownerProgramId;
    private Integer riskOrdinal; private String riskNo; private String riskCategory; private String riskLevel;
    private String riskTitle; private String riskDescription; private String impact; private String suggestion;
    private String evidenceType; private Long evidenceId; private Integer sourceLine; private String statementText;
    private String confidence;
}
