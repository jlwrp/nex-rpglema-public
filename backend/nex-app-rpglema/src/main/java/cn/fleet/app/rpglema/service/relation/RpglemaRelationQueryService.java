package cn.fleet.app.rpglema.service.relation;

import cn.fleet.app.rpglema.controller.admin.relation.vo.RpglemaRelationPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.relation.*;
import cn.fleet.framework.common.pojo.PageResult;

public interface RpglemaRelationQueryService {
    PageResult<RpglemaCopyRelationDO> getCopyPage(Long projectId, RpglemaRelationPageReqVO request, Long userId);
    PageResult<RpglemaCallRelationDO> getCallPage(Long projectId, RpglemaRelationPageReqVO request, Long userId);
    PageResult<RpglemaFileAccessRelationDO> getFileAccessPage(Long projectId, RpglemaRelationPageReqVO request,
                                                              Long userId);
    PageResult<RpglemaDbFileRelationDO> getDbFilePage(Long projectId, RpglemaRelationPageReqVO request, Long userId);
}
