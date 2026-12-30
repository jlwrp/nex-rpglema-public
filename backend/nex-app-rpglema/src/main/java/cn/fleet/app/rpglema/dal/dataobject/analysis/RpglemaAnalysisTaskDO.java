package cn.fleet.app.rpglema.dal.dataobject.analysis;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("rpglema_analysis_task")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaAnalysisTaskDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private String taskNo;
    private String taskName;
    private String taskStatus;
    private Integer progress;
    private String currentStage;
    private Long uploadBatchId;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long durationMs;
    private Integer totalFileCount;
    private Integer successFileCount;
    private Integer partialFileCount;
    private Integer failedFileCount;
    private BigDecimal completenessScore;
    private String errorMessage;
}
