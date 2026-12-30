package cn.fleet.app.rpglema.controller.admin.model.vo;

import cn.fleet.framework.common.pojo.PageParam;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data @EqualsAndHashCode(callSuper = true)
public class RpglemaProgramWorkbenchReqVO extends PageParam {
    @NotNull @Positive private Long taskId;
    @Pattern(regexp = "STRUCTURE|PARAMETERS|FILES|CALLS|COPIES") private String kind = "STRUCTURE";
    @Size(max = 255) private String keyword;
    @Size(max = 128) private String filter;
    @Size(max = 255) private String groupKey;
    @Positive private Long sourceFileId;
}
