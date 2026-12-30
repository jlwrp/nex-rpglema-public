package cn.fleet.app.rpglema.dal.dataobject.model;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_program_model")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaProgramModelDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private Long sourceFileId;
    private Long uploadBatchId;
    private Long parseResultId;
    private String modelRole; private String analysisScope; private String sourceRelativePath; private String modelEvidence;
    private String parserVersion;
    private String sourceChecksum;
    private String programName;
    private String programType;
    private Integer lineCount;
    private Integer procedureCount;
    private Integer copyReferenceCount;
    private Integer outboundCallCount;
    private Integer fileAccessCount;
    private Integer sqlAccessCount;
    private String sourceParseStatus;
    private String projectionStatus;
    private String analysisSource;
    private String diagnosticCode;
    private Boolean inferredEntryFlag;
    private Boolean manualEntryFlag;
}
