package cn.fleet.app.rpglema.controller.admin.ai.vo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpglemaAiGenerateReqVO {
    @NotNull private Long taskId;
    @NotBlank @Pattern(regexp = "PROGRAM|RULE|RISK|MIGRATION|TEST|ROADMAP|REPORT") private String targetType;
    private Long targetId;
    @NotBlank @Pattern(regexp = "SUMMARY|EXPLANATION|SUGGESTION") private String generationType;
    @NotBlank @Size(max = 2000) private String promptSummary;
}
