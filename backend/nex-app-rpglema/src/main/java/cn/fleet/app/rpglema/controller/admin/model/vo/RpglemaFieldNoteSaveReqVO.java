package cn.fleet.app.rpglema.controller.admin.model.vo;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class RpglemaFieldNoteSaveReqVO {
    @NotNull private Long taskId;
    @NotNull @Min(0) @Max(2147483646) private Integer revision;
    @NotNull private Boolean reset;
    @Size(max = 2048) private String note;
}
