package cn.fleet.app.rpglema.dal.mysql.rule;

import cn.fleet.app.rpglema.dal.dataobject.rule.RpglemaBusinessRuleDecisionDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface RpglemaBusinessRuleDecisionMapper extends BaseMapperX<RpglemaBusinessRuleDecisionDO> {
    default RpglemaBusinessRuleDecisionDO selectByCandidateId(Long candidateId) {
        return selectOne(RpglemaBusinessRuleDecisionDO::getCandidateId, candidateId);
    }

    default List<RpglemaBusinessRuleDecisionDO> selectByCandidateIds(Collection<Long> candidateIds) {
        if (candidateIds == null || candidateIds.isEmpty()) return List.of();
        return selectList(new LambdaQueryWrapperX<RpglemaBusinessRuleDecisionDO>()
                .in(RpglemaBusinessRuleDecisionDO::getCandidateId, candidateIds));
    }

    default List<RpglemaBusinessRuleDecisionDO> selectByTaskAndStatus(Long taskId, String status) {
        return selectList(new LambdaQueryWrapperX<RpglemaBusinessRuleDecisionDO>()
                .eq(RpglemaBusinessRuleDecisionDO::getTaskId, taskId)
                .eqIfPresent(RpglemaBusinessRuleDecisionDO::getDecisionStatus, status));
    }
}
