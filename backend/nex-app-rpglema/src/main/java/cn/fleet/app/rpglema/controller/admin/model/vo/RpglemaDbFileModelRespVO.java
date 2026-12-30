package cn.fleet.app.rpglema.controller.admin.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RpglemaDbFileModelRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private String fileDescription;
    private String descriptionStatus;
    private java.util.List<cn.fleet.app.rpglema.service.analysis.RpglemaLightParseResult.DescriptionEvidence> recordDescriptions;
    private Long id;
    private Long projectId;
    private Long taskId;
    private Long sourceFileId;
    private Long uploadBatchId;
    private Long parseResultId;
    private String lfAccessPathJson;
    private String parserVersion;
    private String sourceChecksum;
    private String objectName;
    private String objectType;
    private Integer fieldCount;
    private Integer keyFieldCount;
    private String sourceParseStatus;
    private String projectionStatus;
    private String analysisSource;
    private String diagnosticCode;
    private Boolean inferredKeyTableFlag;
    private Boolean manualKeyTableFlag;
    private LocalDateTime createTime;
}
