package cn.fleet.app.rpglema.controller.admin.ai.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpglemaAiConfirmReqVO {
    @NotBlank @Pattern(regexp = "CONFIRMED|IGNORED") private String confirmStatus;
    @Size(max = 1000) private String manualRemark;
}
