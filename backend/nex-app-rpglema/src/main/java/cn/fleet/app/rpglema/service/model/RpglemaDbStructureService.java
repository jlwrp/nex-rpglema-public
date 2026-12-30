package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.*;
import cn.fleet.app.rpglema.controller.admin.relation.vo.RpglemaDbFileRelationRespVO;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaDbFileRelationDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.util.object.BeanUtils;
import cn.fleet.framework.tenant.core.context.TenantContextHolder;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;
import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.MODEL_RESULT_NOT_EXISTS;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
public class RpglemaDbStructureService {
    @Resource private RpglemaProjectService projectService;
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaDbFileModelMapper modelMapper;
    @Resource private RpglemaDbFieldModelMapper fieldMapper;
    @Resource private RpglemaDbFileRelationMapper relationMapper;
    @Resource private RpglemaRelationProjectionManifestMapper manifestMapper;
    @Resource private RpglemaModelQueryService modelService;

    public RpglemaDbStructurePageRespVO page(Long projectId, RpglemaDbStructurePageReqVO request, Long userId) {
        projectService.getProject(projectId, userId);
        Long taskId = request.getTaskId(), tenantId = TenantContextHolder.getTenantId();
        var task = taskMapper.selectById(taskId);
        if (task == null || !projectId.equals(task.getProjectId())
                || !Set.of("SUCCESS", "PARTIAL").contains(task.getTaskStatus())) throw exception(MODEL_RESULT_NOT_EXISTS);
        var manifest = manifestMapper.selectByTaskId(taskId);
        boolean available = manifest != null && projectId.equals(manifest.getProjectId())
                && taskId.equals(manifest.getTaskId()) && "COMPLETED".equals(manifest.getProjectionStatus());
        if (request.getParentPfId() != null) {
            if (!available) throw exception(MODEL_RESULT_NOT_EXISTS);
            var parent = modelService.getDbFile(projectId, request.getParentPfId(), taskId, userId);
            if (!"DDS_PF".equals(parent.getObjectType())) throw exception(MODEL_RESULT_NOT_EXISTS);
            request.setView("LF");
        }
        var query = RpglemaDbStructureQueries.models(projectId, taskId, tenantId, request.getView(),
                request.getParentPfId(), request.getKeyword(), available).orderByAsc("object_name", "source_file_id", "id");
        var page = modelMapper.selectPage(request, query);
        List<RpglemaDbStructureRowRespVO> rows = page.getList().stream().map(model -> {
            if (!projectId.equals(model.getProjectId()) || !taskId.equals(model.getTaskId())) throw exception(MODEL_RESULT_NOT_EXISTS);
            return BeanUtils.toBean(model, RpglemaDbStructureRowRespVO.class);
        }).toList();
        if (available && !rows.isEmpty()) decorate(projectId, taskId, rows);
        else rows.forEach(row -> row.setNeedsReview("DDS_LF".equals(row.getObjectType())));
        RpglemaDbStructurePageRespVO result = new RpglemaDbStructurePageRespVO();
        result.setList(rows); result.setTotal(page.getTotal()); result.setRelationsAvailable(available);
        result.setPfCount(modelMapper.selectCount(RpglemaDbStructureQueries.models(projectId, taskId, tenantId, "PF", null, null, available)));
        result.setLfCount(modelMapper.selectCount(RpglemaDbStructureQueries.models(projectId, taskId, tenantId, "LF", null, null, available)));
        result.setAttentionCount(modelMapper.selectCount(RpglemaDbStructureQueries.models(projectId, taskId, tenantId, "ATTENTION", null, null, available)));
        return result;
    }

    private void decorate(Long projectId, Long taskId, List<RpglemaDbStructureRowRespVO> rows) {
        boolean pf = "DDS_PF".equals(rows.getFirst().getObjectType());
        var ids = rows.stream().map(RpglemaDbStructureRowRespVO::getId).toList();
        var query = new QueryWrapper<RpglemaDbFileRelationDO>().eq("project_id", projectId).eq("task_id", taskId)
                .eq("relation_type", "LF_BASED_ON_PF").in(pf ? "target_db_file_id" : "source_db_file_id", ids)
                .orderByAsc("source_db_file_id", "fact_ordinal", "id");
        var relations = relationMapper.selectList(query).stream()
                .filter(r -> projectId.equals(r.getProjectId()) && taskId.equals(r.getTaskId())).toList();
        if (pf) {
            var sourceIds = relations.stream().filter(r -> "RESOLVED".equals(r.getResolutionStatus()))
                    .map(RpglemaDbFileRelationDO::getSourceDbFileId).filter(Objects::nonNull).collect(Collectors.toSet());
            Set<Long> validLf = validModels(projectId, taskId, sourceIds, "DDS_LF");
            for (var row : rows) row.setAssociatedLfCount(relations.stream()
                    .filter(r -> row.getId().equals(r.getTargetDbFileId()) && "RESOLVED".equals(r.getResolutionStatus())
                            && validLf.contains(r.getSourceDbFileId()))
                    .map(RpglemaDbFileRelationDO::getSourceDbFileId).distinct().count());
        } else {
            var targetIds = relations.stream().map(RpglemaDbFileRelationDO::getTargetDbFileId)
                    .filter(Objects::nonNull).collect(Collectors.toSet());
            var validPf = validModels(projectId, taskId, targetIds, "DDS_PF");
            var bySource = relations.stream().collect(Collectors.groupingBy(RpglemaDbFileRelationDO::getSourceDbFileId));
            var keys = fieldMapper.selectList(new QueryWrapper<RpglemaDbFieldModelDO>()
                    .eq("project_id", projectId).eq("task_id", taskId).eq("key_flag", true).in("db_file_id", ids)
                    .orderByAsc("db_file_id", "ordinal_position", "id"));
            for (var row : rows) {
                var bases = bySource.getOrDefault(row.getId(), List.of());
                row.setBaseRelations(BeanUtils.toBean(bases, RpglemaDbFileRelationRespVO.class));
                row.setResolvedBaseCount((int) bases.stream().filter(r -> valid(r, validPf))
                        .map(RpglemaDbFileRelationDO::getTargetDbFileId).distinct().count());
                row.setNeedsReview(bases.isEmpty() || bases.stream().anyMatch(r -> !valid(r, validPf)));
                row.setAccessKeys(BeanUtils.toBean(keys.stream().filter(key -> row.getId().equals(key.getDbFileId())
                        && projectId.equals(key.getProjectId()) && taskId.equals(key.getTaskId())).toList(), RpglemaDbFieldModelRespVO.class));
            }
        }
    }
    private boolean valid(RpglemaDbFileRelationDO relation, Set<Long> targets) {
        return "RESOLVED".equals(relation.getResolutionStatus()) && relation.getTargetDbFileId() != null
                && targets.contains(relation.getTargetDbFileId());
    }
    private Set<Long> validModels(Long projectId, Long taskId, Set<Long> ids, String type) {
        if (ids.isEmpty()) return Set.of();
        return modelMapper.selectList(new QueryWrapper<RpglemaDbFileModelDO>().eq("project_id", projectId)
                        .eq("task_id", taskId).eq("object_type", type).in("id", ids)).stream()
                .filter(m -> projectId.equals(m.getProjectId()) && taskId.equals(m.getTaskId()) && type.equals(m.getObjectType()))
                .map(RpglemaDbFileModelDO::getId).collect(Collectors.toSet());
    }
}
