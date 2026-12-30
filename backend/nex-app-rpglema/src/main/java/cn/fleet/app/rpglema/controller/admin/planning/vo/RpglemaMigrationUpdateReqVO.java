package cn.fleet.app.rpglema.controller.admin.planning.vo;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RpglemaMigrationUpdateReqVO {
    @Size(max = 255) private String targetPackage;
    @Size(max = 128) private String targetClassName;
    @Size(max = 128) private String targetMethodName;
    @Size(max = 12000) private String suggestionContent;
    @Size(max = 12000) private String codeSnippet;
    @Size(max = 2000) private String riskNote;
    @Size(max = 1000) private String manualRemark;
}
