package cn.fleet.app.rpglema.controller.admin.model.vo;

import cn.fleet.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaDbFieldModelPageReqVO extends PageParam {
    private Long projectId;
    private Long taskId;
    private Long dbFileId;
    private String keyword;
}
