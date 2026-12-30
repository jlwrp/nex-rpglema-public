package cn.fleet.app.rpglema.dal.dataobject.analysis;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

@TableName("rpglema_analysis_task_log")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaAnalysisTaskLogDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private Long sourceFileId;
    private String logLevel;
    private String stage;
    private String message;
    private String detail;
    private Integer lineNo;
}
