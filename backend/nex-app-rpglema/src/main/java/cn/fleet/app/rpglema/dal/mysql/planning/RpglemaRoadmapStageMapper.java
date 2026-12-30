package cn.fleet.app.rpglema.dal.mysql.planning;

import cn.fleet.app.rpglema.dal.dataobject.planning.RpglemaRoadmapStageDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaRoadmapStageMapper extends BaseMapperX<RpglemaRoadmapStageDO> {
    default List<RpglemaRoadmapStageDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaRoadmapStageDO>()
                .eq(RpglemaRoadmapStageDO::getTaskId, taskId)
                .orderByAsc(RpglemaRoadmapStageDO::getStageNo));
    }
}
