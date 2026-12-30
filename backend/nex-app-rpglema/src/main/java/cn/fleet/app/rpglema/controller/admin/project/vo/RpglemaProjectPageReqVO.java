package cn.fleet.app.rpglema.controller.admin.project.vo;

import cn.fleet.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - RPGLE-MA 项目分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaProjectPageReqVO extends PageParam {

    private String keyword;
    private String projectStatus;
    private String sourceOrigin;

}
