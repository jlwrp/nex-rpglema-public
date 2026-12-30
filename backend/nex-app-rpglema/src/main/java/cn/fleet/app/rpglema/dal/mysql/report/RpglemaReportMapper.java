package cn.fleet.app.rpglema.dal.mysql.report;

import cn.fleet.app.rpglema.controller.admin.report.vo.RpglemaReportPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.report.RpglemaReportDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RpglemaReportMapper extends BaseMapperX<RpglemaReportDO> {
    default PageResult<RpglemaReportDO> selectReportPage(RpglemaReportPageReqVO request) {
        LambdaQueryWrapperX<RpglemaReportDO> query = new LambdaQueryWrapperX<RpglemaReportDO>()
                .eq(RpglemaReportDO::getProjectId, request.getProjectId())
                .eqIfPresent(RpglemaReportDO::getTaskId, request.getTaskId())
                .eqIfPresent(RpglemaReportDO::getReportType, request.getReportType());
        if (request.getGeneratedTimeStart() != null) {
            query.ge(RpglemaReportDO::getGeneratedTime, request.getGeneratedTimeStart());
        }
        if (request.getGeneratedTimeEnd() != null) {
            query.le(RpglemaReportDO::getGeneratedTime, request.getGeneratedTimeEnd());
        }
        return selectPage(request, query.orderByDesc(RpglemaReportDO::getId));
    }
}
