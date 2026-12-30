package cn.fleet.app.rpglema.dal.mysql.relation;

import cn.fleet.app.rpglema.controller.admin.relation.vo.RpglemaRelationPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaCallRelationDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface RpglemaCallRelationMapper extends BaseMapperX<RpglemaCallRelationDO> {
    default List<RpglemaCallRelationDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaCallRelationDO>()
                .eq(RpglemaCallRelationDO::getTaskId, taskId).orderByAsc(RpglemaCallRelationDO::getId));
    }
    default PageResult<RpglemaCallRelationDO> selectPageByTask(RpglemaRelationPageReqVO request) {
        LambdaQueryWrapperX<RpglemaCallRelationDO> query = new LambdaQueryWrapperX<RpglemaCallRelationDO>()
                .eq(RpglemaCallRelationDO::getProjectId, request.getProjectId())
                .eq(RpglemaCallRelationDO::getTaskId, request.getTaskId())
                .eqIfPresent(RpglemaCallRelationDO::getSourceFileId, request.getSourceFileId())
                .eqIfPresent(RpglemaCallRelationDO::getCallerProgramId, request.getOwnerProgramId())
                .eqIfPresent(RpglemaCallRelationDO::getCallType, request.getCallType())
                .eqIfPresent(RpglemaCallRelationDO::getResolutionStatus, request.getResolutionStatus());
        if (request.getName() != null && !request.getName().isBlank())
            query.like(RpglemaCallRelationDO::getCallName, request.getName().trim());
        return selectPage(request, query.orderByAsc(RpglemaCallRelationDO::getSourceFileId)
                .orderByAsc(RpglemaCallRelationDO::getFactOrdinal));
    }
}
