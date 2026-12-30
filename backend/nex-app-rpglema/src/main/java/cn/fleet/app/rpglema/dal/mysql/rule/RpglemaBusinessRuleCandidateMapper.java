package cn.fleet.app.rpglema.dal.mysql.rule;

import cn.fleet.app.rpglema.controller.admin.rule.vo.RpglemaBusinessRulePageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.rule.RpglemaBusinessRuleCandidateDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Collection;

@Mapper
public interface RpglemaBusinessRuleCandidateMapper extends BaseMapperX<RpglemaBusinessRuleCandidateDO> {
    default List<RpglemaBusinessRuleCandidateDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaBusinessRuleCandidateDO>()
                .eq(RpglemaBusinessRuleCandidateDO::getTaskId, taskId)
                .orderByAsc(RpglemaBusinessRuleCandidateDO::getRuleOrdinal));
    }

    default PageResult<RpglemaBusinessRuleCandidateDO> selectPageByTask(Long projectId,
            RpglemaBusinessRulePageReqVO request, Collection<Long> candidateIds) {
        if (candidateIds != null && candidateIds.isEmpty()) return new PageResult<>(List.of(), 0L);
        LambdaQueryWrapperX<RpglemaBusinessRuleCandidateDO> query =
                new LambdaQueryWrapperX<RpglemaBusinessRuleCandidateDO>()
                        .eq(RpglemaBusinessRuleCandidateDO::getProjectId, projectId)
                        .eq(RpglemaBusinessRuleCandidateDO::getTaskId, request.getTaskId())
                        .eqIfPresent(RpglemaBusinessRuleCandidateDO::getRuleType, request.getRuleType())
                        .eqIfPresent(RpglemaBusinessRuleCandidateDO::getCertainty, request.getCertainty())
                        .eqIfPresent(RpglemaBusinessRuleCandidateDO::getOwnerProgramId,
                                request.getOwnerProgramId());
        if (candidateIds != null) query.in(RpglemaBusinessRuleCandidateDO::getId, candidateIds);
        if (request.getKeyword() != null && !request.getKeyword().isBlank()) {
            String keyword = request.getKeyword().trim().replace("\\", "\\\\")
                    .replace("%", "\\%").replace("_", "\\_");
            query.and(item -> item.like(RpglemaBusinessRuleCandidateDO::getRuleTitle, keyword)
                    .or().like(RpglemaBusinessRuleCandidateDO::getRuleSummary, keyword)
                    .or().like(RpglemaBusinessRuleCandidateDO::getRelatedFields, keyword)
                    .or().like(RpglemaBusinessRuleCandidateDO::getRelatedObjects, keyword));
        }
        query.select(RpglemaBusinessRuleCandidateDO.class,
                field -> !"statementText".equals(field.getProperty())
                        && !"conditionText".equals(field.getProperty()));
        return selectPage(request, query.orderByAsc(RpglemaBusinessRuleCandidateDO::getRuleOrdinal));
    }

    default RpglemaBusinessRuleCandidateDO selectByTaskAndId(Long taskId, Long id) {
        return selectOne(new LambdaQueryWrapperX<RpglemaBusinessRuleCandidateDO>()
                .eq(RpglemaBusinessRuleCandidateDO::getTaskId, taskId)
                .eq(RpglemaBusinessRuleCandidateDO::getId, id));
    }
}
