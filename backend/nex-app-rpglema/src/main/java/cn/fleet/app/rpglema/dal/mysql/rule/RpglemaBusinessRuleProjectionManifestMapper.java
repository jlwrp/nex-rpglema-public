package cn.fleet.app.rpglema.dal.mysql.rule;

import cn.fleet.app.rpglema.dal.dataobject.rule.RpglemaBusinessRuleProjectionManifestDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RpglemaBusinessRuleProjectionManifestMapper
        extends BaseMapperX<RpglemaBusinessRuleProjectionManifestDO> {
    default RpglemaBusinessRuleProjectionManifestDO selectByTaskId(Long taskId) {
        return selectOne(RpglemaBusinessRuleProjectionManifestDO::getTaskId, taskId);
    }
}
