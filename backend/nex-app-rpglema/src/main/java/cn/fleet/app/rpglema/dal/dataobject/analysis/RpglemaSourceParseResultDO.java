package cn.fleet.app.rpglema.dal.dataobject.analysis;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_source_parse_result")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaSourceParseResultDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private Long sourceFileId;
    private Long uploadBatchId;
    private String parserVersion;
    private String parseStatus;
    private String objectName;
    private String objectType;
    private String sourceChecksum;
    private Integer factCount;
    private Integer diagnosticCount;
    private String resultJson;
    private String errorMessage;
    private String resultDigest;
}
