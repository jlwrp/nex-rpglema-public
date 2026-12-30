package cn.fleet.app.rpglema.controller.admin.analysis.vo;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpglemaAnalysisTaskCreateReqVO {
    @Size(max = 128)
    private String taskName;
    private Long uploadBatchId;
}
