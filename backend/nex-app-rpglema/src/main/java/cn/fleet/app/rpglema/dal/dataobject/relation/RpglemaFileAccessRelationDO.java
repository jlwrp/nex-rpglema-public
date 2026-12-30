package cn.fleet.app.rpglema.dal.dataobject.relation;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_file_access_relation")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaFileAccessRelationDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId; private Long taskId; private Long sourceFileId; private Long uploadBatchId;
    private Long parseResultId; private String parserVersion; private String sourceChecksum;
    private Integer factOrdinal; private Long callerProgramId; private Long callerProcedureId;
    private String objectName; private String accessType; private String operation; private Integer sourceLine;
    private String resolutionStatus; private Integer candidateCount; private Long targetDbFileId;
    private Long targetSourceFileId; private Long targetParseResultId; private String targetSourceChecksum;
    private String analysisSource;
    private Boolean dynamicFlag;
    private String accessDialect;
    private String qualifiedObjectName;
    private String recordFormat;
}
