package cn.fleet.app.rpglema.dal.mysql.relation;

import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaRelationProjectionManifestDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaRelationProjectionManifestMapper extends BaseMapperX<RpglemaRelationProjectionManifestDO> {
    default RpglemaRelationProjectionManifestDO selectByTaskId(Long taskId) {
        return selectOne(new LambdaQueryWrapperX<RpglemaRelationProjectionManifestDO>()
                .eq(RpglemaRelationProjectionManifestDO::getTaskId, taskId));
    }

    default List<RpglemaRelationProjectionManifestDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<RpglemaRelationProjectionManifestDO>()
                .eq(RpglemaRelationProjectionManifestDO::getProjectId, projectId)
                .eq(RpglemaRelationProjectionManifestDO::getProjectionStatus, "COMPLETED")
                .orderByDesc(RpglemaRelationProjectionManifestDO::getTaskId));
    }
}
