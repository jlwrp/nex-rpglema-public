package cn.fleet.app.rpglema.controller.admin.relation.vo;
import lombok.Data;
import java.time.LocalDateTime;
@Data
public class RpglemaCallRelationRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private Long id; private Long projectId; private Long taskId; private Long sourceFileId;
    private Long uploadBatchId; private Long parseResultId; private String parserVersion;
    private String sourceChecksum; private Integer factOrdinal; private Long callerProgramId;
    private Long callerProcedureId; private String callName; private String callType; private Integer sourceLine;
    private String resolutionStatus; private Integer candidateCount; private String targetKind;
    private String callCategory;
    private String externalName; private String externalBinding;
    private Integer prototypeLine; private String prototypeSourcePath;
    private Long targetProgramId; private Long targetProcedureId; private Long targetSourceFileId;
    private Long targetParseResultId; private String targetSourceChecksum; private String analysisSource;
    private LocalDateTime createTime;
}
