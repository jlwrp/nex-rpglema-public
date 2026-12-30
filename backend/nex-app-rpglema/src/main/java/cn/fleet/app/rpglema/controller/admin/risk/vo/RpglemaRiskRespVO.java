package cn.fleet.app.rpglema.controller.admin.risk.vo;

import lombok.Data;
import java.time.LocalDateTime;

@Data
public class RpglemaRiskRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private Long id; private Long taskId; private Long sourceFileId; private Long ownerProgramId;
    private Integer riskOrdinal; private String riskNo; private String riskCategory; private String riskLevel;
    private String effectiveLevel; private String riskTitle; private String riskDescription; private String impact;
    private String suggestion; private String evidenceType; private Long evidenceId; private Integer sourceLine;
    private String confidence; private String decisionStatus; private String manualLevel; private String manualRemark;
    private Long handledBy; private LocalDateTime handledTime;
}
