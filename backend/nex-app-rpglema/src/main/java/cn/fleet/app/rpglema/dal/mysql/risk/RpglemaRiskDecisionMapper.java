package cn.fleet.app.rpglema.dal.mysql.risk;

import cn.fleet.app.rpglema.dal.dataobject.risk.RpglemaRiskDecisionDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;
import java.util.Collection;
import java.util.List;

@Mapper
public interface RpglemaRiskDecisionMapper extends BaseMapperX<RpglemaRiskDecisionDO> {
    default RpglemaRiskDecisionDO selectByCandidateId(Long id) { return selectOne(RpglemaRiskDecisionDO::getCandidateId, id); }
    default List<RpglemaRiskDecisionDO> selectByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaRiskDecisionDO>().eq(RpglemaRiskDecisionDO::getTaskId, taskId));
    }
    default List<RpglemaRiskDecisionDO> selectByCandidateIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        return selectList(new LambdaQueryWrapperX<RpglemaRiskDecisionDO>().in(RpglemaRiskDecisionDO::getCandidateId, ids));
    }
}
