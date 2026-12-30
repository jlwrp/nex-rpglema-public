package cn.fleet.app.rpglema.dal.mysql.analysis;

import cn.fleet.app.rpglema.controller.admin.analysis.vo.RpglemaAnalysisTaskPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;

@Mapper
public interface RpglemaAnalysisTaskMapper extends BaseMapperX<RpglemaAnalysisTaskDO> {

    default PageResult<RpglemaAnalysisTaskDO> selectTaskPage(RpglemaAnalysisTaskPageReqVO request) {
        return selectPage(request, new LambdaQueryWrapperX<RpglemaAnalysisTaskDO>()
                .eq(RpglemaAnalysisTaskDO::getProjectId, request.getProjectId())
                .eqIfPresent(RpglemaAnalysisTaskDO::getTaskStatus, request.getTaskStatus())
                .orderByDesc(RpglemaAnalysisTaskDO::getId));
    }

    default long selectActiveCount(Long projectId, Collection<String> statuses) {
        return selectCount(new LambdaQueryWrapperX<RpglemaAnalysisTaskDO>()
                .eq(RpglemaAnalysisTaskDO::getProjectId, projectId)
                .in(RpglemaAnalysisTaskDO::getTaskStatus, statuses));
    }
}
