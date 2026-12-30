package cn.fleet.app.rpglema.service.relation;

import cn.fleet.app.rpglema.config.analysis.RpglemaAnalysisProperties;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.app.rpglema.dal.dataobject.relation.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;
import cn.fleet.app.rpglema.service.analysis.RpglemaLightParseResult;
import cn.fleet.app.rpglema.service.analysis.RpglemaLightSourceParser;
import cn.fleet.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaRelationProjectionServiceTest {
    @Mock private RpglemaSourceParseResultMapper parseResultMapper;
    @Mock private RpglemaProgramModelMapper programMapper;
    @Mock private RpglemaProcedureModelMapper procedureMapper;
    @Mock private RpglemaDbFileModelMapper dbFileMapper;
    @Mock private RpglemaRelationProjectionManifestMapper manifestMapper;
    @Mock private RpglemaCopyRelationMapper copyMapper;
    @Mock private RpglemaCallRelationMapper callMapper;
    @Mock private RpglemaFileAccessRelationMapper fileAccessMapper;
    @Mock private RpglemaDbFileRelationMapper dbFileRelationMapper;
    private RpglemaRelationProjectionService service;
    private final RpglemaLightSourceParser parser = new RpglemaLightSourceParser();

    @BeforeEach
    void setUp() {
        service = new RpglemaRelationProjectionService();
        ReflectionTestUtils.setField(service, "parseResultMapper", parseResultMapper);
        ReflectionTestUtils.setField(service, "programMapper", programMapper);
        ReflectionTestUtils.setField(service, "procedureMapper", procedureMapper);
        ReflectionTestUtils.setField(service, "dbFileMapper", dbFileMapper);
        ReflectionTestUtils.setField(service, "manifestMapper", manifestMapper);
        ReflectionTestUtils.setField(service, "copyMapper", copyMapper);
        ReflectionTestUtils.setField(service, "callMapper", callMapper);
        ReflectionTestUtils.setField(service, "fileAccessMapper", fileAccessMapper);
        ReflectionTestUtils.setField(service, "dbFileRelationMapper", dbFileRelationMapper);
        ReflectionTestUtils.setField(service, "properties", new RpglemaAnalysisProperties());
        lenient().when(copyMapper.selectListByTaskId(41L)).thenReturn(List.of());
        lenient().when(callMapper.selectListByTaskId(41L)).thenReturn(List.of());
        lenient().when(fileAccessMapper.selectListByTaskId(41L)).thenReturn(List.of());
        lenient().when(dbFileRelationMapper.selectListByTaskId(41L)).thenReturn(List.of());
        lenient().when(procedureMapper.selectListByTaskId(41L)).thenReturn(List.of());
    }

    @Test
    void projectsFourFamiliesAndPreservesDuplicateFactsByOrdinal() {
        RpglemaLightParseResult a = parser.parse(RpglemaSourceFileType.RPGLE, "A.RPGLE",
                "/COPY CPY\nCALL 'B'; CALL 'B';\nREAD FILE;\n*INLR = *ON;", 100);
        RpglemaLightParseResult b = parser.parse(RpglemaSourceFileType.RPGLE, "B.RPGLE",
                "**free\n*INLR = *ON;", 100);
        RpglemaLightParseResult copy = parser.parse(RpglemaSourceFileType.COPY, "CPY.COPY", "**free", 100);
        RpglemaLightParseResult pf = parser.parse(RpglemaSourceFileType.DDS_PF, "FILE.DDS", "     A          R FILEREC", 100);
        RpglemaLightParseResult lf = parser.parse(RpglemaSourceFileType.DDS_LF, "LFILE.DDS",
                "     A          PFILE(FILE)", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L, 11L, a),
                snapshot(2L, 12L, b), snapshot(3L, 13L, copy), snapshot(4L, 14L, pf), snapshot(5L, 15L, lf)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L, 11L, 1L, "A"),
                program(102L, 12L, 2L, "B")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L, 14L, 4L, "FILE", "DDS_PF"),
                dbFile(202L, 15L, 5L, "LFILE", "DDS_LF")));

        RpglemaRelationProjectionOutcome outcome = service.project(task());

        assertTrue(outcome.partialSourceIds().isEmpty());
        assertEquals(1, outcome.copyRelationCount());
        assertEquals(2, outcome.callRelationCount());
        assertEquals(1, outcome.fileAccessRelationCount());
        assertEquals(1, outcome.dbFileRelationCount());
        ArgumentCaptor<RpglemaCallRelationDO> calls = ArgumentCaptor.forClass(RpglemaCallRelationDO.class);
        verify(callMapper, times(2)).insert(calls.capture());
        assertEquals(List.of(1, 2), calls.getAllValues().stream().map(RpglemaCallRelationDO::getFactOrdinal).toList());
        assertTrue(calls.getAllValues().stream().allMatch(row -> "RESOLVED".equals(row.getResolutionStatus())
                && row.getTargetProgramId().equals(102L)));
        verify(copyMapper).insert(argThat((RpglemaCopyRelationDO row) -> "RESOLVED".equals(row.getResolutionStatus())
                && row.getTargetSourceFileId().equals(13L)));
        verify(fileAccessMapper).insert(argThat((RpglemaFileAccessRelationDO row) -> row.getTargetDbFileId().equals(201L)));
        verify(dbFileRelationMapper).insert(argThat((RpglemaDbFileRelationDO row) -> row.getTargetDbFileId().equals(201L)));
        verify(manifestMapper).insert(argThat((RpglemaRelationProjectionManifestDO row) -> row.getTotalRelationCount() == 5
                && row.getRelationDigest().matches("[0-9a-f]{64}")));
    }

    @Test
    void explicitCopyCanResolveCodeFragmentWithoutCreatingAProgram() {
        var owner = parser.parse("RPGLE", "OWNER", "/COPY COPYRIGHT\n/COPY COMMON\n*INLR=*ON;", 100);
        var copyright = parser.parse("RPGLE", "COPYRIGHT", "      * copyright only", 100);
        var common = parser.parse("RPGLE", "COMMON", "     C     SEND          BEGSR\n     C                   EVAL      A=B\n     C                   ENDSR", 100);
        assertFalse(copyright.isProgramModelEligible());
        assertFalse(common.isProgramModelEligible());
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L, 11L, owner),snapshot(2L, 12L, copyright),snapshot(3L, 13L, common)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L,11L,1L,"OWNER")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of());
        var result = service.project(task());
        assertEquals(2,result.copyRelationCount());
        assertTrue(result.partialSourceIds().isEmpty());
        verify(copyMapper,times(2)).insert(argThat((RpglemaCopyRelationDO row)->"RESOLVED".equals(row.getResolutionStatus()) && row.getTargetSourceFileId()!=null));
        verify(programMapper,never()).insert(any(RpglemaProgramModelDO.class));
    }

    @Test
    void zeroRelationManifestMakesRepeatDeliveryProvable() {
        RpglemaLightParseResult parsed = parser.parse(RpglemaSourceFileType.RPGLE, "EMPTY.RPGLE",
                "**free\n*INLR = *ON;", 10);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L, 11L, parsed)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L, 11L, 1L, "EMPTY")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of());
        AtomicReference<RpglemaRelationProjectionManifestDO> stored = new AtomicReference<>();
        when(manifestMapper.selectByTaskId(41L)).thenAnswer(invocation -> stored.get());
        doAnswer(invocation -> { stored.set(invocation.getArgument(0)); return 1; })
                .when(manifestMapper).insert(any(RpglemaRelationProjectionManifestDO.class));

        RpglemaRelationProjectionOutcome first = service.project(task());
        RpglemaRelationProjectionOutcome repeated = service.project(task());

        assertEquals(0, first.copyRelationCount() + first.callRelationCount()
                + first.fileAccessRelationCount() + first.dbFileRelationCount());
        assertEquals(first, repeated);
        verify(manifestMapper, times(1)).insert(any(RpglemaRelationProjectionManifestDO.class));
    }

    @Test
    void unresolvedTargetIsPersistedAndMarksSourcePartial() {
        RpglemaLightParseResult parsed = parser.parse(RpglemaSourceFileType.RPGLE, "A.RPGLE",
                "CALL 'EXTERNAL';\n*INLR = *ON;", 10);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L, 11L, parsed)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L, 11L, 1L, "A")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of());

        RpglemaRelationProjectionOutcome outcome = service.project(task());

        assertEquals(java.util.Set.of(11L), outcome.partialSourceIds());
        verify(callMapper).insert(argThat((RpglemaCallRelationDO row) -> "UNRESOLVED".equals(row.getResolutionStatus())
                && row.getCandidateCount() == 0 && row.getTargetProgramId() == null));
    }

    @Test
    void sameNameTargetsAreAmbiguousWithoutArbitrarySelection() {
        RpglemaLightParseResult caller = parser.parse(RpglemaSourceFileType.RPGLE, "A.RPGLE",
                "CALL 'B';\n*INLR = *ON;", 10);
        RpglemaLightParseResult target = parser.parse(RpglemaSourceFileType.RPGLE, "B.RPGLE",
                "**free\n*INLR = *ON;", 10);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L, 11L, caller),
                snapshot(2L, 12L, target), snapshot(3L, 13L, target)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L, 11L, 1L, "A"),
                program(102L, 12L, 2L, "B"), program(103L, 13L, 3L, "B")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of());

        RpglemaRelationProjectionOutcome outcome = service.project(task());

        assertEquals(java.util.Set.of(11L), outcome.partialSourceIds());
        verify(callMapper).insert(argThat((RpglemaCallRelationDO row) -> "AMBIGUOUS".equals(row.getResolutionStatus())
                && row.getCandidateCount() == 2 && row.getTargetKind() == null
                && row.getTargetProgramId() == null && row.getTargetSourceFileId() == null));
    }

    @Test
    void nullFactCollectionIsSanitizedPartialInsteadOfFatal() {
        RpglemaLightParseResult parsed = parser.parse(RpglemaSourceFileType.RPGLE, "A.RPGLE",
                "**free\n*INLR = *ON;", 10);
        RpglemaSourceParseResultDO malformed = snapshot(1L, 11L, parsed);
        parsed.setCopyReferences(null);
        malformed.setResultJson(JsonUtils.toJsonString(parsed));
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(malformed));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L, 11L, 1L, "A")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of());

        RpglemaRelationProjectionOutcome outcome = assertDoesNotThrow(() -> service.project(task()));

        assertEquals(java.util.Set.of(11L), outcome.partialSourceIds());
        assertEquals("RELATION_SNAPSHOT_INVALID", outcome.diagnostics().getFirst().code());
    }

    @Test
    void dynamicSqlCannotResolveToAnActualSameNameDatabaseModel() {
        RpglemaLightParseResult parsed = parser.parse(RpglemaSourceFileType.SQLRPGLE, "A.SQLRPGLE",
                "**free\nexec sql execute immediate :statement;\n*inlr=*on;", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L, 11L, parsed)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L, 11L, 1L, "A")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L, 12L, 2L, "DYNAMIC_SQL", RpglemaSourceFileType.DDS_PF)));
        RpglemaRelationProjectionOutcome outcome = service.project(task());
        assertEquals(1, outcome.fileAccessRelationCount());
        verify(fileAccessMapper).insert(argThat((RpglemaFileAccessRelationDO r) -> Boolean.TRUE.equals(r.getDynamicFlag())
                && "DYNAMIC_SQL".equals(r.getOperation()) && "UNRESOLVED".equals(r.getResolutionStatus())
                && r.getTargetDbFileId() == null && r.getTargetSourceFileId() == null));
    }

    private RpglemaAnalysisTaskDO task() {
        RpglemaAnalysisTaskDO task = new RpglemaAnalysisTaskDO(); task.setId(41L); task.setProjectId(9L); return task;
    }
    @Test
    void explicitRecordRenameUsesDeclaredFileAndVerifiedOriginalFormat() {
        var owner = parser.parse("RPGLE", "OWNER", "**free\ndcl-f FILE1 rename(REC:ALIAS);\nread ALIAS;\nreturn;", 100);
        var file = parser.parse("DDS_PF", "FILE1", "     A          R REC", 100);
        var unrelated = parser.parse("DDS_PF", "ALIAS", "     A          R REC", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L,11L,owner),snapshot(2L,12L,file),snapshot(3L,13L,unrelated)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L,11L,1L,"OWNER")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L,12L,2L,"FILE1","DDS_PF"),dbFile(202L,13L,3L,"ALIAS","DDS_PF")));
        assertTrue(service.project(task()).partialSourceIds().isEmpty());
        verify(fileAccessMapper).insert(argThat((RpglemaFileAccessRelationDO row)->"ALIAS".equals(row.getObjectName()) && "ALIAS".equals(row.getRecordFormat()) && "RESOLVED".equals(row.getResolutionStatus()) && Long.valueOf(201L).equals(row.getTargetDbFileId())));
    }
    @Test
    void renameWithoutMatchingOriginalRecordStaysUnknownDespiteSameNameFile() {
        var owner = parser.parse("RPGLE", "OWNER", "**free\ndcl-f FILE1 rename(REC:ALIAS);\nread ALIAS;\nreturn;", 100);
        var file = parser.parse("DDS_PF", "FILE1", "     A          R DIFFERENT", 100);
        var unrelated = parser.parse("DDS_PF", "ALIAS", "     A          R REC", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L,11L,owner),snapshot(2L,12L,file),snapshot(3L,13L,unrelated)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L,11L,1L,"OWNER")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L,12L,2L,"FILE1","DDS_PF"),dbFile(202L,13L,3L,"ALIAS","DDS_PF")));
        service.project(task());
        verify(fileAccessMapper).insert(argThat((RpglemaFileAccessRelationDO row)->"UNRESOLVED".equals(row.getResolutionStatus()) && row.getTargetDbFileId()==null));
    }
    @Test
    void duplicateDeclaredRenameRemainsAmbiguous() {
        var owner = parser.parse("RPGLE", "OWNER", "**free\ndcl-f FILE1 rename(REC:ALIAS);\ndcl-f FILE2 rename(REC:ALIAS);\nread ALIAS;\nreturn;", 100);
        var one = parser.parse("DDS_PF", "FILE1", "     A          R REC", 100);
        var two = parser.parse("DDS_PF", "FILE2", "     A          R REC", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L,11L,owner),snapshot(2L,12L,one),snapshot(3L,13L,two)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L,11L,1L,"OWNER")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L,12L,2L,"FILE1","DDS_PF"),dbFile(202L,13L,3L,"FILE2","DDS_PF")));
        service.project(task());
        verify(fileAccessMapper).insert(argThat((RpglemaFileAccessRelationDO row)->"AMBIGUOUS".equals(row.getResolutionStatus()) && row.getCandidateCount()==2 && row.getTargetDbFileId()==null));
    }
    @Test
    void originalRecordExcludesRenamedDeclarationButAliasStillResolves() {
        var owner = parser.parse("RPGLE", "OWNER", "**free\ndcl-f FILE1;\ndcl-f FILE2 rename(REC:ALIAS);\nread REC;\nread ALIAS;\nreturn;", 100);
        var one = parser.parse("DDS_PF", "FILE1", "     A          R REC", 100);
        var two = parser.parse("DDS_LF", "FILE2", "     A          R REC", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L,11L,owner),snapshot(2L,12L,one),snapshot(3L,13L,two)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L,11L,1L,"OWNER")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L,12L,2L,"FILE1","DDS_PF"),dbFile(202L,13L,3L,"FILE2","DDS_LF")));
        assertTrue(service.project(task()).partialSourceIds().isEmpty());
        var rows = ArgumentCaptor.forClass(RpglemaFileAccessRelationDO.class);
        verify(fileAccessMapper, times(2)).insert(rows.capture());
        assertEquals(List.of("REC", "ALIAS"), rows.getAllValues().stream().map(RpglemaFileAccessRelationDO::getObjectName).toList());
        assertEquals(List.of(4, 5), rows.getAllValues().stream().map(RpglemaFileAccessRelationDO::getSourceLine).toList());
        assertEquals(List.of(201L, 202L), rows.getAllValues().stream().map(RpglemaFileAccessRelationDO::getTargetDbFileId).toList());
        assertTrue(rows.getAllValues().stream().allMatch(r -> "RESOLVED".equals(r.getResolutionStatus()) && r.getCandidateCount() == 1));
    }

    @Test
    void renamedOriginalStaysUnknownButDirectFileNameStillResolves() {
        var owner = parser.parse("RPGLE", "OWNER", "**free\ndcl-f FILE2 rename(REC:ALIAS);\nread REC;\nread FILE2;\nreturn;", 100);
        var file = parser.parse("DDS_PF", "FILE2", "     A          R REC", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L,11L,owner),snapshot(2L,12L,file)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L,11L,1L,"OWNER")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L,12L,2L,"FILE2","DDS_PF")));
        assertEquals(java.util.Set.of(11L), service.project(task()).partialSourceIds());
        var rows = ArgumentCaptor.forClass(RpglemaFileAccessRelationDO.class);
        verify(fileAccessMapper, times(2)).insert(rows.capture());
        assertEquals("UNRESOLVED", rows.getAllValues().getFirst().getResolutionStatus());
        assertNull(rows.getAllValues().getFirst().getTargetDbFileId());
        assertEquals("RESOLVED", rows.getAllValues().getLast().getResolutionStatus());
        assertEquals(201L, rows.getAllValues().getLast().getTargetDbFileId());
    }

    @Test
    void multipleUnrenamedDeclaredFormatsStayAmbiguous() {
        var owner = parser.parse("RPGLE", "OWNER", "**free\ndcl-f FILE1;\ndcl-f FILE2;\nread REC;\nreturn;", 100);
        var one = parser.parse("DDS_PF", "FILE1", "     A          R REC", 100);
        var two = parser.parse("DDS_LF", "FILE2", "     A          R REC", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L,11L,owner),snapshot(2L,12L,one),snapshot(3L,13L,two)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L,11L,1L,"OWNER")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L,12L,2L,"FILE1","DDS_PF"),dbFile(202L,13L,3L,"FILE2","DDS_LF")));
        assertEquals(java.util.Set.of(11L), service.project(task()).partialSourceIds());
        verify(fileAccessMapper).insert(argThat((RpglemaFileAccessRelationDO r) -> "AMBIGUOUS".equals(r.getResolutionStatus())
                && r.getCandidateCount() == 2 && r.getTargetDbFileId() == null));
    }

    @Test
    void dynamicClPreservesExpressionAndNeverBindsFixedProgramNamedPgm() {
        var owner = parser.parse("CL", "OWNER", "PGM\nCALL PGM(&PGM)\nENDPGM", 100);
        var target = parser.parse("CL", "PGM", "PGM\nENDPGM", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L,11L,owner),snapshot(2L,12L,target)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L,11L,1L,"OWNER"),program(102L,12L,2L,"PGM")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of());
        service.project(task());
        verify(callMapper).insert(argThat((RpglemaCallRelationDO row) -> "&PGM".equals(row.getCallName())
                && "DYNAMIC".equals(row.getCallCategory()) && "UNRESOLVED".equals(row.getResolutionStatus())
                && row.getTargetProgramId() == null && row.getCandidateCount() == 0 && row.getSourceLine() == 2));
    }

    @Test
    void exactSystemApisHaveNoLocalSourceAndDoNotMakeRelationPartial() {
        var owner = parser.parse("RPGLE", "OWNER", "**free\ncall 'QCMDEXC';\ncall 'QSNDDTAQ';\ncall 'QP2SHELL';\nreturn;", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L,11L,owner)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L,11L,1L,"OWNER")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of());
        assertTrue(service.project(task()).partialSourceIds().isEmpty());
        verify(callMapper,times(3)).insert(argThat((RpglemaCallRelationDO row) -> "SYSTEM".equals(row.getCallCategory())
                && "EXTERNAL".equals(row.getResolutionStatus()) && "SYSTEM_PROGRAM".equals(row.getTargetKind())
                && row.getCandidateCount() == 0 && row.getTargetSourceFileId() == null && row.getTargetProgramId() == null));
    }

    @Test
    void qPrefixDoesNotProveSystemApiAndLocalCandidateTakesPriority() {
        var owner = parser.parse("RPGLE", "OWNER", "**free\ncall 'QBUSINESS';\ncall 'QCMDEXC';\nreturn;", 100);
        var target = parser.parse("RPGLE", "QCMDEXC", "**free\nreturn;", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L,11L,owner),snapshot(2L,12L,target)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L,11L,1L,"OWNER"),program(102L,12L,2L,"QCMDEXC")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of());
        assertEquals(Set.of(11L), service.project(task()).partialSourceIds());
        var rows=ArgumentCaptor.forClass(RpglemaCallRelationDO.class); verify(callMapper,times(2)).insert(rows.capture());
        assertEquals("UNKNOWN_EXTERNAL",rows.getAllValues().getFirst().getCallCategory());
        assertEquals("LOCAL",rows.getAllValues().getLast().getCallCategory());
        assertEquals(102L,rows.getAllValues().getLast().getTargetProgramId());
    }

    @Test void externalSymbolsKeepAliasAndRuntimeClassificationWhileVendorAndPointersStayUnknown() {
        var owner=parser.parse("RPGLE","OWNER","**free\ndcl-pr MemCpy extproc('_MEMMOVE');\nend-pr;\ndcl-pr CCopy extproc('memcpy');\nend-pr;\ndcl-pr Vendor extproc('vendor_entry');\nend-pr;\ndcl-pr Ptr extproc(procPtr);\nend-pr;\ncallp MemCpy();\ncallp CCopy();\ncallp Vendor();\ncallp Ptr();\nreturn;",100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L,11L,owner)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L,11L,1L,"OWNER")));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of());
        assertEquals(Set.of(11L),service.project(task()).partialSourceIds());
        var rows=ArgumentCaptor.forClass(RpglemaCallRelationDO.class);verify(callMapper,times(4)).insert(rows.capture());
        var all=rows.getAllValues();
        assertEquals("MemCpy",all.getFirst().getCallName());assertEquals("_MEMMOVE",all.getFirst().getExternalName());
        assertEquals("COMPILER_BUILTIN",all.getFirst().getTargetKind());assertEquals("EXTERNAL",all.getFirst().getResolutionStatus());
        assertEquals("RUNTIME_FUNCTION",all.get(1).getTargetKind());assertNull(all.get(1).getTargetSourceFileId());
        assertEquals("UNKNOWN_EXTERNAL",all.get(2).getCallCategory());assertEquals("DYNAMIC",all.getLast().getCallCategory());
    }
    @Test void cIdentityBindsRealExportedSymbolButFilenameDoesNotProveProgram() {
        var owner=parser.parse("RPGLE","OWNER","**free\ndcl-pr Copy extproc('memcpy');\nend-pr;\ncallp Copy();\ncall 'WORK';\nreturn;",100);
        var c=parser.parse("C","WORK.c","int memcpy(void *p) { return 1; }",100);
        var asset=program(102L,12L,2L,"WORK");asset.setProgramType("C");asset.setAnalysisScope("IDENTIFICATION_ONLY");
        var symbol=new RpglemaProcedureModelDO();symbol.setId(201L);symbol.setProjectId(9L);symbol.setTaskId(41L);symbol.setProgramId(102L);
        symbol.setSourceFileId(12L);symbol.setParseResultId(2L);symbol.setProcedureName("memcpy");symbol.setSourceChecksum("a".repeat(64));
        symbol.setStartLine(1);symbol.setEndLine(1);symbol.setExported(true);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L,11L,owner),snapshot(2L,12L,c)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L,11L,1L,"OWNER"),asset));
        when(procedureMapper.selectListByTaskId(41L)).thenReturn(List.of(symbol));when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of());
        service.project(task());var rows=ArgumentCaptor.forClass(RpglemaCallRelationDO.class);verify(callMapper,times(2)).insert(rows.capture());
        assertEquals("LOCAL",rows.getAllValues().getFirst().getCallCategory());assertEquals(201L,rows.getAllValues().getFirst().getTargetProcedureId());
        assertEquals("UNKNOWN_EXTERNAL",rows.getAllValues().getLast().getCallCategory());
    }

    private RpglemaSourceParseResultDO snapshot(Long id, Long sourceId, RpglemaLightParseResult parsed) {
        RpglemaSourceParseResultDO row = new RpglemaSourceParseResultDO(); row.setId(id); row.setProjectId(9L);
        row.setTaskId(41L); row.setSourceFileId(sourceId); row.setUploadBatchId(31L);
        row.setParserVersion(RpglemaLightSourceParser.VERSION); row.setParseStatus("SUCCESS");
        row.setObjectName(parsed.getObjectName()); row.setObjectType(parsed.getObjectType());
        row.setSourceChecksum("a".repeat(64)); row.setFactCount(parsed.factCount());
        row.setResultJson(JsonUtils.toJsonString(parsed)); row.setResultDigest(cn.fleet.app.rpglema.service.analysis.RpglemaParserSnapshots.digest(row.getResultJson())); return row;
    }
    private RpglemaProgramModelDO program(Long id, Long sourceId, Long parseId, String name) {
        RpglemaProgramModelDO row = new RpglemaProgramModelDO(); row.setId(id); row.setProjectId(9L); row.setTaskId(41L);
        row.setSourceFileId(sourceId); row.setUploadBatchId(31L); row.setParseResultId(parseId);
        row.setProgramName(name); row.setSourceChecksum("a".repeat(64)); return row;
    }
    private RpglemaDbFileModelDO dbFile(Long id, Long sourceId, Long parseId, String name, String type) {
        RpglemaDbFileModelDO row = new RpglemaDbFileModelDO(); row.setId(id); row.setProjectId(9L); row.setTaskId(41L);
        row.setSourceFileId(sourceId); row.setUploadBatchId(31L); row.setParseResultId(parseId);
        row.setObjectName(name); row.setObjectType(type); row.setSourceChecksum("a".repeat(64)); return row;
    }
}
