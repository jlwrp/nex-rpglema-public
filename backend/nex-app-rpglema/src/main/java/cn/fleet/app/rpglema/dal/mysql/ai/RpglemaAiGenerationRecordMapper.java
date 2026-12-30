package cn.fleet.app.rpglema.dal.mysql.ai;

import cn.fleet.app.rpglema.dal.dataobject.ai.RpglemaAiGenerationRecordDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaAiGenerationRecordMapper extends BaseMapperX<RpglemaAiGenerationRecordDO> {
    default List<RpglemaAiGenerationRecordDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaAiGenerationRecordDO>()
                .eq(RpglemaAiGenerationRecordDO::getTaskId, taskId)
                .orderByDesc(RpglemaAiGenerationRecordDO::getId));
    }
}
