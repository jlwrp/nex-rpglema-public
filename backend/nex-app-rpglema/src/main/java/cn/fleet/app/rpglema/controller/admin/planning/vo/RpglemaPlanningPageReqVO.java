package cn.fleet.app.rpglema.controller.admin.planning.vo;

import cn.fleet.framework.common.pojo.PageParam;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaPlanningPageReqVO extends PageParam {
    @NotNull private Long taskId;
}
