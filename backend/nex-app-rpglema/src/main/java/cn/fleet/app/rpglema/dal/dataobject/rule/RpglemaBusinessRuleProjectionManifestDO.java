package cn.fleet.app.rpglema.dal.dataobject.rule;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_business_rule_projection_manifest")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaBusinessRuleProjectionManifestDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private String projectionVersion;
    private String projectionStatus;
    private Long lineageManifestId;
    private String lineageDigest;
    private Integer candidateCount;
    private String ruleDigest;
}
