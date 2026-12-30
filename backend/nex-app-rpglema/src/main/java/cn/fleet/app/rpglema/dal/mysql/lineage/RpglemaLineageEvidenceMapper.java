package cn.fleet.app.rpglema.dal.mysql.lineage;

import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageEvidenceDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;
import java.util.Set;
import cn.fleet.app.rpglema.controller.admin.lineage.vo.RpglemaLineagePageReqVO;
import cn.fleet.framework.common.pojo.PageResult;

@Mapper
public interface RpglemaLineageEvidenceMapper extends BaseMapperX<RpglemaLineageEvidenceDO> {
    default PageResult<RpglemaLineageEvidenceDO> selectEvidencePage(Long projectId,
                                                                 RpglemaLineagePageReqVO request) {
        LambdaQueryWrapperX<RpglemaLineageEvidenceDO> query = new LambdaQueryWrapperX<RpglemaLineageEvidenceDO>()
                .eq(RpglemaLineageEvidenceDO::getProjectId, projectId)
                .eq(RpglemaLineageEvidenceDO::getTaskId, request.getTaskId())
                .eqIfPresent(RpglemaLineageEvidenceDO::getSourceFileId, request.getSourceFileId())
                .eqIfPresent(RpglemaLineageEvidenceDO::getOwnerProgramId, request.getOwnerProgramId())
                .eqIfPresent(RpglemaLineageEvidenceDO::getResolvedDbFileId, request.getResolvedDbFileId())
                .eqIfPresent(RpglemaLineageEvidenceDO::getResolvedDbFieldId, request.getResolvedDbFieldId())
                .eqIfPresent(RpglemaLineageEvidenceDO::getRelationType, request.getRelationType())
                .eqIfPresent(RpglemaLineageEvidenceDO::getEdgeRole, request.getEdgeRole())
                .eqIfPresent(RpglemaLineageEvidenceDO::getResolutionStatus, request.getResolutionStatus());
        if (request.getName() != null && !request.getName().isBlank()) {
            String name = request.getName().trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            query.and(item -> item.like(RpglemaLineageEvidenceDO::getSourceName, name)
                    .or().like(RpglemaLineageEvidenceDO::getTargetName, name));
        }
        query.select(RpglemaLineageEvidenceDO.class,
                field -> !Set.of("statementText", "expressionText").contains(field.getProperty()));
        return selectPage(request, query.orderByAsc(RpglemaLineageEvidenceDO::getSemanticSnapshotId)
                .orderByAsc(RpglemaLineageEvidenceDO::getFactOrdinal).orderByAsc(RpglemaLineageEvidenceDO::getId));
    }

    default RpglemaLineageEvidenceDO selectEvidence(Long projectId, Long taskId, Long evidenceId) {
        return selectOne(new LambdaQueryWrapperX<RpglemaLineageEvidenceDO>()
                .eq(RpglemaLineageEvidenceDO::getProjectId, projectId)
                .eq(RpglemaLineageEvidenceDO::getTaskId, taskId).eq(RpglemaLineageEvidenceDO::getId, evidenceId));
    }
    default List<RpglemaLineageEvidenceDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaLineageEvidenceDO>()
                .eq(RpglemaLineageEvidenceDO::getTaskId, taskId)
                .orderByAsc(RpglemaLineageEvidenceDO::getSemanticSnapshotId)
                .orderByAsc(RpglemaLineageEvidenceDO::getFactOrdinal));
    }
}
