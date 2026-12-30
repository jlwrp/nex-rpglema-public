package cn.fleet.app.rpglema.dal.dataobject.model;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_db_file_model")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaDbFileModelDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private Long sourceFileId;
    private Long uploadBatchId;
    private Long parseResultId;
    private String lfAccessPathJson;
    private String parserVersion;
    private String sourceChecksum;
    private String objectName;
    private String objectType;
    private Integer fieldCount;
    private Integer keyFieldCount;
    private String sourceParseStatus;
    private String projectionStatus;
    private String analysisSource;
    private String diagnosticCode;
    private Boolean inferredKeyTableFlag;
    private Boolean manualKeyTableFlag;
}
