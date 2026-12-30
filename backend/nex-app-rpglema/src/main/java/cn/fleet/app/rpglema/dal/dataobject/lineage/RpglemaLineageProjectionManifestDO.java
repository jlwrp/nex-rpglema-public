package cn.fleet.app.rpglema.dal.dataobject.lineage;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_lineage_projection_manifest")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaLineageProjectionManifestDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private String projectionVersion;
    private String projectionStatus;
    private Integer semanticSnapshotCount;
    private Integer assignCount;
    private Integer computeCount;
    private Integer conditionCount;
    private Integer paramCount;
    private Integer outputCount;
    private Integer fieldUseCount;
    private Integer dataWriteCount;
    private Integer totalEvidenceCount;
    private String lineageDigest;
}
