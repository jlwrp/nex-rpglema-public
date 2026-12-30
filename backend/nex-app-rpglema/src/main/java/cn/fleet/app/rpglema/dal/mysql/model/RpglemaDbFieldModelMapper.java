package cn.fleet.app.rpglema.dal.mysql.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.RpglemaDbFieldModelPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFieldModelDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaDbFieldModelMapper extends BaseMapperX<RpglemaDbFieldModelDO> {
    default PageResult<RpglemaDbFieldModelDO> selectPageByDbFile(RpglemaDbFieldModelPageReqVO request) {
        LambdaQueryWrapperX<RpglemaDbFieldModelDO> query = new LambdaQueryWrapperX<RpglemaDbFieldModelDO>()
                .eq(RpglemaDbFieldModelDO::getProjectId, request.getProjectId())
                .eq(RpglemaDbFieldModelDO::getTaskId, request.getTaskId())
                .eq(RpglemaDbFieldModelDO::getDbFileId, request.getDbFileId());
        if (request.getKeyword() != null && !request.getKeyword().isBlank()) {
            query.like(RpglemaDbFieldModelDO::getFieldName, request.getKeyword().trim());
        }
        return selectPage(request, query.orderByAsc(RpglemaDbFieldModelDO::getOrdinalPosition)
                .orderByAsc(RpglemaDbFieldModelDO::getId));
    }

    default long selectCountByTaskId(Long taskId) {
        return selectCount(new LambdaQueryWrapperX<RpglemaDbFieldModelDO>()
                .eq(RpglemaDbFieldModelDO::getTaskId, taskId));
    }

    default List<RpglemaDbFieldModelDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaDbFieldModelDO>()
                .eq(RpglemaDbFieldModelDO::getTaskId, taskId)
                .orderByAsc(RpglemaDbFieldModelDO::getDbFileId)
                .orderByAsc(RpglemaDbFieldModelDO::getOrdinalPosition));
    }
}
