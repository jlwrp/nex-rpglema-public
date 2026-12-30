package cn.fleet.app.rpglema.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - RPGLE-MA 项目保存 Request VO")
@Data
public class RpglemaProjectSaveReqVO {

    @NotBlank(message = "项目编码不能为空")
    @Size(max = 64, message = "项目编码不能超过 64 个字符")
    private String projectCode;

    @NotBlank(message = "项目名称不能为空")
    @Size(max = 128, message = "项目名称不能超过 128 个字符")
    private String projectName;

    @Size(max = 128, message = "系统名称不能超过 128 个字符")
    private String systemName;

    @Size(max = 128, message = "子系统名称不能超过 128 个字符")
    private String subsystemName;

    @Size(max = 1024, message = "项目描述不能超过 1024 个字符")
    private String description;

    @Size(max = 32, message = "源码来源不能超过 32 个字符")
    private String sourceOrigin;

    @Size(max = 32, message = "默认源码编码不能超过 32 个字符")
    private String defaultEncoding;

    @Size(max = 255, message = "Java 迁移基础包名不能超过 255 个字符")
    private String basePackage;

    @Size(max = 1024, message = "备注不能超过 1024 个字符")
    private String remark;

}
