package cn.fleet.app.rpglema.dal.mysql.planning;

import cn.fleet.app.rpglema.dal.dataobject.planning.RpglemaTestSuggestionDO;
import cn.fleet.framework.common.pojo.PageParam;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaTestSuggestionMapper extends BaseMapperX<RpglemaTestSuggestionDO> {
    default List<RpglemaTestSuggestionDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaTestSuggestionDO>()
                .eq(RpglemaTestSuggestionDO::getTaskId, taskId)
                .orderByAsc(RpglemaTestSuggestionDO::getCaseType)
                .orderByAsc(RpglemaTestSuggestionDO::getId));
    }

    default RpglemaTestSuggestionDO selectByCaseNo(String caseNo) {
        return selectOne(RpglemaTestSuggestionDO::getCaseNo, caseNo);
    }
    default PageResult<RpglemaTestSuggestionDO> selectPageByTaskId(Long taskId, PageParam page) {
        return selectPage(page, new LambdaQueryWrapperX<RpglemaTestSuggestionDO>()
                .eq(RpglemaTestSuggestionDO::getTaskId, taskId)
                .orderByAsc(RpglemaTestSuggestionDO::getCaseType)
                .orderByAsc(RpglemaTestSuggestionDO::getId));
    }
}
