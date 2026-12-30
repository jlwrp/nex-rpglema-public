package cn.fleet.app.rpglema.dal.mysql.relation;

import cn.fleet.app.rpglema.controller.admin.relation.vo.RpglemaRelationPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaFileAccessRelationDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface RpglemaFileAccessRelationMapper extends BaseMapperX<RpglemaFileAccessRelationDO> {
    default List<RpglemaFileAccessRelationDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaFileAccessRelationDO>()
                .eq(RpglemaFileAccessRelationDO::getTaskId, taskId).orderByAsc(RpglemaFileAccessRelationDO::getId));
    }
    default PageResult<RpglemaFileAccessRelationDO> selectPageByTask(RpglemaRelationPageReqVO request) {
        LambdaQueryWrapperX<RpglemaFileAccessRelationDO> query = new LambdaQueryWrapperX<RpglemaFileAccessRelationDO>()
                .eq(RpglemaFileAccessRelationDO::getProjectId, request.getProjectId())
                .eq(RpglemaFileAccessRelationDO::getTaskId, request.getTaskId())
                .eqIfPresent(RpglemaFileAccessRelationDO::getSourceFileId, request.getSourceFileId())
                .eqIfPresent(RpglemaFileAccessRelationDO::getCallerProgramId, request.getOwnerProgramId())
                .eqIfPresent(RpglemaFileAccessRelationDO::getAccessType, request.getAccessType())
                .eqIfPresent(RpglemaFileAccessRelationDO::getResolutionStatus, request.getResolutionStatus());
        if (request.getName() != null && !request.getName().isBlank())
            query.like(RpglemaFileAccessRelationDO::getObjectName, request.getName().trim());
        return selectPage(request, query.orderByAsc(RpglemaFileAccessRelationDO::getSourceFileId)
                .orderByAsc(RpglemaFileAccessRelationDO::getFactOrdinal));
    }
}
