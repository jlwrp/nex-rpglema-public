package cn.fleet.app.rpglema.controller.admin.analysis.vo;

import cn.fleet.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaAnalysisTaskPageReqVO extends PageParam {
    private Long projectId;
    private String taskStatus;
}
