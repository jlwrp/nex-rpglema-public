package cn.fleet.app.rpglema.dal.dataobject.semantic;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_semantic_snapshot")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaSemanticSnapshotDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private Long sourceFileId;
    private Long uploadBatchId;
    private Long parseResultId;
    private String semanticVersion;
    private String sourceChecksum;
    private String objectName;
    private String objectType;
    private String extractionStatus;
    private Integer factCount;
    private Integer diagnosticCount;
    private String semanticDigest;
    private String resultJson;
    private String errorCode;
}
