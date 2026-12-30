package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaFieldNoteDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.service.analysis.*;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.util.json.JsonUtils;
import cn.fleet.framework.common.util.object.BeanUtils;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

/** Enriches only models already authorized by the model query service, from their own immutable snapshots. */
@Service
public class RpglemaDdsDocumentationService {
    @Resource private RpglemaSourceParseResultMapper snapshots;
    @Resource private RpglemaFieldNoteMapper notes;
    @Resource private RpglemaDbFieldModelMapper fields;
    @Resource private RpglemaModelQueryService models;
    @Resource private RpglemaProjectService projects;
    @Resource private cn.fleet.module.system.api.permission.PermissionApi permissions;

    public void files(List<? extends RpglemaDbFileModelRespVO> rows) {
        var cache = load(rows.stream().map(RpglemaDbFileModelRespVO::getParseResultId).toList());
        for (var row : rows) {
            var snapshot = cache.get(row.getParseResultId());
            var parsed = match(snapshot, row.getProjectId(), row.getTaskId(), row.getSourceFileId(), row.getParserVersion(), row.getSourceChecksum());
            row.setDescriptionStatus(parsed == null ? "HISTORICAL_OR_UNAVAILABLE" : "PARSED");
            if (parsed == null) continue;
            row.setRecordDescriptions(parsed.getRecordDescriptions());
            row.setFileDescription(String.join("；", parsed.getRecordDescriptions().stream()
                    .map(e -> parsed.getRecordFormats().size() > 1 ? e.getRecordFormat() + "：" + String.join(" ", e.getValues()) : String.join(" ", e.getValues())).toList()));
        }
    }

    public void fields(List<RpglemaDbFieldModelRespVO> rows) {
        var cache = load(rows.stream().map(RpglemaDbFieldModelRespVO::getParseResultId).toList());
        for (var row : rows) {
            var parsed = match(cache.get(row.getParseResultId()), row.getProjectId(), row.getTaskId(), row.getSourceFileId(), row.getParserVersion(), row.getSourceChecksum());
            row.setDescriptionStatus(parsed == null ? "HISTORICAL_OR_UNAVAILABLE" : "PARSED");
            if (parsed != null && row.getOrdinalPosition() != null && row.getOrdinalPosition() > 0 && row.getOrdinalPosition() <= parsed.getFields().size()) {
                var fact = parsed.getFields().get(row.getOrdinalPosition() - 1);
                if (Objects.equals(row.getFieldName(), fact.getName()) && Objects.equals(row.getRecordFormat(), fact.getRecordFormat()) && Objects.equals(row.getSourceLine(), fact.getLine())) {
                    row.setColumnHeadings(fact.getColumnHeadings());
                    row.setColumnHeading(String.join(" / ", fact.getColumnHeadings()));
                    row.setSourceComment(fact.getSourceComment());
                    row.setDescriptionEvidence(fact.getDescriptionEvidence());
                } else row.setDescriptionStatus("HISTORICAL_OR_UNAVAILABLE");
            }
            if (row.getColumnHeadings() != null && !row.getColumnHeadings().isEmpty()) row.getMetadataSources().put("columnHeading", "本文件 COLHDG");
            if (row.getFieldText() != null) row.getMetadataSources().put("fieldText", "本文件 TEXT");
            if (row.getSourceComment() != null) row.getMetadataSources().put("effectiveNote", "本文件尾随注释");
            row.setEffectiveNote(row.getSourceComment());
            var note = notes.latest(row.getProjectId(), row.getTaskId(), row.getId());
            if (note != null && Objects.equals(note.getDbFileId(), row.getDbFileId())) {
                row.setNoteRevision(note.getRevision()); row.setNoteOverridden(Boolean.TRUE.equals(note.getOverridden()));
                row.setNoteUpdatedAt(note.getCreateTime());
                if (row.isNoteOverridden()) { row.setEffectiveNote(note.getNoteText()); row.getMetadataSources().put("effectiveNote", "本文件人工维护"); }
            }
        }
    }

    public void allowEditing(Long projectId, List<RpglemaDbFieldModelRespVO> rows, Long userId) {
        boolean allowed = userId != null && permissions.hasAnyPermissions(userId, "rpglema:model:maintain")
                && projects.isProjectOwnerOrAdmin(projectId, userId);
        rows.forEach(row -> row.setCanMaintainNote(allowed && Objects.equals(projectId, row.getProjectId())));
    }

    @Transactional(rollbackFor = Exception.class)
    public RpglemaDbFieldModelRespVO save(Long projectId, Long dbFileId, Long fieldId, RpglemaFieldNoteSaveReqVO request, Long userId) {
        var parent = models.getDbFile(projectId, dbFileId, request.getTaskId(), userId);
        if (!projects.isProjectOwnerOrAdmin(projectId, userId)) throw exception(PROJECT_ACCESS_DENIED);
        var field = fields.selectById(fieldId);
        if (field == null || !Objects.equals(field.getProjectId(), projectId) || !Objects.equals(field.getTaskId(), parent.getTaskId()) || !Objects.equals(field.getDbFileId(), dbFileId))
            throw exception(MODEL_RESULT_NOT_EXISTS);
        var previous = notes.latest(projectId, parent.getTaskId(), fieldId);
        int revision = previous == null ? 0 : previous.getRevision();
        if (!Objects.equals(request.getRevision(), revision)) throw exception(FIELD_NOTE_CONFLICT);
        var note = new RpglemaFieldNoteDO();
        note.setProjectId(projectId); note.setTaskId(parent.getTaskId()); note.setDbFileId(dbFileId); note.setFieldId(fieldId);
        note.setRevision(revision + 1); note.setOverridden(!request.getReset()); note.setNoteText(request.getReset() ? null : Objects.toString(request.getNote(), ""));
        try { notes.insert(note); } catch (DuplicateKeyException e) { throw exception(FIELD_NOTE_CONFLICT); }
        var response = BeanUtils.toBean(field, RpglemaDbFieldModelRespVO.class);
        fields(List.of(response)); response.setCanMaintainNote(true); return response;
    }

    private Map<Long, RpglemaSourceParseResultDO> load(List<Long> ids) {
        var distinct = ids.stream().filter(Objects::nonNull).distinct().toList();
        Map<Long, RpglemaSourceParseResultDO> result = new HashMap<>();
        if (!distinct.isEmpty()) for (var row : snapshots.selectByIds(distinct)) result.put(row.getId(), row);
        return result;
    }
    private RpglemaLightParseResult match(RpglemaSourceParseResultDO s, Long project, Long task, Long source, String version, String checksum) {
        if (s == null || !Set.of("LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(Objects.toString(version, "")) || !"SUCCESS".equals(s.getParseStatus())
                || !Objects.equals(project, s.getProjectId()) || !Objects.equals(task, s.getTaskId()) || !Objects.equals(source, s.getSourceFileId())
                || !Objects.equals(version, s.getParserVersion()) || !Objects.equals(checksum, s.getSourceChecksum()) || !RpglemaParserSnapshots.valid(s)) return null;
        return JsonUtils.parseObjectQuietly(s.getResultJson(), RpglemaLightParseResult.class);
    }
}
