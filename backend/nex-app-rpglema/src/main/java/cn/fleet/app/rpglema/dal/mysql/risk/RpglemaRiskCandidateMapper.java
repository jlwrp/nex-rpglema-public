package cn.fleet.app.rpglema.dal.mysql.risk;

import cn.fleet.app.rpglema.controller.admin.risk.vo.RpglemaRiskPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.risk.RpglemaRiskCandidateDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;
import java.util.Collection;
import java.util.List;

@Mapper
public interface RpglemaRiskCandidateMapper extends BaseMapperX<RpglemaRiskCandidateDO> {
    default List<RpglemaRiskCandidateDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaRiskCandidateDO>()
                .eq(RpglemaRiskCandidateDO::getTaskId, taskId).orderByAsc(RpglemaRiskCandidateDO::getRiskOrdinal));
    }
    default RpglemaRiskCandidateDO selectByTaskAndId(Long taskId, Long id) {
        return selectOne(new LambdaQueryWrapperX<RpglemaRiskCandidateDO>()
                .eq(RpglemaRiskCandidateDO::getTaskId, taskId).eq(RpglemaRiskCandidateDO::getId, id));
    }
    default PageResult<RpglemaRiskCandidateDO> selectPageByTask(Long projectId, RpglemaRiskPageReqVO request,
            Collection<Long> candidateIds) {
        if (candidateIds != null && candidateIds.isEmpty()) return new PageResult<>(List.of(), 0L);
        var query = new LambdaQueryWrapperX<RpglemaRiskCandidateDO>()
                .eq(RpglemaRiskCandidateDO::getProjectId, projectId)
                .eq(RpglemaRiskCandidateDO::getTaskId, request.getTaskId())
                .eqIfPresent(RpglemaRiskCandidateDO::getRiskCategory, request.getRiskCategory())
                .eqIfPresent(RpglemaRiskCandidateDO::getRiskLevel, request.getRiskLevel());
        if (candidateIds != null) query.in(RpglemaRiskCandidateDO::getId, candidateIds);
        if (request.getKeyword() != null && !request.getKeyword().isBlank()) {
            String keyword = request.getKeyword().trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            query.and(item -> item.like(RpglemaRiskCandidateDO::getRiskTitle, keyword)
                    .or().like(RpglemaRiskCandidateDO::getRiskDescription, keyword));
        }
        query.select(RpglemaRiskCandidateDO.class, field -> !"statementText".equals(field.getProperty()));
        return selectPage(request, query.orderByAsc(RpglemaRiskCandidateDO::getRiskOrdinal));
    }
}
