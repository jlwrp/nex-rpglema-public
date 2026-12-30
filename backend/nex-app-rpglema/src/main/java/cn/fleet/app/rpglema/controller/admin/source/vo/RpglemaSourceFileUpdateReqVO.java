package cn.fleet.app.rpglema.controller.admin.source.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - RPGLE-MA 源码文件人工修正 Request VO")
@Data
public class RpglemaSourceFileUpdateReqVO {

    @NotBlank(message = "文件类型不能为空")
    @Size(max = 32, message = "文件类型不能超过 32 个字符")
    private String manualFileType;

    @Size(max = 32, message = "编码不能超过 32 个字符")
    private String encoding;

    @Size(max = 1024, message = "说明不能超过 1024 个字符")
    private String description;

}
