package cn.fleet.app.rpglema.dal.mysql.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.RpglemaProgramModelPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProgramModelDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaProgramModelMapper extends BaseMapperX<RpglemaProgramModelDO> {
    default PageResult<RpglemaProgramModelDO> selectPageByTask(RpglemaProgramModelPageReqVO request) {
        LambdaQueryWrapperX<RpglemaProgramModelDO> query = new LambdaQueryWrapperX<RpglemaProgramModelDO>()
                .eq(RpglemaProgramModelDO::getProjectId, request.getProjectId())
                .eq(RpglemaProgramModelDO::getTaskId, request.getTaskId())
                .eqIfPresent(RpglemaProgramModelDO::getProgramType, request.getProgramType());
        if (request.getKeyword() != null && !request.getKeyword().isBlank()) {
            query.like(RpglemaProgramModelDO::getProgramName, request.getKeyword().trim());
        }
        return selectPage(request, query.orderByAsc(RpglemaProgramModelDO::getProgramName)
                .orderByAsc(RpglemaProgramModelDO::getSourceFileId));
    }

    default List<RpglemaProgramModelDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaProgramModelDO>()
                .eq(RpglemaProgramModelDO::getTaskId, taskId).orderByAsc(RpglemaProgramModelDO::getId));
    }

    default long selectCountByTaskId(Long taskId) {
        return selectCount(new LambdaQueryWrapperX<RpglemaProgramModelDO>()
                .eq(RpglemaProgramModelDO::getTaskId, taskId));
    }
}
