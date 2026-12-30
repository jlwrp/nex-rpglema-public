package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.app.rpglema.service.analysis.*;
import cn.fleet.framework.common.exception.ServiceException;
import cn.fleet.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaDdsDocumentationServiceTest {
    @Mock RpglemaSourceParseResultMapper snapshots;
    @Mock RpglemaFieldNoteMapper notes;
    @Mock RpglemaDbFieldModelMapper fields;
    @Mock RpglemaModelQueryService models;
    @Mock RpglemaProjectService projects;
    @Mock cn.fleet.module.system.api.permission.PermissionApi permissions;
    @InjectMocks RpglemaDdsDocumentationService service;

    @Test void snapshotMetadataMatchesTaskSourceChecksumAndFieldIdentity() {
        var parsed = new RpglemaLightSourceParser().parse("DDS_PF", "A.PF", "     A          R REC\n"
                + "     A                                      TEXT('File')\n     A            F1            1A\n"
                + "     A                                      COLHDG('Title')\n     A* default note", 100);
        var snapshot = new RpglemaSourceParseResultDO(); snapshot.setId(4L); snapshot.setProjectId(1L); snapshot.setTaskId(2L); snapshot.setSourceFileId(3L);
        snapshot.setParserVersion(RpglemaLightSourceParser.VERSION); snapshot.setSourceChecksum("checksum"); snapshot.setParseStatus("SUCCESS");
        snapshot.setObjectName("A"); snapshot.setObjectType("DDS_PF"); snapshot.setResultJson(JsonUtils.toJsonString(parsed)); snapshot.setResultDigest(RpglemaParserSnapshots.digest(snapshot.getResultJson()));
        when(snapshots.selectByIds(List.of(4L))).thenReturn(List.of(snapshot));
        var row = row(); service.fields(List.of(row));
        assertEquals("Title", row.getColumnHeading()); assertEquals("default note", row.getEffectiveNote());
        var file = new RpglemaDbFileModelRespVO(); file.setParseResultId(4L); file.setProjectId(1L); file.setTaskId(2L); file.setSourceFileId(3L); file.setParserVersion(RpglemaLightSourceParser.VERSION); file.setSourceChecksum("checksum");
        service.files(List.of(file)); assertEquals("File", file.getFileDescription());
        row = row(); row.setTaskId(99L); service.fields(List.of(row)); assertNull(row.getColumnHeading());
        row = row(); row.setSourceChecksum("changed"); service.fields(List.of(row)); assertNull(row.getSourceComment());
        row = row(); row.setFieldName("OTHER"); service.fields(List.of(row)); assertNull(row.getColumnHeading());
        row = row(); row.setParserVersion("LIGHT-4"); service.fields(List.of(row)); assertEquals("HISTORICAL_OR_UNAVAILABLE", row.getDescriptionStatus());
    }
    @Test void manualBlankAndResetRemainDistinctAndNeverRewriteParserEvidence() {
        var field = new RpglemaDbFieldModelDO(); field.setId(5L); field.setProjectId(1L); field.setTaskId(2L); field.setDbFileId(6L);
        var parent = new RpglemaDbFileModelDO(); parent.setTaskId(2L);
        when(models.getDbFile(1L, 6L, 2L, 7L)).thenReturn(parent);
        when(projects.isProjectOwnerOrAdmin(1L, 7L)).thenReturn(true); when(fields.selectById(5L)).thenReturn(field);
        var request = request(); request.setNote(""); service.save(1L, 6L, 5L, request, 7L);
        var captured = ArgumentCaptor.forClass(RpglemaFieldNoteDO.class); verify(notes).insert(captured.capture());
        assertTrue(captured.getValue().getOverridden()); assertEquals("", captured.getValue().getNoteText()); assertEquals(1, captured.getValue().getRevision());
        verifyNoInteractions(snapshots); verify(fields, never()).updateById(any(RpglemaDbFieldModelDO.class));
        reset(notes); request.setReset(true); service.save(1L, 6L, 5L, request, 7L); verify(notes).insert(captured.capture());
        assertFalse(captured.getValue().getOverridden()); assertNull(captured.getValue().getNoteText());
    }
    @Test void staleRevisionAndForeignFieldAreRejected() {
        var parent = new RpglemaDbFileModelDO(); parent.setTaskId(2L);
        when(models.getDbFile(1L, 6L, 2L, 7L)).thenReturn(parent); when(projects.isProjectOwnerOrAdmin(1L, 7L)).thenReturn(true);
        var field = new RpglemaDbFieldModelDO(); field.setProjectId(1L); field.setTaskId(2L); field.setDbFileId(6L); when(fields.selectById(5L)).thenReturn(field);
        var previous = new RpglemaFieldNoteDO(); previous.setRevision(2); when(notes.latest(1L, 2L, 5L)).thenReturn(previous);
        assertThrows(ServiceException.class, () -> service.save(1L, 6L, 5L, request(), 7L));
        field.setProjectId(99L); assertThrows(ServiceException.class, () -> service.save(1L, 6L, 5L, request(), 7L)); verify(notes, never()).insert(any(RpglemaFieldNoteDO.class));
    }
    @Test void ordinaryMemberCannotMaintainNotes() {
        when(models.getDbFile(1L, 6L, 2L, 7L)).thenReturn(new RpglemaDbFileModelDO());
        assertThrows(ServiceException.class, () -> service.save(1L, 6L, 5L, request(), 7L)); verifyNoInteractions(fields, notes);
    }
    @Test void editableFlagRequiresBothMaintenancePermissionAndProjectOwnership() {
        var row = row();
        service.allowEditing(1L, List.of(row), 7L); assertFalse(row.isCanMaintainNote());
        when(permissions.hasAnyPermissions(7L, "rpglema:model:maintain")).thenReturn(true);
        service.allowEditing(1L, List.of(row), 7L); assertFalse(row.isCanMaintainNote());
        when(projects.isProjectOwnerOrAdmin(1L, 7L)).thenReturn(true);
        service.allowEditing(1L, List.of(row), 7L); assertTrue(row.isCanMaintainNote());
        row.setProjectId(99L); service.allowEditing(1L, List.of(row), 7L); assertFalse(row.isCanMaintainNote());
    }
    private RpglemaFieldNoteSaveReqVO request() { var r = new RpglemaFieldNoteSaveReqVO(); r.setTaskId(2L); r.setRevision(0); r.setReset(false); return r; }
    private RpglemaDbFieldModelRespVO row() { var r = new RpglemaDbFieldModelRespVO(); r.setId(5L); r.setDbFileId(6L); r.setProjectId(1L); r.setTaskId(2L); r.setSourceFileId(3L); r.setParseResultId(4L); r.setParserVersion(RpglemaLightSourceParser.VERSION); r.setSourceChecksum("checksum"); r.setFieldName("F1"); r.setRecordFormat("REC"); r.setSourceLine(3); r.setOrdinalPosition(1); return r; }
}
