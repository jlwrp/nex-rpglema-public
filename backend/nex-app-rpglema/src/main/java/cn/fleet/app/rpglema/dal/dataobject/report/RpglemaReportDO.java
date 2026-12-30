package cn.fleet.app.rpglema.dal.dataobject.report;

import cn.fleet.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@TableName("rpglema_report")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaReportDO extends TenantBaseDO {
    @TableId private Long id;
    private Long projectId;
    private Long taskId;
    private String reportNo;
    private String reportName;
    private String reportType;
    private String rendererVersion;
    private String reportStatus;
    private String projectCode;
    private String projectName;
    private Long generatedBy;
    private LocalDateTime generatedTime;
    private String relationProjectionVersion;
    private String relationDigest;
    private String inputDescriptor;
    private String inputDigest;
    private String markdownObjectKey;
    private Long markdownBytes;
    private String markdownDigest;
    private String htmlObjectKey;
    private Long htmlBytes;
    private String htmlDigest;
    private Integer renderedEvidenceRows;
}
