package cn.fleet.app.rpglema.controller.admin.planning.vo;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpglemaRoadmapItemUpdateReqVO {
    private Long stageId;
    @Pattern(regexp = "NORMAL|PILOT|DEFERRED") private String itemCategory;
    @Size(max = 255) private String itemName;
    @Size(max = 2000) private String itemDescription;
    @Pattern(regexp = "HIGH|MEDIUM|LOW") private String priority;
    @Size(max = 2000) private String reason;
    @Size(max = 1000) private String manualRemark;
}
