package cn.fleet.app.rpglema.dal.dataobject.planning;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@TableName("rpglema_migration_suggestion")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaMigrationSuggestionDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private String suggestionNo;
    private String sourceType;
    private Long sourceId;
    private String sourceName;
    private String targetLayer;
    private String targetPackage;
    private String targetClassName;
    private String targetMethodName;
    private String suggestionContent;
    private String codeSnippet;
    private String riskNote;
    private Boolean aiGeneratedFlag;
    private String confidence;
    private String confirmStatus;
    private Long confirmedBy;
    private LocalDateTime confirmedTime;
    private String manualRemark;
}
