package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.framework.common.pojo.PageResult;

import java.util.List;

public interface RpglemaModelQueryService {
    PageResult<RpglemaProgramModelDO> getProgramPage(Long projectId, RpglemaProgramModelPageReqVO request,
                                                     Long loginUserId);
    RpglemaProgramModelDO getProgram(Long projectId, Long programId, Long taskId, Long loginUserId);
    List<RpglemaProcedureModelDO> getProcedures(Long projectId, Long programId, Long taskId, Long loginUserId);
    PageResult<RpglemaDbFileModelDO> getDbFilePage(Long projectId, RpglemaDbFileModelPageReqVO request,
                                                   Long loginUserId);
    RpglemaDbFileModelDO getDbFile(Long projectId, Long dbFileId, Long taskId, Long loginUserId);
    PageResult<RpglemaDbFieldModelDO> getDbFieldPage(Long projectId, Long dbFileId,
                                                     RpglemaDbFieldModelPageReqVO request, Long loginUserId);
}
