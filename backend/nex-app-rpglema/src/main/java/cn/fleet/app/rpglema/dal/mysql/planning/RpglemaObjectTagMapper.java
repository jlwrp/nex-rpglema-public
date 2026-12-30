package cn.fleet.app.rpglema.dal.mysql.planning;

import cn.fleet.app.rpglema.dal.dataobject.planning.RpglemaObjectTagDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.common.pojo.PageParam;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaObjectTagMapper extends BaseMapperX<RpglemaObjectTagDO> {
    default List<RpglemaObjectTagDO> selectListByTaskId(Long projectId, Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaObjectTagDO>()
                .eq(RpglemaObjectTagDO::getProjectId, projectId)
                .eq(RpglemaObjectTagDO::getTaskId, taskId)
                .orderByAsc(RpglemaObjectTagDO::getObjectType)
                .orderByAsc(RpglemaObjectTagDO::getObjectName)
                .orderByAsc(RpglemaObjectTagDO::getId));
    }
    default PageResult<RpglemaObjectTagDO> selectPageByTaskId(Long projectId, Long taskId, PageParam page) {
        return selectPage(page, new LambdaQueryWrapperX<RpglemaObjectTagDO>()
                .eq(RpglemaObjectTagDO::getProjectId, projectId)
                .eq(RpglemaObjectTagDO::getTaskId, taskId)
                .orderByAsc(RpglemaObjectTagDO::getObjectType)
                .orderByAsc(RpglemaObjectTagDO::getObjectName)
                .orderByAsc(RpglemaObjectTagDO::getId));
    }
}
