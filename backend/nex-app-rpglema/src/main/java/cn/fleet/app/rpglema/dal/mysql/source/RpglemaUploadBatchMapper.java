package cn.fleet.app.rpglema.dal.mysql.source;

import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaUploadBatchDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface RpglemaUploadBatchMapper extends BaseMapperX<RpglemaUploadBatchDO> {

    default List<RpglemaUploadBatchDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<RpglemaUploadBatchDO>()
                .eq(RpglemaUploadBatchDO::getProjectId, projectId)
                .orderByDesc(RpglemaUploadBatchDO::getId));
    }

}
