package cn.fleet.app.rpglema.dal.dataobject.rule;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_business_rule_candidate")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaBusinessRuleCandidateDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private Long lineageManifestId;
    private Long lineageEvidenceId;
    private Long sourceFileId;
    private Long ownerProgramId;
    private Long ownerProcedureId;
    private Integer ruleOrdinal;
    private String ruleNo;
    private String ruleType;
    private String ruleTitle;
    private String ruleSummary;
    private String conditionText;
    private String relatedFields;
    private String relatedObjects;
    private Integer startLine;
    private Integer endLine;
    private String statementText;
    private String evidenceSource;
    private String certainty;
}
