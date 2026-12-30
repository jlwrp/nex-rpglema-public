package cn.fleet.app.rpglema.dal.mysql.analysis;

import cn.fleet.app.rpglema.controller.admin.analysis.vo.RpglemaAnalysisTaskLogPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskLogDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RpglemaAnalysisTaskLogMapper extends BaseMapperX<RpglemaAnalysisTaskLogDO> {
    default PageResult<RpglemaAnalysisTaskLogDO> selectLogPage(RpglemaAnalysisTaskLogPageReqVO request) {
        return selectPage(request, new LambdaQueryWrapperX<RpglemaAnalysisTaskLogDO>()
                .eq(RpglemaAnalysisTaskLogDO::getTaskId, request.getTaskId())
                .orderByAsc(RpglemaAnalysisTaskLogDO::getId));
    }
}
