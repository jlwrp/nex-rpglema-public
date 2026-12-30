package cn.fleet.app.rpglema.service.relation;

import cn.fleet.app.rpglema.controller.admin.relation.RpglemaDependencyController;
import cn.fleet.app.rpglema.controller.admin.relation.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.analysis.*;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.app.rpglema.dal.dataobject.relation.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.*;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.app.rpglema.service.source.RpglemaSourceService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@org.mockito.junit.jupiter.MockitoSettings(strictness = org.mockito.quality.Strictness.LENIENT)
class RpglemaDependencyServiceTest {
    @Mock RpglemaProjectService projectService;
    @Mock RpglemaAnalysisTaskMapper taskMapper;
    @Mock RpglemaRelationProjectionManifestMapper manifestMapper;
    @Mock RpglemaSourceParseResultMapper parseMapper;
    @Mock RpglemaProgramModelMapper programMapper;
    @Mock RpglemaDbFileModelMapper dbFileMapper;
    @Mock RpglemaCopyRelationMapper copyMapper;
    @Mock RpglemaCallRelationMapper callMapper;
    @Mock RpglemaFileAccessRelationMapper accessMapper;
    @Mock RpglemaDbFileRelationMapper dbRelationMapper;
    @Mock RpglemaSourceService sourceService;
    RpglemaDependencyService service;
    List<RpglemaCopyRelationDO> copies;
    RpglemaAnalysisTaskDO task;

    @BeforeEach void setup() throws Exception {
        service = new RpglemaDependencyService();
        for (var field : getClass().getDeclaredFields()) {
            if (field.isAnnotationPresent(Mock.class)) ReflectionTestUtils.setField(service, field.getName(), field.get(this));
        }
        task = new RpglemaAnalysisTaskDO(); task.setId(7L); task.setProjectId(8L); task.setTaskStatus("SUCCESS");
        when(taskMapper.selectById(7L)).thenReturn(task);
        var manifest = new RpglemaRelationProjectionManifestDO(); manifest.setTaskId(7L); manifest.setProjectId(8L); manifest.setProjectionStatus("COMPLETED");
        when(manifestMapper.selectByTaskId(7L)).thenReturn(manifest);
        when(parseMapper.selectListByTaskId(7L)).thenReturn(List.of(snapshot(1, "A"), snapshot(2, "B"), snapshot(3, "X"), snapshot(4, "Y"), snapshot(5, "LF"), snapshot(6, "PF"), snapshot(9, "ISOLATED")));
        when(programMapper.selectListByTaskId(7L)).thenReturn(List.of(program(11, 1, "A"), program(12, 2, "B"), program(19, 9, "ISOLATED")));
        when(dbFileMapper.selectListByTaskId(7L)).thenReturn(List.of(file(15, 5, "LF"), file(16, 6, "PF")));
        copies = new ArrayList<>(List.of(copy(31, 1, 3), copy(32, 3, 4)));
        when(copyMapper.selectListByTaskId(7L)).thenReturn(copies);
        var call = new RpglemaCallRelationDO(); call.setId(40L); call.setProjectId(8L); call.setTaskId(7L);
        call.setSourceFileId(1L); call.setParseResultId(101L); call.setSourceChecksum("sha1"); call.setCallerProgramId(11L);
        call.setTargetProgramId(12L); call.setTargetSourceFileId(2L); call.setCallName("B"); call.setResolutionStatus("RESOLVED"); call.setSourceLine(40);
        call.setTargetParseResultId(102L); call.setTargetSourceChecksum("sha2");
        when(callMapper.selectListByTaskId(7L)).thenReturn(List.of(call));
        var access = new RpglemaFileAccessRelationDO(); access.setId(50L); access.setProjectId(8L); access.setTaskId(7L);
        access.setSourceFileId(2L); access.setParseResultId(102L); access.setSourceChecksum("sha2"); access.setCallerProgramId(12L);
        access.setTargetDbFileId(15L); access.setResolutionStatus("RESOLVED"); access.setOperation("UPDATE"); access.setSourceLine(50);
        access.setTargetSourceFileId(5L); access.setTargetParseResultId(105L); access.setTargetSourceChecksum("sha5");
        when(accessMapper.selectListByTaskId(7L)).thenReturn(List.of(access));
        var db = new RpglemaDbFileRelationDO(); db.setId(60L); db.setProjectId(8L); db.setTaskId(7L);
        db.setSourceFileId(5L); db.setParseResultId(105L); db.setSourceChecksum("sha5"); db.setSourceDbFileId(15L);
        db.setTargetDbFileId(16L); db.setResolutionStatus("RESOLVED"); db.setRelationType("LF_BASED_ON_PF"); db.setSourceLine(60);
        db.setTargetSourceFileId(6L); db.setTargetParseResultId(106L); db.setTargetSourceChecksum("sha6");
        when(dbRelationMapper.selectListByTaskId(7L)).thenReturn(List.of(db));
    }

    @Test void forwardDependencyIncludesNestedCopiesCallsAndLfPfWithShortestEvidencePaths() {
        var result = query("PROGRAM:11", "FORWARD", 5, 100);
        assertEquals(Set.of("PROGRAM:11", "PROGRAM:12", "SOURCE:3", "SOURCE:4", "DB_FILE:15", "DB_FILE:16"), keys(result));
        var pf = result.reaches().stream().filter(r -> r.nodeKey().equals("DB_FILE:16")).findFirst().orElseThrow();
        assertEquals(3, pf.distance()); assertEquals(List.of("CALL:40", "ACCESS:50", "DB:60"), pf.path());
        assertTrue(result.edges().stream().anyMatch(e -> "UPDATE".equals(e.operation()) && e.sourceLine() == 50));
        assertFalse(result.depthLimited()); assertFalse(result.cycleDetected());
    }
    @Test void reverseCopyImpactFollowsNestedOwnersWithoutInventingAnOwnerProgram() {
        var result = query("SOURCE:4", "REVERSE", 5, 100);
        assertEquals(Set.of("SOURCE:4", "SOURCE:3", "PROGRAM:11"), keys(result));
        assertEquals(List.of("COPY:32", "COPY:31"), result.reaches().get(2).path());
        assertEquals("SOURCE:3", result.edges().get(0).source());
    }
    @Test void reverseFileImpactTraversesLfAccessAndCallers() {
        var result = query("DB_FILE:16", "REVERSE", 5, 100);
        assertEquals(Set.of("DB_FILE:16", "DB_FILE:15", "PROGRAM:12", "PROGRAM:11"), keys(result));
        assertEquals(3, result.reaches().get(3).distance());
    }
    @Test void unresolvedAndAmbiguousReferencesCannotReachSameNamedLocalTargets() {
        var ambiguous = copy(33, 1, 4); ambiguous.setResolutionStatus("AMBIGUOUS"); copies.add(ambiguous);
        var result = query("PROGRAM:11", "FORWARD", 1, 100);
        assertTrue(keys(result).contains("UNKNOWN:COPY:33")); assertFalse(keys(result).contains("SOURCE:4"));
        assertEquals("AMBIGUOUS", result.edges().stream().filter(e -> e.key().equals("COPY:33")).findFirst().orElseThrow().status());
    }
    @Test void handlesCyclesAndSeparatesDepthAndNodeLimits() {
        copies.add(copy(34, 4, 3));
        var cycle = query("SOURCE:3", "FORWARD", 5, 100); assertTrue(cycle.cycleDetected()); assertEquals(2, cycle.nodes().size());
        assertTrue(query("SOURCE:3", "FORWARD", 1, 100).cycleDetected());
        var depth = query("PROGRAM:11", "FORWARD", 1, 100); assertTrue(depth.depthLimited()); assertFalse(depth.nodeLimited());
        var limit = query("PROGRAM:11", "FORWARD", 5, 1); assertTrue(limit.nodeLimited()); assertEquals(1, limit.nodes().size()); assertTrue(limit.edges().isEmpty());
    }
    @Test void isolatedRootIsKeptAndNotConfusedWithMissingRoot() {
        assertEquals(Set.of("PROGRAM:19"), keys(query("PROGRAM:19", "FORWARD", 5, 100)));
        assertThrows(RuntimeException.class, () -> query("PROGRAM:999", "FORWARD", 5, 100));
    }
    @Test void excludesWrongTaskAndProjectAndReportsMissingSnapshotEvidence() {
        copies.get(0).setTaskId(999L);
        var foreign = copy(35, 1, 4); foreign.setProjectId(99L); copies.add(foreign);
        var corrupt = copy(36, 1, 4); corrupt.setSourceChecksum("changed"); copies.add(corrupt);
        var result = query("PROGRAM:11", "FORWARD", 5, 100);
        assertFalse(keys(result).contains("SOURCE:3")); assertFalse(keys(result).contains("SOURCE:4"));
        assertFalse(result.warnings().isEmpty());
    }
    @Test void missingCopyTargetEvidenceIsUnknownAndCannotBridgeToLocalTarget() {
        copies.get(0).setTargetSourceChecksum("different");
        var result = query("PROGRAM:11", "FORWARD", 5, 100);
        assertFalse(keys(result).contains("SOURCE:3")); assertTrue(keys(result).contains("UNKNOWN:COPY:31"));
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("快照")));
    }
    @Test void objectSearchUsesSnapshotPathsAndKeepsSameNameIdentitiesSeparate() {
        var result = service.objects(8L, 7L, "COPY", "src/X", 1, 9L);
        assertEquals(1, result.getTotal()); assertEquals("SOURCE:3", result.getList().get(0).key());
        assertEquals(0, service.objects(8L, 7L, "PROGRAM", "MISSING", 1, 9L).getTotal());
    }
    @Test void partialTaskWarnsAndIncompleteOrForeignTaskIsRejected() {
        task.setTaskStatus("PARTIAL"); assertFalse(query("PROGRAM:11", "FORWARD", 5, 100).warnings().isEmpty());
        task.setTaskStatus("RUNNING"); assertThrows(RuntimeException.class, () -> query("PROGRAM:11", "FORWARD", 5, 100));
        task.setTaskStatus("SUCCESS"); task.setProjectId(99L);
        assertThrows(RuntimeException.class, () -> query("PROGRAM:11", "FORWARD", 5, 100));
        task.setProjectId(8L); when(manifestMapper.selectByTaskId(7L)).thenReturn(null);
        assertThrows(RuntimeException.class, () -> query("PROGRAM:11", "FORWARD", 5, 100));
    }
    @Test void sourceUsesTaskChecksumAndRequiresSeparateSourcePermission() throws Exception {
        service.source(8L, 7L, 1L, 40, 9L);
        verify(sourceService).getVerifiedSourceContent(8L, 1L, "sha1", 35, 55, 9L);
        assertThrows(RuntimeException.class, () -> service.source(8L, 7L, 999L, 1, 9L));
        assertTrue(RpglemaDependencyController.class.getAnnotation(PreAuthorize.class).value().contains("relation:query"));
        var method = RpglemaDependencyController.class.getMethod("source", Long.class, Long.class, Long.class, int.class);
        assertTrue(method.getAnnotation(PreAuthorize.class).value().contains("source:query"));
    }

    @Test void declarationOnlyDependencyIsSeparateFromActualReadWriteEvidence() {
        var a = snapshot(1, "A");
        a.setResultJson("{\"sourceRelativePath\":\"src/A.RPGLE\",\"fileDeclarations\":[{\"name\":\"PF\",\"objectType\":\"DISK\",\"line\":12,\"declarationForm\":\"FIXED\"}]}");
        when(parseMapper.selectListByTaskId(7L)).thenReturn(List.of(a, snapshot(2,"B"), snapshot(3,"X"), snapshot(4,"Y"), snapshot(5,"LF"), snapshot(6,"PF")));
        var pf = file(16, 6, "PF"); pf.setParseResultId(106L); pf.setSourceChecksum("sha6");
        when(dbFileMapper.selectListByTaskId(7L)).thenReturn(List.of(file(15,5,"LF"),pf));
        var result = query("PROGRAM:11", "FORWARD", 1, 100);
        assertTrue(keys(result).contains("DB_FILE:16"));
        var declaration = result.edges().stream().filter(e -> "FILE_DECLARATION".equals(e.type())).findFirst().orElseThrow();
        assertEquals(12, declaration.sourceLine()); assertEquals("FIXED", declaration.operation());
        assertFalse(result.edges().stream().anyMatch(e -> e.target().equals("DB_FILE:16") && "DATA_ACCESS".equals(e.type())));
        var duplicate = file(17, 5, "PF");
        when(dbFileMapper.selectListByTaskId(7L)).thenReturn(List.of(pf, duplicate));
        var ambiguous = query("PROGRAM:11", "FORWARD", 1, 100);
        assertEquals("AMBIGUOUS", ambiguous.edges().stream().filter(e -> "FILE_DECLARATION".equals(e.type())).findFirst().orElseThrow().status());
    }

    @Test void dynamicCallNeverLinksToKnownProgramEvenWhenTargetIdIsPresent() {
        var call = new RpglemaCallRelationDO(); call.setId(44L); call.setProjectId(8L); call.setTaskId(7L);
        call.setSourceFileId(1L); call.setParseResultId(101L); call.setSourceChecksum("sha1");
        call.setCallName("PGM"); call.setCallType("DYNAMIC"); call.setResolutionStatus("UNRESOLVED"); call.setTargetProgramId(12L);
        when(callMapper.selectListByTaskId(7L)).thenReturn(List.of(call));
        var result = query("PROGRAM:11", "FORWARD", 5, 100);
        assertFalse(keys(result).contains("PROGRAM:12")); assertTrue(keys(result).contains("UNKNOWN:CALL:44"));
        assertEquals("DYNAMIC", result.edges().stream().filter(e -> e.key().equals("CALL:44")).findFirst().orElseThrow().status());
    }

    private RpglemaDependencyResultRespVO query(String key, String direction, int depth, int limit) {
        var request = new RpglemaDependencyReqVO(); request.setTaskId(7L); request.setRootKey(key); request.setDirection(direction); request.setDepth(depth); request.setNodeLimit(limit);
        return service.query(8L, request, 9L);
    }
    private Set<String> keys(RpglemaDependencyResultRespVO result) { return new HashSet<>(result.nodes().stream().map(n -> n.key()).toList()); }
    private RpglemaSourceParseResultDO snapshot(long id, String name) {
        var s = new RpglemaSourceParseResultDO(); s.setId(id + 100); s.setProjectId(8L); s.setTaskId(7L); s.setSourceFileId(id); s.setObjectName(name); s.setSourceChecksum("sha" + id); s.setParseStatus("SUCCESS");
        s.setResultJson("{\"sourceRelativePath\":\"src/" + name + ".RPGLE\",\"sourceRole\":\"" + ((id == 3 || id == 4) ? "COPY_MEMBER" : "PROGRAM") + "\"}"); return s;
    }
    private RpglemaProgramModelDO program(long id, long source, String name) {
        var p = new RpglemaProgramModelDO(); p.setId(id); p.setProjectId(8L); p.setTaskId(7L); p.setSourceFileId(source); p.setProgramName(name); return p;
    }
    private RpglemaDbFileModelDO file(long id, long source, String name) {
        var f = new RpglemaDbFileModelDO(); f.setId(id); f.setProjectId(8L); f.setTaskId(7L); f.setSourceFileId(source); f.setObjectName(name); return f;
    }
    private RpglemaCopyRelationDO copy(long id, long source, long target) {
        var r = new RpglemaCopyRelationDO(); r.setId(id); r.setProjectId(8L); r.setTaskId(7L); r.setSourceFileId(source); r.setParseResultId(source + 100); r.setSourceChecksum("sha" + source);
        r.setTargetSourceFileId(target); r.setTargetParseResultId(target + 100); r.setTargetSourceChecksum("sha" + target); r.setReferenceName("COPY"); r.setResolutionStatus("RESOLVED"); r.setSourceLine((int) id); return r;
    }
}
