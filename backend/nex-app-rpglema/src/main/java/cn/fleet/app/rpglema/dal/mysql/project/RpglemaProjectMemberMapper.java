package cn.fleet.app.rpglema.dal.mysql.project;

import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectMemberDO;
import cn.fleet.framework.mybatis.core.mapper.BaseMapperX;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface RpglemaProjectMemberMapper extends BaseMapperX<RpglemaProjectMemberDO> {

    @Select("""
            SELECT id FROM rpglema_project_member
            WHERE tenant_id = #{tenantId} AND project_id = #{projectId}
              AND user_id = #{userId} AND deleted = 1
            """)
    Long selectRemovedId(@Param("tenantId") Long tenantId, @Param("projectId") Long projectId,
                         @Param("userId") Long userId);

    @Update("""
            UPDATE rpglema_project_member
            SET deleted = 0, project_role = #{member.projectRole}, enabled = #{member.enabled},
                remark = #{member.remark,jdbcType=VARCHAR}, updater = #{member.updater},
                update_time = CURRENT_TIMESTAMP
            WHERE tenant_id = #{member.tenantId} AND project_id = #{member.projectId}
              AND user_id = #{member.userId} AND id = #{member.id} AND deleted = 1
            """)
    int restoreRemoved(@Param("member") RpglemaProjectMemberDO member);

    default RpglemaProjectMemberDO selectByProjectIdAndUserId(Long projectId, Long userId) {
        return selectOne(new LambdaQueryWrapperX<RpglemaProjectMemberDO>()
                .eq(RpglemaProjectMemberDO::getProjectId, projectId)
                .eq(RpglemaProjectMemberDO::getUserId, userId));
    }

    default List<RpglemaProjectMemberDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<RpglemaProjectMemberDO>()
                .eq(RpglemaProjectMemberDO::getProjectId, projectId)
                .orderByDesc(RpglemaProjectMemberDO::getId));
    }

    default List<RpglemaProjectMemberDO> selectEnabledListByUserId(Long userId) {
        return selectList(new LambdaQueryWrapperX<RpglemaProjectMemberDO>()
                .eq(RpglemaProjectMemberDO::getUserId, userId)
                .eq(RpglemaProjectMemberDO::getEnabled, true));
    }

}
