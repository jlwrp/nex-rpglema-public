package cn.fleet.app.rpglema.controller.admin.model.vo;

import cn.fleet.framework.common.pojo.PageParam;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaDbStructurePageReqVO extends PageParam {
    @NotNull @Positive private Long taskId;
    @Pattern(regexp = "PF|LF|ATTENTION") private String view = "PF";
    @Size(max = 128) private String keyword;
    @Positive private Long parentPfId;
}
