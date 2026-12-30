package cn.fleet.app.rpglema.controller.admin.model.vo;

import cn.fleet.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaProgramModelPageReqVO extends PageParam {
    private Long projectId;
    private Long taskId;
    private String keyword;
    private String programType;
}
