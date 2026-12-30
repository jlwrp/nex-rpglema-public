package cn.fleet.app.rpglema.dal.mysql.planning;

import cn.fleet.app.rpglema.dal.dataobject.planning.RpglemaMigrationSuggestionDO;
import cn.fleet.framework.common.pojo.PageParam;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaMigrationSuggestionMapper extends BaseMapperX<RpglemaMigrationSuggestionDO> {
    default List<RpglemaMigrationSuggestionDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaMigrationSuggestionDO>()
                .eq(RpglemaMigrationSuggestionDO::getTaskId, taskId)
                .orderByAsc(RpglemaMigrationSuggestionDO::getTargetLayer)
                .orderByAsc(RpglemaMigrationSuggestionDO::getId));
    }

    default RpglemaMigrationSuggestionDO selectBySuggestionNo(String suggestionNo) {
        return selectOne(RpglemaMigrationSuggestionDO::getSuggestionNo, suggestionNo);
    }
    default PageResult<RpglemaMigrationSuggestionDO> selectPageByTaskId(Long taskId, PageParam page) {
        return selectPage(page, new LambdaQueryWrapperX<RpglemaMigrationSuggestionDO>()
                .eq(RpglemaMigrationSuggestionDO::getTaskId, taskId)
                .orderByAsc(RpglemaMigrationSuggestionDO::getTargetLayer)
                .orderByAsc(RpglemaMigrationSuggestionDO::getId));
    }
}
