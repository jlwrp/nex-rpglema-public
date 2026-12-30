package cn.fleet.app.rpglema.controller.admin.relation.vo;
import lombok.Data;
import java.time.LocalDateTime;
@Data
public class RpglemaFileAccessRelationRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private Long id; private Long projectId; private Long taskId; private Long sourceFileId;
    private Long uploadBatchId; private Long parseResultId; private String parserVersion;
    private String sourceChecksum; private Integer factOrdinal; private Long callerProgramId;
    private Long callerProcedureId; private String objectName; private String accessType;
    private String operation; private Integer sourceLine; private String resolutionStatus;
    private Integer candidateCount; private Long targetDbFileId; private Long targetSourceFileId;
    private Long targetParseResultId; private String targetSourceChecksum; private String analysisSource;
    private LocalDateTime createTime;
    private Boolean dynamicFlag;
    private String accessDialect;
    private String qualifiedObjectName;
    private String recordFormat;
}
