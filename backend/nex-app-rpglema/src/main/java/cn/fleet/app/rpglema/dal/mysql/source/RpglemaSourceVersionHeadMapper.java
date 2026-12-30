package cn.fleet.app.rpglema.dal.mysql.source;

import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceVersionHeadDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RpglemaSourceVersionHeadMapper extends BaseMapperX<RpglemaSourceVersionHeadDO> {
    default RpglemaSourceVersionHeadDO selectByProject(Long projectId) {
        return selectOne(RpglemaSourceVersionHeadDO::getProjectId, projectId);
    }
}
