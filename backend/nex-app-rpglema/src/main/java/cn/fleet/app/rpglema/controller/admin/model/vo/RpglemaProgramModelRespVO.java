package cn.fleet.app.rpglema.controller.admin.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RpglemaProgramModelRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private Long id;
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
    private LocalDateTime createTime;
}
