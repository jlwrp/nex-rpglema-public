package cn.fleet.app.rpglema.controller.admin.relation.vo;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class RpglemaDependencyReqVO {
    @NotNull private Long taskId;
    @NotBlank @Size(max = 100) private String rootKey;
    @NotNull @Pattern(regexp = "FORWARD|REVERSE") private String direction = "FORWARD";
    @NotNull @Min(1) @Max(10) private Integer depth = 5;
    @NotNull @Min(1) @Max(1000) private Integer nodeLimit = 300;
}
