package cn.fleet.app.rpglema.dal.dataobject.planning;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_roadmap_stage")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaRoadmapStageDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private Integer stageNo;
    private String stageName;
    private String stageGoal;
    private String stageStatus;
    private String priority;
    private String expectedOutput;
    private String acceptanceCriteria;
    private Boolean aiGeneratedFlag;
    private String confirmStatus;
    private String manualRemark;
}
