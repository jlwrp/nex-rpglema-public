package cn.fleet.app.rpglema.dal.dataobject.model;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_db_field_model")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaDbFieldModelDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private Long sourceFileId;
    private Long uploadBatchId;
    private Long parseResultId;
    private Long dbFileId;
    private String keyDirection;
    private Integer keyOrdinal;
    private String parserVersion;
    private String sourceChecksum;
    private String fieldName;
    private Integer fieldLength;
    private Integer fieldScale;
    private Boolean keyFlag;
    private Integer ordinalPosition;
    private Integer sourceLine;
    private String analysisSource;
    private String dataType;
    private String fieldText;
    private String recordFormat;
}
