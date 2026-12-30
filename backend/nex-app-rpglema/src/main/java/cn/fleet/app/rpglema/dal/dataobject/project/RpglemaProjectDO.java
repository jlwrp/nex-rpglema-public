package cn.fleet.app.rpglema.dal.dataobject.project;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("rpglema_project")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaProjectDO extends TenantBaseDO {

    @TableId
    private Long id;
    private String projectCode;
    private String projectName;
    private String systemName;
    private String subsystemName;
    private String description;
    private String sourceOrigin;
    private String defaultEncoding;
    private String basePackage;
    private String projectStatus;
    private Long latestTaskId;
    private LocalDateTime latestAnalysisTime;
    private BigDecimal completenessScore;
    private BigDecimal riskScore;
    private String remark;

}
