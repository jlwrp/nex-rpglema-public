package cn.fleet.app.rpglema.dal.mysql.model;

import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProcedureModelDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaProcedureModelMapper extends BaseMapperX<RpglemaProcedureModelDO> {
    default List<RpglemaProcedureModelDO> selectListByProgramId(Long programId) {
        return selectList(new LambdaQueryWrapperX<RpglemaProcedureModelDO>()
                .eq(RpglemaProcedureModelDO::getProgramId, programId)
                .orderByAsc(RpglemaProcedureModelDO::getStartLine).orderByAsc(RpglemaProcedureModelDO::getId));
    }

    default long selectCountByTaskId(Long taskId) {
        return selectCount(new LambdaQueryWrapperX<RpglemaProcedureModelDO>()
                .eq(RpglemaProcedureModelDO::getTaskId, taskId));
    }

    default List<RpglemaProcedureModelDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaProcedureModelDO>()
                .eq(RpglemaProcedureModelDO::getTaskId, taskId)
                .orderByAsc(RpglemaProcedureModelDO::getId));
    }
}
