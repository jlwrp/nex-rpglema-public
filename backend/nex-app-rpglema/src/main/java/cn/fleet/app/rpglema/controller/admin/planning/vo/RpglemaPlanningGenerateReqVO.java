package cn.fleet.app.rpglema.controller.admin.planning.vo;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class RpglemaPlanningGenerateReqVO {
    @NotNull
    private Long taskId;

    @Pattern(regexp = "[a-zA-Z_$][a-zA-Z0-9_$]*(\\.[a-zA-Z_$][a-zA-Z0-9_$]*)*",
            message = "basePackage must be a valid Java package")
    private String basePackage;
}
