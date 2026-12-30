package cn.fleet.app.rpglema.dal.mysql.lineage;

import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageProjectionManifestDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RpglemaLineageProjectionManifestMapper extends BaseMapperX<RpglemaLineageProjectionManifestDO> {
    default RpglemaLineageProjectionManifestDO selectByTaskId(Long taskId) {
        return selectOne(new LambdaQueryWrapperX<RpglemaLineageProjectionManifestDO>()
                .eq(RpglemaLineageProjectionManifestDO::getTaskId, taskId));
    }
}
