package cn.fleet.app.rpglema.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - RPGLE-MA 项目成员 Response VO")
@Data
public class RpglemaProjectMemberRespVO {

    private Long id;
    private Long userId;
    private String nickname;
    private String projectRole;
    private Boolean enabled;
    private String remark;

}
