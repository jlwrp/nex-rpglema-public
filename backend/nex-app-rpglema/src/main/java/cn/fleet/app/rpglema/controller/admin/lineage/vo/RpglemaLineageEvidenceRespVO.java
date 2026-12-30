package cn.fleet.app.rpglema.controller.admin.lineage.vo;
import lombok.Data;
@Data
public class RpglemaLineageEvidenceRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private Long id; private Long taskId; private Long sourceFileId; private Long semanticSnapshotId;
    private Integer factOrdinal; private Long ownerProgramId; private String ownerProgramName;
    private Long ownerProcedureId; private String relationType; private String edgeRole;
    private Boolean traversableFlag; private String sourceKind; private String sourceName;
    private String targetKind; private String targetName;
    private Long resolvedDbFileId; private String resolvedDbFileName;
    private Long resolvedDbFieldId; private String resolvedDbFieldName;
    private String resolutionStatus; private Integer candidateCount;
    private Integer startLine; private Integer endLine;
    private String operation; private String resolutionReasonCode; private String resolutionExplanation;
}
