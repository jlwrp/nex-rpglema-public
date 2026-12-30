package cn.fleet.app.rpglema.dal.mysql.report;

import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaCallRelationDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaDbFileRelationDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaFileAccessRelationDO;
import cn.fleet.app.rpglema.dal.dataobject.report.RpglemaReportAggregateRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface RpglemaReportFactMapper {

    @Select("SELECT COUNT(*) FROM rpglema_copy_relation WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0")
    long countCopies(@Param("projectId") Long projectId, @Param("taskId") Long taskId);

    @Select("SELECT COUNT(*) FROM rpglema_call_relation WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0")
    long countCalls(@Param("projectId") Long projectId, @Param("taskId") Long taskId);

    @Select("SELECT COUNT(*) FROM rpglema_file_access_relation WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0")
    long countFileAccesses(@Param("projectId") Long projectId, @Param("taskId") Long taskId);

    @Select("SELECT COUNT(*) FROM rpglema_db_file_relation WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0")
    long countDbFileRelations(@Param("projectId") Long projectId, @Param("taskId") Long taskId);

    @Select("""
            SELECT resolution_status AS dimension_one, COUNT(*) AS row_count
            FROM rpglema_copy_relation
            WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0
            GROUP BY resolution_status ORDER BY resolution_status
            """)
    List<RpglemaReportAggregateRow> groupCopyResolution(@Param("projectId") Long projectId,
                                                        @Param("taskId") Long taskId);

    @Select("""
            SELECT resolution_status AS dimension_one, COUNT(*) AS row_count
            FROM rpglema_call_relation
            WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0
            GROUP BY resolution_status ORDER BY resolution_status
            """)
    List<RpglemaReportAggregateRow> groupCallResolution(@Param("projectId") Long projectId,
                                                        @Param("taskId") Long taskId);

    @Select("""
            SELECT resolution_status AS dimension_one, COUNT(*) AS row_count
            FROM rpglema_file_access_relation
            WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0
            GROUP BY resolution_status ORDER BY resolution_status
            """)
    List<RpglemaReportAggregateRow> groupFileAccessResolution(@Param("projectId") Long projectId,
                                                              @Param("taskId") Long taskId);

    @Select("""
            SELECT resolution_status AS dimension_one, COUNT(*) AS row_count
            FROM rpglema_db_file_relation
            WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0
            GROUP BY resolution_status ORDER BY resolution_status
            """)
    List<RpglemaReportAggregateRow> groupDbFileResolution(@Param("projectId") Long projectId,
                                                          @Param("taskId") Long taskId);

    @Select("""
            SELECT call_type AS dimension_one, COUNT(*) AS row_count
            FROM rpglema_call_relation
            WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0
            GROUP BY call_type ORDER BY call_type
            """)
    List<RpglemaReportAggregateRow> groupCallType(@Param("projectId") Long projectId,
                                                  @Param("taskId") Long taskId);

    @Select("""
            SELECT access_type AS dimension_one, operation AS dimension_two, COUNT(*) AS row_count
            FROM rpglema_file_access_relation
            WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0
            GROUP BY access_type, operation ORDER BY access_type, operation
            """)
    List<RpglemaReportAggregateRow> groupAccessTypeOperation(@Param("projectId") Long projectId,
                                                             @Param("taskId") Long taskId);

    @Select("""
            SELECT * FROM rpglema_call_relation
            WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0
            ORDER BY source_file_id, parse_result_id, fact_ordinal, id LIMIT #{limit}
            """)
    List<RpglemaCallRelationDO> selectCallEvidence(@Param("projectId") Long projectId,
                                                   @Param("taskId") Long taskId,
                                                   @Param("limit") int limit);

    @Select("""
            SELECT * FROM rpglema_file_access_relation
            WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0
            ORDER BY source_file_id, parse_result_id, fact_ordinal, id LIMIT #{limit}
            """)
    List<RpglemaFileAccessRelationDO> selectFileAccessEvidence(@Param("projectId") Long projectId,
                                                               @Param("taskId") Long taskId,
                                                               @Param("limit") int limit);

    @Select("""
            SELECT * FROM rpglema_db_file_relation
            WHERE project_id = #{projectId} AND task_id = #{taskId} AND deleted = 0
            ORDER BY source_file_id, parse_result_id, fact_ordinal, id LIMIT #{limit}
            """)
    List<RpglemaDbFileRelationDO> selectDbFileEvidence(@Param("projectId") Long projectId,
                                                       @Param("taskId") Long taskId,
                                                       @Param("limit") int limit);
}
