package cn.fleet.app.rpglema.dal.dataobject.risk;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;

@TableName("rpglema_risk_projection_manifest")
@Data @EqualsAndHashCode(callSuper = true)
public class RpglemaRiskProjectionManifestDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId; private Long taskId; private String projectionVersion; private String projectionStatus;
    private Long relationManifestId; private Long lineageManifestId; private Long ruleManifestId;
    private Integer riskCount; private BigDecimal riskScore; private String riskDigest;
}
