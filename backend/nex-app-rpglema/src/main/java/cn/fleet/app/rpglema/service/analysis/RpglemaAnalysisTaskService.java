package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.controller.admin.analysis.vo.RpglemaAnalysisTaskCreateReqVO;
import cn.fleet.app.rpglema.controller.admin.analysis.vo.RpglemaAnalysisTaskLogPageReqVO;
import cn.fleet.app.rpglema.controller.admin.analysis.vo.RpglemaAnalysisTaskPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskLogDO;
import cn.fleet.framework.common.pojo.PageResult;

public interface RpglemaAnalysisTaskService {
    Long createTask(Long projectId, RpglemaAnalysisTaskCreateReqVO request, Long loginUserId);
    Long rerunTask(Long projectId, Long taskId, Long loginUserId);
    PageResult<RpglemaAnalysisTaskDO> getTaskPage(RpglemaAnalysisTaskPageReqVO request, Long loginUserId);
    RpglemaAnalysisTaskDO getTask(Long projectId, Long taskId, Long loginUserId);
    PageResult<RpglemaAnalysisTaskLogDO> getTaskLogPage(Long projectId,
            RpglemaAnalysisTaskLogPageReqVO request, Long loginUserId);
}
