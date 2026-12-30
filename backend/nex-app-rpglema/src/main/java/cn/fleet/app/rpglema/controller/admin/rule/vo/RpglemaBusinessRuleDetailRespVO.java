package cn.fleet.app.rpglema.controller.admin.rule.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaBusinessRuleDetailRespVO extends RpglemaBusinessRuleRespVO {
    private Long projectId;
    private Long lineageManifestId;
    private Long lineageEvidenceId;
    private String conditionText;
    private String statementText;
    private String evidenceSource;
}
