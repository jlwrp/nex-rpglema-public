package cn.fleet.app.rpglema.dal.dataobject.relation;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_call_relation")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaCallRelationDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId; private Long taskId; private Long sourceFileId; private Long uploadBatchId;
    private Long parseResultId; private String parserVersion; private String sourceChecksum;
    private Integer factOrdinal; private Long callerProgramId; private Long callerProcedureId;
    private String callName; private String callType; private Integer sourceLine;
    private String callCategory;
    private String externalName; private String externalBinding;
    private Integer prototypeLine; private String prototypeSourcePath;
    private String resolutionStatus; private Integer candidateCount; private String targetKind;
    private Long targetProgramId; private Long targetProcedureId; private Long targetSourceFileId;
    private Long targetParseResultId; private String targetSourceChecksum; private String analysisSource;
}
