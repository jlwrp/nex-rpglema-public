package cn.fleet.app.rpglema.dal.mysql.source;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceImportJobDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;
import java.util.List;
@Mapper
public interface RpglemaSourceImportJobMapper extends BaseMapperX<RpglemaSourceImportJobDO> {
    default List<RpglemaSourceImportJobDO> selectByProject(Long projectId) {
        return selectList(new LambdaQueryWrapperX<RpglemaSourceImportJobDO>()
                .eq(RpglemaSourceImportJobDO::getProjectId,projectId).orderByDesc(RpglemaSourceImportJobDO::getId));
    }
}
