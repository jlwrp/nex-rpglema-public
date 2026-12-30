package cn.fleet.app.rpglema.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - RPGLE-MA 项目 Response VO")
@Data
public class RpglemaProjectRespVO {

    private Long id;
    private String projectCode;
    private String projectName;
    private String systemName;
    private String subsystemName;
    private String sourceOrigin;
    private String defaultEncoding;
    private String projectStatus;
    private Long latestTaskId;
    private LocalDateTime latestAnalysisTime;
    private BigDecimal completenessScore;
    private BigDecimal riskScore;
    private LocalDateTime createTime;

}
