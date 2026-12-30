package cn.fleet.app.rpglema.dal.mysql.source;

import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceVersionDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;

@Mapper
public interface RpglemaSourceVersionMapper extends BaseMapperX<RpglemaSourceVersionDO> {
    default List<RpglemaSourceVersionDO> selectPublishedInputs(Long projectId, java.util.Collection<Long> batchIds) {
        if (batchIds.isEmpty()) return List.of();
        return selectList(new LambdaQueryWrapperX<RpglemaSourceVersionDO>()
                .select(RpglemaSourceVersionDO::getId, RpglemaSourceVersionDO::getProjectId,
                        RpglemaSourceVersionDO::getVersionName, RpglemaSourceVersionDO::getAnalysisBatchId)
                .eq(RpglemaSourceVersionDO::getProjectId, projectId)
                .eq(RpglemaSourceVersionDO::getVersionStatus, "PUBLISHED")
                .in(RpglemaSourceVersionDO::getAnalysisBatchId, batchIds));
    }
    default List<RpglemaSourceVersionDO> selectByProject(Long projectId) {
        return selectList(new LambdaQueryWrapperX<RpglemaSourceVersionDO>()
                .eq(RpglemaSourceVersionDO::getProjectId, projectId)
                .orderByDesc(RpglemaSourceVersionDO::getId));
    }
}
