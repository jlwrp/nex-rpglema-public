package cn.fleet.app.rpglema.dal.mysql.model;

import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

/** Bound subqueries retain tenant, project, task, deletion and PF/LF type boundaries. */
public final class RpglemaDbStructureQueries {
    private RpglemaDbStructureQueries() {}
    public static QueryWrapper<RpglemaDbFileModelDO> models(Long projectId, Long taskId, Long tenantId,
            String view, Long parentPfId, String keyword, boolean available) {
        if (tenantId == null) throw new IllegalStateException("Tenant context required");
        QueryWrapper<RpglemaDbFileModelDO> query = new QueryWrapper<RpglemaDbFileModelDO>()
                .eq("project_id", projectId).eq("task_id", taskId).eq("tenant_id", tenantId)
                .eq("object_type", "PF".equals(view) ? "DDS_PF" : "DDS_LF");
        if (keyword != null && !keyword.isBlank()) query.like("object_name", keyword.trim()
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_"));
        String scope = "r.source_db_file_id=rpglema_db_file_model.id AND r.project_id={0}"
                + " AND r.task_id={1} AND r.tenant_id={2} AND r.deleted=0 AND r.relation_type='LF_BASED_ON_PF'";
        String validTarget = "EXISTS (SELECT 1 FROM rpglema_db_file_model p WHERE p.id=r.target_db_file_id"
                + " AND p.project_id=r.project_id AND p.task_id=r.task_id AND p.tenant_id=r.tenant_id"
                + " AND p.deleted=0 AND p.object_type='DDS_PF')";
        if (parentPfId != null) {
            query.apply("EXISTS (SELECT 1 FROM rpglema_db_file_relation r WHERE " + scope
                    + " AND r.resolution_status='RESOLVED' AND r.target_db_file_id={3} AND " + validTarget + ")",
                    projectId, taskId, tenantId, parentPfId);
        } else if ("ATTENTION".equals(view) && available) {
            query.apply("(NOT EXISTS (SELECT 1 FROM rpglema_db_file_relation r WHERE " + scope + ")"
                    + " OR EXISTS (SELECT 1 FROM rpglema_db_file_relation r WHERE " + scope
                    + " AND (r.resolution_status IS NULL OR r.resolution_status<>'RESOLVED' OR NOT " + validTarget + ")))",
                    projectId, taskId, tenantId);
        }
        return query;
    }
}
