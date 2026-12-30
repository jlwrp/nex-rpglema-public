package cn.fleet.app.rpglema.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - RPGLE-MA 项目成员保存 Request VO")
@Data
public class RpglemaProjectMemberSaveReqVO {

    @NotNull(message = "用户 ID 不能为空")
    private Long userId;

    @NotBlank(message = "项目角色不能为空")
    private String projectRole;

    @NotNull(message = "是否启用不能为空")
    private Boolean enabled;

    @Size(max = 512, message = "备注不能超过 512 个字符")
    private String remark;

}
