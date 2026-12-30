package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaDbFileRelationDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.service.analysis.*;
import cn.fleet.framework.common.util.json.JsonUtils;
import cn.fleet.framework.common.util.object.BeanUtils;
import cn.fleet.module.system.api.permission.PermissionApi;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;

/** Read-time defaults, never copied into immutable LF facts or manual overlays. */
@Service
public class RpglemaLfDocumentationService {
    @Resource private RpglemaDbFileModelMapper files;
    @Resource private RpglemaDbFieldModelMapper fields;
    @Resource private RpglemaDbFileRelationMapper relations;
    @Resource private RpglemaRelationProjectionManifestMapper manifests;
    @Resource private RpglemaSourceParseResultMapper snapshots;
    @Resource private RpglemaDdsDocumentationService documentation;
    @Resource private PermissionApi permissions;

    public void inherit(List<RpglemaDbFieldModelRespVO> rows, Long userId) {
        if (rows.isEmpty()) return;
        boolean allowed = userId != null && permissions.hasAnyPermissions(userId, "rpglema:relation:query");
        var groups = rows.stream().collect(Collectors.groupingBy(r -> new Scope(r.getProjectId(), r.getTaskId())));
        groups.forEach((scope, group) -> inherit(scope, group, allowed));
    }
    private void inherit(Scope scope, List<RpglemaDbFieldModelRespVO> rows, boolean allowed) {
        var lfFiles = files.selectList(new QueryWrapper<RpglemaDbFileModelDO>().eq("project_id", scope.project)
                .eq("task_id", scope.task).eq("object_type", "DDS_LF").in("id", rows.stream().map(RpglemaDbFieldModelRespVO::getDbFileId).distinct().toList()));
        var lfById = lfFiles.stream().filter(f -> scope.matches(f.getProjectId(), f.getTaskId()) && "DDS_LF".equals(f.getObjectType()))
                .collect(Collectors.toMap(RpglemaDbFileModelDO::getId, f -> f));
        var lfRows = rows.stream().filter(r -> lfById.containsKey(r.getDbFileId())).toList();
        if (lfRows.isEmpty()) return;
        lfRows.forEach(r -> r.setInheritanceStatus(allowed ? "HISTORICAL_OR_UNAVAILABLE" : "RELATION_PERMISSION_REQUIRED"));
        if (!allowed) return;
        var manifest = manifests.selectByTaskId(scope.task);
        if (manifest == null || !scope.matches(manifest.getProjectId(), manifest.getTaskId()) || !"COMPLETED".equals(manifest.getProjectionStatus())) {
            lfRows.forEach(r -> r.setInheritanceStatus("RELATIONS_UNAVAILABLE")); return;
        }
        Map<Long, RpglemaLightParseResult> parsed = new HashMap<>();
        for (var snapshot : snapshots.selectByIds(lfFiles.stream().map(RpglemaDbFileModelDO::getParseResultId).distinct().toList())) {
            var parent = lfFiles.stream().filter(f -> Objects.equals(f.getParseResultId(), snapshot.getId())).findFirst().orElse(null);
            if (parent != null && validSnapshot(scope, parent, snapshot)) parsed.put(parent.getId(), JsonUtils.parseObject(snapshot.getResultJson(), RpglemaLightParseResult.class));
        }
        var edges = relations.selectList(new QueryWrapper<RpglemaDbFileRelationDO>().eq("project_id", scope.project).eq("task_id", scope.task)
                .eq("relation_type", "LF_BASED_ON_PF").in("source_db_file_id", lfById.keySet()));
        var targetIds = edges.stream().filter(e -> scope.matches(e.getProjectId(), e.getTaskId()) && "RESOLVED".equals(e.getResolutionStatus()))
                .map(RpglemaDbFileRelationDO::getTargetDbFileId).filter(Objects::nonNull).distinct().toList();
        Map<Long, RpglemaDbFileModelDO> pfFiles = new HashMap<>();
        if (!targetIds.isEmpty()) for (var pf : files.selectList(new QueryWrapper<RpglemaDbFileModelDO>().eq("project_id", scope.project).eq("task_id", scope.task)
                .eq("object_type", "DDS_PF").in("id", targetIds)))
            if (scope.matches(pf.getProjectId(), pf.getTaskId()) && "DDS_PF".equals(pf.getObjectType())) pfFiles.put(pf.getId(), pf);
        var neededNames = parsed.values().stream().flatMap(p -> p.getFields().stream()).map(RpglemaLightParseResult.DdsField::getOrigin)
                .filter(Objects::nonNull).map(RpglemaLightParseResult.LfFieldOrigin::getPhysicalFieldName).filter(Objects::nonNull).distinct().toList();
        List<RpglemaDbFieldModelRespVO> pfFields = new ArrayList<>();
        if (!pfFiles.isEmpty() && !neededNames.isEmpty()) for (var field : fields.selectList(new QueryWrapper<RpglemaDbFieldModelDO>().eq("project_id", scope.project).eq("task_id", scope.task).in("db_file_id", pfFiles.keySet()).in("field_name", neededNames))) {
            var pf = pfFiles.get(field.getDbFileId());
            if (pf != null && scope.matches(field.getProjectId(), field.getTaskId()) && Objects.equals(field.getParseResultId(), pf.getParseResultId())
                    && Objects.equals(field.getParserVersion(), pf.getParserVersion()) && Objects.equals(field.getSourceFileId(), pf.getSourceFileId()) && Objects.equals(field.getSourceChecksum(), pf.getSourceChecksum()))
                pfFields.add(BeanUtils.toBean(field, RpglemaDbFieldModelRespVO.class));
        }
        documentation.fields(pfFields);
        for (var row : lfRows) {
            var lf = lfById.get(row.getDbFileId()); var source = parsed.get(lf.getId());
            if (source == null || !Objects.equals(row.getParserVersion(), lf.getParserVersion()) || !Objects.equals(row.getParseResultId(), lf.getParseResultId()) || !Objects.equals(row.getSourceFileId(), lf.getSourceFileId())
                    || !Objects.equals(row.getSourceChecksum(), lf.getSourceChecksum()) || row.getOrdinalPosition() == null
                    || row.getOrdinalPosition() < 1 || row.getOrdinalPosition() > source.getFields().size()) continue;
            var fact = source.getFields().get(row.getOrdinalPosition() - 1);
            if (!Objects.equals(fact.getName(), row.getFieldName()) || !Objects.equals(fact.getRecordFormat(), row.getRecordFormat()) || !Objects.equals(fact.getLine(), row.getSourceLine())) continue;
            var origin = fact.getOrigin(); row.setFieldOrigin(origin);
            if (origin == null) continue;
            if (!Set.of("DIRECT", "RENAME").contains(origin.getKind())) { row.setInheritanceStatus(origin.getKind()); continue; }
            Set<Long> targets = new HashSet<>(); boolean blocked = origin.getBaseOrdinals().isEmpty();
            for (int ordinal : origin.getBaseOrdinals()) {
                if (ordinal < 1 || ordinal > source.getBasedOnFiles().size()) { blocked = true; break; }
                var ref = source.getBasedOnFiles().get(ordinal - 1);
                var matches = edges.stream().filter(e -> scope.matches(e.getProjectId(), e.getTaskId()) && "LF_BASED_ON_PF".equals(e.getRelationType())
                        && Objects.equals(lf.getId(), e.getSourceDbFileId()) && Objects.equals(ordinal, e.getFactOrdinal())
                        && Objects.equals(e.getSourceFileId(), lf.getSourceFileId()) && Objects.equals(e.getParseResultId(), lf.getParseResultId())
                        && Objects.equals(e.getSourceChecksum(), lf.getSourceChecksum()) && Objects.equals(e.getReferenceName(), ref.getName()) && Objects.equals(e.getSourceLine(), ref.getLine())).toList();
                if (matches.size() != 1 || !"RESOLVED".equals(matches.getFirst().getResolutionStatus())) { blocked = true; break; }
                var edge = matches.getFirst(); var pf = pfFiles.get(edge.getTargetDbFileId());
                if (pf == null || !Objects.equals(edge.getTargetSourceFileId(), pf.getSourceFileId()) || !Objects.equals(edge.getTargetParseResultId(), pf.getParseResultId())
                        || !Objects.equals(edge.getTargetSourceChecksum(), pf.getSourceChecksum())) { blocked = true; break; }
                targets.add(pf.getId());
            }
            if (blocked) { row.setInheritanceStatus("BASE_UNRESOLVED"); continue; }
            var candidates = pfFields.stream().filter(f -> targets.contains(f.getDbFileId()) && Objects.equals(f.getFieldName(), origin.getPhysicalFieldName())).toList();
            if (candidates.size() != 1) { row.setInheritanceStatus(candidates.isEmpty() ? "FIELD_NOT_FOUND" : "AMBIGUOUS"); continue; }
            var inherited = candidates.getFirst(); var pf = pfFiles.get(inherited.getDbFileId());
            apply(row, pf, inherited);
        }
    }
    private boolean validSnapshot(Scope scope, RpglemaDbFileModelDO file, RpglemaSourceParseResultDO s) {
        return scope.matches(s.getProjectId(), s.getTaskId()) && Set.of("LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(s.getParserVersion()) && "SUCCESS".equals(s.getParseStatus())
                && "DDS_LF".equals(s.getObjectType()) && Objects.equals(file.getObjectName(), s.getObjectName()) && Objects.equals(file.getParserVersion(), s.getParserVersion())
                && Objects.equals(file.getSourceFileId(), s.getSourceFileId()) && Objects.equals(file.getSourceChecksum(), s.getSourceChecksum()) && RpglemaParserSnapshots.valid(s);
    }
    static void apply(RpglemaDbFieldModelRespVO row, RpglemaDbFileModelDO pf, RpglemaDbFieldModelRespVO base) {
        String label = "PF " + pf.getObjectName() + " · " + base.getFieldName();
        row.setInheritedDbFileId(pf.getId()); row.setInheritedObjectName(pf.getObjectName()); row.setInheritedFieldName(base.getFieldName());
        row.setInheritedRecordFormat(base.getRecordFormat()); row.setInheritedSourceLine(base.getSourceLine()); row.setInheritedEvidence(base.getDescriptionEvidence());
        row.setInheritanceStatus("RESOLVED");
        if ((row.getFieldOrigin() == null || !row.getFieldOrigin().isColumnHeadingDeclared()) && (row.getColumnHeadings() == null || row.getColumnHeadings().isEmpty()) && base.getColumnHeadings() != null && !base.getColumnHeadings().isEmpty()) {
            row.setColumnHeadings(base.getColumnHeadings()); row.setColumnHeading(base.getColumnHeading()); row.getMetadataSources().put("columnHeading", label + " COLHDG");
        }
        if ((row.getFieldOrigin() == null || !row.getFieldOrigin().isTextDeclared()) && row.getFieldText() == null && base.getFieldText() != null) { row.setFieldText(base.getFieldText()); row.getMetadataSources().put("fieldText", label + " TEXT"); }
        if (!row.isNoteOverridden() && row.getSourceComment() == null && (base.getEffectiveNote() != null || base.isNoteOverridden())) {
            row.setEffectiveNote(base.getEffectiveNote()); row.getMetadataSources().put("effectiveNote", label + (base.isNoteOverridden() ? " 人工说明" : " 尾随注释"));
        }
    }
    private record Scope(Long project, Long task) { boolean matches(Long p, Long t) { return Objects.equals(project, p) && Objects.equals(task, t); } }
}
