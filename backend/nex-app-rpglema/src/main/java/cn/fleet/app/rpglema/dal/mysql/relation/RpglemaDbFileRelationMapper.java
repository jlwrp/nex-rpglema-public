package cn.fleet.app.rpglema.dal.mysql.relation;

import cn.fleet.app.rpglema.controller.admin.relation.vo.RpglemaRelationPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaDbFileRelationDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface RpglemaDbFileRelationMapper extends BaseMapperX<RpglemaDbFileRelationDO> {
    default List<RpglemaDbFileRelationDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaDbFileRelationDO>()
                .eq(RpglemaDbFileRelationDO::getTaskId, taskId).orderByAsc(RpglemaDbFileRelationDO::getId));
    }
    default PageResult<RpglemaDbFileRelationDO> selectPageByTask(RpglemaRelationPageReqVO request) {
        LambdaQueryWrapperX<RpglemaDbFileRelationDO> query = new LambdaQueryWrapperX<RpglemaDbFileRelationDO>()
                .eq(RpglemaDbFileRelationDO::getProjectId, request.getProjectId())
                .eq(RpglemaDbFileRelationDO::getTaskId, request.getTaskId())
                .eqIfPresent(RpglemaDbFileRelationDO::getSourceFileId, request.getSourceFileId())
                .eqIfPresent(RpglemaDbFileRelationDO::getRelationType, request.getRelationType())
                .eqIfPresent(RpglemaDbFileRelationDO::getResolutionStatus, request.getResolutionStatus());
        if (request.getName() != null && !request.getName().isBlank())
            query.like(RpglemaDbFileRelationDO::getReferenceName, request.getName().trim());
        return selectPage(request, query.orderByAsc(RpglemaDbFileRelationDO::getSourceFileId)
                .orderByAsc(RpglemaDbFileRelationDO::getFactOrdinal));
    }
}
