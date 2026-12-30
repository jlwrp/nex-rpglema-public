package cn.fleet.app.rpglema.controller.admin.source.vo;

import cn.fleet.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - RPGLE-MA 源码文件分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaSourceFilePageReqVO extends PageParam {

    private Long projectId;
    private String keyword;
    private String fileType;
    private String parseStatus;

}
