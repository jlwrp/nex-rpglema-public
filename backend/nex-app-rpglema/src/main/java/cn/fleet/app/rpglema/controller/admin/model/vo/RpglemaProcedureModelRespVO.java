package cn.fleet.app.rpglema.controller.admin.model.vo;

import lombok.Data;

@Data
public class RpglemaProcedureModelRespVO {
    private Long id;
    private Long projectId;
    private Long taskId;
    private Long sourceFileId;
    private Long parseResultId;
    private Long programId;
    private String parserVersion;
    private String sourceChecksum;
    private String procedureName;
    private Integer startLine;
    private Integer endLine;
    private String analysisSource;
}
