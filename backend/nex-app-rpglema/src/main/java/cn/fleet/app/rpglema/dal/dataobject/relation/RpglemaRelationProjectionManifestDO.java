package cn.fleet.app.rpglema.dal.dataobject.relation;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_relation_projection_manifest")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaRelationProjectionManifestDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private String projectionVersion;
    private String projectionStatus;
    private Integer copyRelationCount;
    private Integer callRelationCount;
    private Integer fileAccessRelationCount;
    private Integer dbFileRelationCount;
    private Integer totalRelationCount;
    private String relationDigest;
}
