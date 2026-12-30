package cn.fleet.app.rpglema.dal.mysql.project;

import cn.fleet.app.rpglema.controller.admin.project.vo.RpglemaProjectPageReqVO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;

@Mapper
public interface RpglemaProjectMapper extends BaseMapperX<RpglemaProjectDO> {

    @Select("SELECT * FROM rpglema_project WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    RpglemaProjectDO selectByIdForUpdate(Long id);

    default RpglemaProjectDO selectByProjectCode(String projectCode) {
        return selectOne(RpglemaProjectDO::getProjectCode, projectCode);
    }

    default PageResult<RpglemaProjectDO> selectProjectPage(RpglemaProjectPageReqVO request,
                                                            Collection<Long> projectIds) {
        LambdaQueryWrapperX<RpglemaProjectDO> query = new LambdaQueryWrapperX<RpglemaProjectDO>()
                .inIfPresent(RpglemaProjectDO::getId, projectIds)
                .eqIfPresent(RpglemaProjectDO::getProjectStatus, request.getProjectStatus())
                .eqIfPresent(RpglemaProjectDO::getSourceOrigin, request.getSourceOrigin());
        if (request.getKeyword() != null && !request.getKeyword().isBlank()) {
            query.and(wrapper -> wrapper.like(RpglemaProjectDO::getProjectCode, request.getKeyword().trim())
                    .or().like(RpglemaProjectDO::getProjectName, request.getKeyword().trim()));
        }
        return selectPage(request, query.orderByDesc(RpglemaProjectDO::getId));
    }

}
