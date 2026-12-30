package cn.fleet.app.rpglema.controller.admin.model.vo;

import lombok.Data;

@Data
public class RpglemaDbFieldModelRespVO {
    private java.util.List<String> columnHeadings;
    private String columnHeading;
    private String sourceComment;
    private String descriptionStatus;
    private java.util.List<cn.fleet.app.rpglema.service.analysis.RpglemaLightParseResult.DescriptionEvidence> descriptionEvidence;
    private String effectiveNote;
    private String inheritanceStatus;
    private java.util.Map<String, String> metadataSources = new java.util.LinkedHashMap<>();
    private Long inheritedDbFileId;
    private String inheritedObjectName;
    private String inheritedFieldName;
    private String inheritedRecordFormat;
    private Integer inheritedSourceLine;
    private java.util.List<cn.fleet.app.rpglema.service.analysis.RpglemaLightParseResult.DescriptionEvidence> inheritedEvidence;
    private cn.fleet.app.rpglema.service.analysis.RpglemaLightParseResult.LfFieldOrigin fieldOrigin;
    private boolean canMaintainNote;
    private boolean noteOverridden;
    private int noteRevision;
    private java.time.LocalDateTime noteUpdatedAt;
    private Long id;
    private Long projectId;
    private Long taskId;
    private Long sourceFileId;
    private Long parseResultId;
    private Long dbFileId;
    private String keyDirection;
    private Integer keyOrdinal;
    private String parserVersion;
    private String sourceChecksum;
    private String fieldName;
    private Integer fieldLength;
    private Integer fieldScale;
    private Boolean keyFlag;
    private Integer ordinalPosition;
    private Integer sourceLine;
    private String analysisSource;
    private String dataType;
    private String fieldText;
    private String recordFormat;
}
