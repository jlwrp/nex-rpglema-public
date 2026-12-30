package cn.fleet.app.rpglema.controller.admin.planning.vo;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpglemaRoadmapStageUpdateReqVO {
    @Size(max = 128) private String stageName;
    @Size(max = 2000) private String stageGoal;
    @Pattern(regexp = "PENDING|IN_PROGRESS|COMPLETED|DEFERRED") private String stageStatus;
    @Pattern(regexp = "HIGH|MEDIUM|LOW") private String priority;
    @Size(max = 2000) private String expectedOutput;
    @Size(max = 2000) private String acceptanceCriteria;
    @Pattern(regexp = "PENDING|CONFIRMED|IGNORED") private String confirmStatus;
    @Size(max = 1000) private String manualRemark;
}
