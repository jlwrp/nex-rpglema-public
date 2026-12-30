package cn.fleet.app.rpglema.controller.admin.rule.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RpglemaBusinessRuleRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private Long id; private Long taskId; private Long sourceFileId; private Long ownerProgramId;
    private Long ownerProcedureId; private Integer ruleOrdinal; private String ruleNo;
    private String ruleType; private String ruleTitle; private String ruleSummary;
    private String relatedFields; private String relatedObjects; private Integer startLine;
    private Integer endLine; private String certainty; private String decisionStatus;
    private String manualTitle; private String manualSummary; private String manualRemark;
    private Long decidedBy; private LocalDateTime decidedTime;
}
