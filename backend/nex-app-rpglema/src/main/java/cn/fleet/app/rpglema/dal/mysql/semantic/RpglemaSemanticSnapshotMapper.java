package cn.fleet.app.rpglema.dal.mysql.semantic;

import cn.fleet.app.rpglema.dal.dataobject.semantic.RpglemaSemanticSnapshotDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaSemanticSnapshotMapper extends BaseMapperX<RpglemaSemanticSnapshotDO> {
    default RpglemaSemanticSnapshotDO selectByTaskIdAndSourceFileId(Long taskId, Long sourceFileId) {
        return selectOne(new LambdaQueryWrapperX<RpglemaSemanticSnapshotDO>()
                .eq(RpglemaSemanticSnapshotDO::getTaskId, taskId)
                .eq(RpglemaSemanticSnapshotDO::getSourceFileId, sourceFileId));
    }

    default List<RpglemaSemanticSnapshotDO> selectListByTaskId(Long taskId) {
        return selectList(new LambdaQueryWrapperX<RpglemaSemanticSnapshotDO>()
                .eq(RpglemaSemanticSnapshotDO::getTaskId, taskId)
                .orderByAsc(RpglemaSemanticSnapshotDO::getSourceFileId));
    }
}
