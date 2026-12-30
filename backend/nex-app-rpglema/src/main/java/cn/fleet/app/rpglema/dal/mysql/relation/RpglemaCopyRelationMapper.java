package cn.fleet.app.rpglema.dal.mysql.relation;

import cn.fleet.app.rpglema.controller.admin.relation.vo.RpglemaRelationPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaCopyRelationDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaCopyRelationMapper extends BaseMapperX<RpglemaCopyRelationDO> {
    default List<RpglemaCopyRelationDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaCopyRelationDO>()
                .eq(RpglemaCopyRelationDO::getTaskId, taskId).orderByAsc(RpglemaCopyRelationDO::getId));
    }
    default PageResult<RpglemaCopyRelationDO> selectPageByTask(RpglemaRelationPageReqVO request) {
        LambdaQueryWrapperX<RpglemaCopyRelationDO> query = new LambdaQueryWrapperX<RpglemaCopyRelationDO>()
                .eq(RpglemaCopyRelationDO::getProjectId, request.getProjectId())
                .eq(RpglemaCopyRelationDO::getTaskId, request.getTaskId())
                .eqIfPresent(RpglemaCopyRelationDO::getSourceFileId, request.getSourceFileId())
                .eqIfPresent(RpglemaCopyRelationDO::getOwnerProgramId, request.getOwnerProgramId())
                .eqIfPresent(RpglemaCopyRelationDO::getResolutionStatus, request.getResolutionStatus());
        if (request.getName() != null && !request.getName().isBlank())
            query.like(RpglemaCopyRelationDO::getReferenceName, request.getName().trim());
        return selectPage(request, query.orderByAsc(RpglemaCopyRelationDO::getSourceFileId)
                .orderByAsc(RpglemaCopyRelationDO::getFactOrdinal));
    }
}
