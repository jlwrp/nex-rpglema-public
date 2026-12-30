package cn.fleet.app.rpglema.controller.admin.planning.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpglemaObjectTagSaveReqVO {
    @NotNull private Long taskId;
    @NotBlank @Pattern(regexp = "PROGRAM|DB_FILE|COPY|MODULE") private String objectType;
    private Long objectId;
    @NotBlank @Size(max = 128) private String objectName;
    @NotBlank @Size(max = 32) private String tagType;
    @Size(max = 255) private String tagValue;
    @Size(max = 1000) private String remark;
}
