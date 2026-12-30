package cn.fleet.app.rpglema.controller.admin.planning.vo;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpglemaTestUpdateReqVO {
    @Size(max = 255) private String caseName;
    @Pattern(regexp = "HIGH|MEDIUM|LOW") private String priority;
    @Size(max = 2000) private String testObjective;
    @Size(max = 2000) private String precondition;
    @Size(max = 12000) private String inputData;
    @Size(max = 12000) private String testSteps;
    @Size(max = 12000) private String expectedResult;
    @Size(max = 2000) private String sourceBasis;
    @Size(max = 1000) private String manualRemark;
}
