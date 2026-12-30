package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.app.rpglema.dal.dataobject.relation.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.service.analysis.*;
import cn.fleet.framework.common.util.json.JsonUtils;
import cn.fleet.framework.common.util.object.BeanUtils;
import cn.fleet.module.system.api.permission.PermissionApi;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaLfDocumentationServiceTest {
    @Mock RpglemaDbFileModelMapper files;
    @Mock RpglemaDbFieldModelMapper fields;
    @Mock RpglemaDbFileRelationMapper relations;
    @Mock RpglemaRelationProjectionManifestMapper manifests;
    @Mock RpglemaSourceParseResultMapper snapshots;
    @Mock RpglemaDdsDocumentationService documentation;
    @Mock PermissionApi permissions;
    @InjectMocks RpglemaLfDocumentationService service;

    @Test void directReferenceInheritsHeadingTextAndPfNoteWithoutWritingLf() {
        var fixture = fixture("PFILE(PF1)", "", "F1"); data(fixture, List.of(edge(1, fixture.lf, fixture.pf1)), List.of(field(fixture.pf1, "F1")));
        service.inherit(List.of(fixture.row), 7L);
        assertEquals("RESOLVED", fixture.row.getInheritanceStatus()); assertEquals("Title", fixture.row.getColumnHeading());
        assertEquals("Text", fixture.row.getFieldText()); assertEquals("PF note", fixture.row.getEffectiveNote());
        assertEquals("PF1", fixture.row.getInheritedObjectName()); assertEquals(20L, fixture.row.getInheritedDbFileId());
        verify(fields, never()).updateById(any(RpglemaDbFieldModelDO.class));
        var captor = ArgumentCaptor.forClass(QueryWrapper.class); verify(fields).selectList(captor.capture());
        String sql = captor.getValue().getSqlSegment(); assertTrue(sql.contains("project_id")); assertTrue(sql.contains("task_id")); assertTrue(sql.contains("db_file_id"));
    }
    @Test void explicitJrefAndRenameChooseCorrectPf() {
        var f = fixture("JFILE(PF1 PF2)", "     A            ALIAS                     RENAME(F1) JREF(2)\n", "ALIAS");
        data(f, List.of(edge(1, f.lf, f.pf1), edge(2, f.lf, f.pf2)), List.of(field(f.pf1, "F1"), field(f.pf2, "F1")));
        service.inherit(List.of(f.row), 7L); assertEquals("PF2", f.row.getInheritedObjectName()); assertEquals("F1", f.row.getInheritedFieldName());
    }
    @Test void ambiguousJoinFieldDoesNotInheritEvenIfDescriptionsAreEqual() {
        var f = fixture("JFILE(PF1 PF2)", "     A            F1\n", "F1");
        data(f, List.of(edge(1, f.lf, f.pf1), edge(2, f.lf, f.pf2)), List.of(field(f.pf1, "F1"), field(f.pf2, "F1")));
        service.inherit(List.of(f.row), 7L); assertEquals("AMBIGUOUS", f.row.getInheritanceStatus()); assertNull(f.row.getColumnHeading());
    }
    @Test void missingBaseOrMismatchedTargetProofBlocksInheritance() {
        var f = fixture("PFILE(PF1)", "", "F1"); var e = edge(1, f.lf, f.pf1); e.setTargetSourceChecksum("changed");
        data(f, List.of(e), List.of(field(f.pf1, "F1")));
        service.inherit(List.of(f.row), 7L); assertEquals("BASE_UNRESOLVED", f.row.getInheritanceStatus()); assertNull(f.row.getColumnHeading());
    }
    @Test void unresolvedOrMissingRelationNeverBecomesNoFieldMatch() {
        var f = fixture("PFILE(PF1)", "", "F1"); var e = edge(1, f.lf, f.pf1); e.setResolutionStatus("AMBIGUOUS"); e.setTargetDbFileId(null);
        base(f); when(relations.selectList(any(QueryWrapper.class))).thenReturn(List.of(e));
        service.inherit(List.of(f.row), 7L); assertEquals("BASE_UNRESOLVED", f.row.getInheritanceStatus()); verifyNoInteractions(fields);
    }
    @Test void fieldsFromAnotherProjectOrTaskCannotSupplyMetadata() {
        var f = fixture("PFILE(PF1)", "", "F1"); var foreign = field(f.pf1, "F1"); foreign.setProjectId(99L);
        data(f, List.of(edge(1, f.lf, f.pf1)), List.of(foreign)); service.inherit(List.of(f.row), 7L);
        assertEquals("FIELD_NOT_FOUND", f.row.getInheritanceStatus()); assertNull(f.row.getEffectiveNote());
    }
    @Test void noRelationPermissionDoesNotLoadSnapshotsOrRelations() {
        var f = fixture("PFILE(PF1)", "", "F1"); when(files.selectList(any(QueryWrapper.class))).thenReturn(List.of(f.lf));
        service.inherit(List.of(f.row), 7L); assertEquals("RELATION_PERMISSION_REQUIRED", f.row.getInheritanceStatus()); verifyNoInteractions(snapshots, relations, manifests, fields);
    }
    @Test void localMetadataAndManualBlankOverridePfDefaults() {
        var row = new RpglemaDbFieldModelRespVO(); row.setColumnHeadings(List.of("LF title")); row.setColumnHeading("LF title"); row.setFieldText("");
        row.setNoteOverridden(true); row.setEffectiveNote(""); var base = base();
        RpglemaLfDocumentationService.apply(row, model(20L, "PF1", "DDS_PF"), base);
        assertEquals("LF title", row.getColumnHeading()); assertEquals("", row.getFieldText()); assertEquals("", row.getEffectiveNote());
        row = new RpglemaDbFieldModelRespVO(); row.setSourceComment("LF comment"); row.setEffectiveNote("LF comment");
        RpglemaLfDocumentationService.apply(row, model(20L, "PF1", "DDS_PF"), base); assertEquals("LF comment", row.getEffectiveNote());
    }
    @Test void pfManualBlankIsInheritedWithoutMakingLfAnOverride() {
        var row = new RpglemaDbFieldModelRespVO(); var base = base(); base.setNoteOverridden(true); base.setEffectiveNote("");
        RpglemaLfDocumentationService.apply(row, model(20L, "PF1", "DDS_PF"), base);
        assertEquals("", row.getEffectiveNote()); assertFalse(row.isNoteOverridden()); assertTrue(row.getMetadataSources().get("effectiveNote").contains("人工说明"));
    }
    @Test void derivedFieldsKeepOwnDescriptionsWithoutPickingAPfField() {
        var f = fixture("PFILE(PF1)", "     A            F1                        CONCAT(A B)\n", "F1");
        data(f, List.of(edge(1, f.lf, f.pf1)), List.of(field(f.pf1, "F1")));
        service.inherit(List.of(f.row), 7L); assertEquals("DERIVED", f.row.getInheritanceStatus()); assertNull(f.row.getColumnHeading());
    }
    @Test void invalidExplicitLfMetadataDoesNotSilentlyFallBackToPf() {
        var row = new RpglemaDbFieldModelRespVO();
        row.setFieldOrigin(new RpglemaLightParseResult.LfFieldOrigin(true, true, "DIRECT", "F1", List.of(1), List.of("PF1"), "", 1));
        RpglemaLfDocumentationService.apply(row, model(20L, "PF1", "DDS_PF"), base());
        assertNull(row.getColumnHeading()); assertNull(row.getFieldText());
    }
    private void base(Fixture f) {
        when(permissions.hasAnyPermissions(7L, "rpglema:relation:query")).thenReturn(true);
        when(files.selectList(any(QueryWrapper.class))).thenReturn(List.of(f.lf), List.of(f.pf1, f.pf2));
        var manifest = new RpglemaRelationProjectionManifestDO(); manifest.setProjectId(1L); manifest.setTaskId(2L); manifest.setProjectionStatus("COMPLETED");
        when(manifests.selectByTaskId(2L)).thenReturn(manifest); when(snapshots.selectByIds(List.of(110L))).thenReturn(List.of(f.snapshot));
    }
    private void data(Fixture f, List<RpglemaDbFileRelationDO> edges, List<RpglemaDbFieldModelDO> sourceFields) {
        base(f); when(relations.selectList(any(QueryWrapper.class))).thenReturn(edges); when(fields.selectList(any(QueryWrapper.class))).thenReturn(sourceFields);
        doAnswer(call -> { List<RpglemaDbFieldModelRespVO> rows = call.getArgument(0); rows.forEach(r -> {
            r.setColumnHeadings(List.of("Title")); r.setColumnHeading("Title"); r.setFieldText("Text"); r.setEffectiveNote("PF note");
        }); return null; }).when(documentation).fields(anyList());
    }
    private Fixture fixture(String bases, String declaration, String key) {
        var lf = model(10L, "LF", "DDS_LF"); var pf1 = model(20L, "PF1", "DDS_PF"); var pf2 = model(30L, "PF2", "DDS_PF");
        var parsed = new RpglemaLightSourceParser().parse("DDS_LF", "LF.LF", "     A          R REC                       " + bases + "\n" + declaration + "     A          K " + key, 100);
        var s = new RpglemaSourceParseResultDO(); s.setId(110L); s.setProjectId(1L); s.setTaskId(2L); s.setSourceFileId(10L); s.setSourceChecksum("sum10"); s.setParserVersion(RpglemaLightSourceParser.VERSION); s.setObjectName("LF"); s.setObjectType("DDS_LF"); s.setParseStatus("SUCCESS"); s.setResultJson(JsonUtils.toJsonString(parsed)); s.setResultDigest(RpglemaParserSnapshots.digest(s.getResultJson()));
        var row = BeanUtils.toBean(field(lf, key), RpglemaDbFieldModelRespVO.class); row.setSourceLine(parsed.getFields().getFirst().getLine());
        return new Fixture(lf, pf1, pf2, s, row);
    }
    private RpglemaDbFileModelDO model(Long id, String name, String type) { var f = new RpglemaDbFileModelDO(); f.setId(id); f.setProjectId(1L); f.setTaskId(2L); f.setSourceFileId(id); f.setParseResultId(id + 100); f.setSourceChecksum("sum" + id); f.setObjectName(name); f.setObjectType(type); f.setParserVersion(RpglemaLightSourceParser.VERSION); return f; }
    private RpglemaDbFieldModelDO field(RpglemaDbFileModelDO parent, String name) { var f = new RpglemaDbFieldModelDO(); f.setId(parent.getId() + 1000); f.setProjectId(1L); f.setTaskId(2L); f.setDbFileId(parent.getId()); f.setSourceFileId(parent.getSourceFileId()); f.setParseResultId(parent.getParseResultId()); f.setSourceChecksum(parent.getSourceChecksum()); f.setParserVersion(parent.getParserVersion()); f.setFieldName(name); f.setRecordFormat("REC"); f.setOrdinalPosition(1); f.setSourceLine(2); return f; }
    private RpglemaDbFileRelationDO edge(int ordinal, RpglemaDbFileModelDO lf, RpglemaDbFileModelDO pf) { var e = new RpglemaDbFileRelationDO(); e.setProjectId(1L); e.setTaskId(2L); e.setSourceDbFileId(lf.getId()); e.setSourceFileId(lf.getSourceFileId()); e.setParseResultId(lf.getParseResultId()); e.setSourceChecksum(lf.getSourceChecksum()); e.setFactOrdinal(ordinal); e.setReferenceName(pf.getObjectName()); e.setRelationType("LF_BASED_ON_PF"); e.setSourceLine(1); e.setResolutionStatus("RESOLVED"); e.setTargetDbFileId(pf.getId()); e.setTargetSourceFileId(pf.getSourceFileId()); e.setTargetParseResultId(pf.getParseResultId()); e.setTargetSourceChecksum(pf.getSourceChecksum()); return e; }
    private RpglemaDbFieldModelRespVO base() { var b = new RpglemaDbFieldModelRespVO(); b.setFieldName("F1"); b.setColumnHeadings(List.of("PF title")); b.setColumnHeading("PF title"); b.setFieldText("PF text"); b.setEffectiveNote("PF note"); return b; }
    private record Fixture(RpglemaDbFileModelDO lf, RpglemaDbFileModelDO pf1, RpglemaDbFileModelDO pf2, RpglemaSourceParseResultDO snapshot, RpglemaDbFieldModelRespVO row) {}
}
