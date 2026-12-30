package cn.fleet.app.rpglema.dal.mysql.planning;

import cn.fleet.app.rpglema.dal.dataobject.planning.RpglemaRoadmapItemDO;
import cn.fleet.framework.common.pojo.PageParam;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaRoadmapItemMapper extends BaseMapperX<RpglemaRoadmapItemDO> {
    default List<RpglemaRoadmapItemDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaRoadmapItemDO>()
                .eq(RpglemaRoadmapItemDO::getTaskId, taskId)
                .orderByAsc(RpglemaRoadmapItemDO::getStageId)
                .orderByAsc(RpglemaRoadmapItemDO::getId));
    }

    default RpglemaRoadmapItemDO selectByItemNo(String itemNo) {
        return selectOne(RpglemaRoadmapItemDO::getItemNo, itemNo);
    }
    default PageResult<RpglemaRoadmapItemDO> selectPageByTaskId(Long taskId, PageParam page) {
        return selectPage(page, new LambdaQueryWrapperX<RpglemaRoadmapItemDO>()
                .eq(RpglemaRoadmapItemDO::getTaskId, taskId)
                .orderByAsc(RpglemaRoadmapItemDO::getStageId)
                .orderByAsc(RpglemaRoadmapItemDO::getId));
    }
}
