package cn.fleet.app.rpglema.dal.mysql.analysis;

import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaSourceParseResultMapper extends BaseMapperX<RpglemaSourceParseResultDO> {
    default List<RpglemaSourceParseResultDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaSourceParseResultDO>()
                .eq(RpglemaSourceParseResultDO::getTaskId, taskId)
                .orderByAsc(RpglemaSourceParseResultDO::getSourceFileId));
    }
}
