package cn.fleet.app.rpglema.controller.admin.relation.vo;

import cn.fleet.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaRelationPageReqVO extends PageParam {
    private Long projectId;
    private Long taskId;
    private Long sourceFileId;
    private Long ownerProgramId;
    private String name;
    private String relationType;
    private String callType;
    private String accessType;
    private String resolutionStatus;
}
