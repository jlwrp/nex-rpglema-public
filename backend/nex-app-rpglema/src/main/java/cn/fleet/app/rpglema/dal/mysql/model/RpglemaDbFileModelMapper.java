package cn.fleet.app.rpglema.dal.mysql.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.RpglemaDbFileModelPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaDbFileModelMapper extends BaseMapperX<RpglemaDbFileModelDO> {
    default PageResult<RpglemaDbFileModelDO> selectPageByTask(RpglemaDbFileModelPageReqVO request) {
        LambdaQueryWrapperX<RpglemaDbFileModelDO> query = new LambdaQueryWrapperX<RpglemaDbFileModelDO>()
                .eq(RpglemaDbFileModelDO::getProjectId, request.getProjectId())
                .eq(RpglemaDbFileModelDO::getTaskId, request.getTaskId())
                .eqIfPresent(RpglemaDbFileModelDO::getObjectType, request.getObjectType());
        if (request.getKeyword() != null && !request.getKeyword().isBlank()) {
            query.like(RpglemaDbFileModelDO::getObjectName, request.getKeyword().trim());
        }
        return selectPage(request, query.orderByAsc(RpglemaDbFileModelDO::getObjectName)
                .orderByAsc(RpglemaDbFileModelDO::getSourceFileId));
    }

    default List<RpglemaDbFileModelDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaDbFileModelDO>()
                .eq(RpglemaDbFileModelDO::getTaskId, taskId).orderByAsc(RpglemaDbFileModelDO::getId));
    }


    default long selectCountByTaskId(Long taskId) {
        return selectCount(new LambdaQueryWrapperX<RpglemaDbFileModelDO>()
                .eq(RpglemaDbFileModelDO::getTaskId, taskId));
    }
}
