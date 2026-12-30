package cn.fleet.app.rpglema.dal.mysql.risk;

import cn.fleet.app.rpglema.dal.dataobject.risk.RpglemaRiskProjectionManifestDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RpglemaRiskProjectionManifestMapper extends BaseMapperX<RpglemaRiskProjectionManifestDO> {
    default RpglemaRiskProjectionManifestDO selectByTaskId(Long taskId) {
        return selectOne(RpglemaRiskProjectionManifestDO::getTaskId, taskId);
    }
}
