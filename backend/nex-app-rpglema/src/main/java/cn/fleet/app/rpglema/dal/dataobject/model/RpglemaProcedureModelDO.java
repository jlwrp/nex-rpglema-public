package cn.fleet.app.rpglema.dal.dataobject.model;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_procedure_model")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaProcedureModelDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private Long sourceFileId;
    private Long uploadBatchId;
    private Long parseResultId;
    private Long programId;
    private String parserVersion;
    private String sourceChecksum;
    private Boolean exported;
    private String procedureName;
    private Integer startLine;
    private Integer endLine;
    private String analysisSource;
}
