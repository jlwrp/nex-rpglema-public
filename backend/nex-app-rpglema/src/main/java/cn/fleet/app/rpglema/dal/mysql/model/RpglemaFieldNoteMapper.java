package cn.fleet.app.rpglema.dal.mysql.model;

import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaFieldNoteDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RpglemaFieldNoteMapper extends BaseMapperX<RpglemaFieldNoteDO> {
    default RpglemaFieldNoteDO latest(Long projectId, Long taskId, Long fieldId) {
        return selectOne(new LambdaQueryWrapperX<RpglemaFieldNoteDO>()
                .eq(RpglemaFieldNoteDO::getProjectId, projectId).eq(RpglemaFieldNoteDO::getTaskId, taskId)
                .eq(RpglemaFieldNoteDO::getFieldId, fieldId).orderByDesc(RpglemaFieldNoteDO::getRevision).last("LIMIT 1"));
    }
}
