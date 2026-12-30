package cn.fleet.app.rpglema.dal.dataobject.planning;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@TableName("rpglema_test_suggestion")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaTestSuggestionDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private String caseNo;
    private String caseName;
    private String caseType;
    private Long relatedProgramId;
    private Long relatedRuleId;
    private Long relatedRiskId;
    private Long relatedMigrationId;
    private String priority;
    private String testObjective;
    private String precondition;
    private String inputData;
    private String testSteps;
    private String expectedResult;
    private String sourceBasis;
    private Boolean aiGeneratedFlag;
    private String confidence;
    private String confirmStatus;
    private Long confirmedBy;
    private LocalDateTime confirmedTime;
    private String manualRemark;
}
