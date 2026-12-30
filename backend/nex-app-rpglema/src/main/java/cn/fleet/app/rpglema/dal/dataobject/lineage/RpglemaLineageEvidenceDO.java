package cn.fleet.app.rpglema.dal.dataobject.lineage;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_lineage_evidence")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaLineageEvidenceDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId; private Long taskId; private Long sourceFileId; private Long uploadBatchId;
    private Long parseResultId; private Long semanticSnapshotId; private String semanticVersion;
    private String sourceChecksum; private Integer factOrdinal; private Long ownerProgramId;
    private Long ownerProcedureId; private String relationType; private String edgeRole;
    private Boolean traversableFlag; private String sourceKind; private String sourceName;
    private String targetKind; private String targetName; private Long resolvedDbFileId;
    private Long resolvedDbFieldId; private String resolutionStatus; private Integer candidateCount;
    private String expressionText; private Integer startLine; private Integer endLine;
    private String statementText; private String evidenceSource; private String certainty;
}
