package cn.fleet.app.rpglema.controller.admin.analysis.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class RpglemaAnalysisTaskRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private Long id;
    private Long projectId;
    private String taskNo;
    private String taskName;
    private String taskStatus;
    private Integer progress;
    private String currentStage;
    private Long uploadBatchId;
    private Long sourceVersionId;
    private String sourceVersionName;
    /** SOURCE_VERSION, LEGACY_BATCH, or UNKNOWN; never inferred from the current head. */
    private String inputType;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long durationMs;
    private Integer totalFileCount;
    private Integer successFileCount;
    private Integer partialFileCount;
    private Integer failedFileCount;
    private BigDecimal completenessScore;
    private String errorMessage;
    private LocalDateTime createTime;
}
