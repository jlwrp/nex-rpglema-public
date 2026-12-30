package cn.fleet.app.rpglema.controller.admin.planning.vo;

import cn.fleet.app.rpglema.dal.dataobject.planning.RpglemaObjectTagDO;

public record RpglemaObjectTagRespVO(Long id, Long taskId, String objectType, Long objectId,
                                     String objectName, String tagType, String tagValue, String remark) {
    public static RpglemaObjectTagRespVO of(RpglemaObjectTagDO value) {
        return new RpglemaObjectTagRespVO(value.getId(), value.getTaskId(), value.getObjectType(), value.getObjectId(),
                value.getObjectName(), value.getTagType(), value.getTagValue(), value.getRemark());
    }
}
