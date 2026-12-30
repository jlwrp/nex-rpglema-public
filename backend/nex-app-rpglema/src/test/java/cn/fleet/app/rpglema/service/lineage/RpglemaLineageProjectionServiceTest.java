package cn.fleet.app.rpglema.service.lineage;

import cn.fleet.app.rpglema.config.analysis.RpglemaAnalysisProperties;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageEvidenceDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageProjectionManifestDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFieldModelDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProgramModelDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaRelationProjectionManifestDO;
import cn.fleet.app.rpglema.dal.dataobject.semantic.RpglemaSemanticSnapshotDO;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageEvidenceMapper;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageProjectionManifestMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFieldModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProcedureModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProgramModelMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.RpglemaRelationProjectionManifestMapper;
import cn.fleet.app.rpglema.dal.mysql.semantic.RpglemaSemanticSnapshotMapper;
import cn.fleet.app.rpglema.service.semantic.RpglemaSemanticParseResult;
import cn.fleet.app.rpglema.service.semantic.RpglemaSemanticSourceParser;
import cn.fleet.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaLineageProjectionServiceTest {
    @Mock private RpglemaSemanticSnapshotMapper semanticMapper;
    @Mock private RpglemaProgramModelMapper programMapper;
    @Mock private RpglemaProcedureModelMapper procedureMapper;
    @Mock private RpglemaDbFileModelMapper dbFileMapper;
    @Mock private RpglemaDbFieldModelMapper dbFieldMapper;
    @Mock private RpglemaRelationProjectionManifestMapper relationManifestMapper;
    @Mock private cn.fleet.app.rpglema.dal.mysql.relation.RpglemaFileAccessRelationMapper fileAccessMapper;
    @Mock private RpglemaLineageProjectionManifestMapper manifestMapper;
    @Mock private RpglemaLineageEvidenceMapper evidenceMapper;
    private RpglemaLineageProjectionService service;
    private final RpglemaSemanticSourceParser parser = new RpglemaSemanticSourceParser();
    private final RpglemaAnalysisProperties properties = new RpglemaAnalysisProperties();

    @BeforeEach
    void setUp() {
        service = new RpglemaLineageProjectionService();
        ReflectionTestUtils.setField(service, "semanticMapper", semanticMapper);
        ReflectionTestUtils.setField(service, "programMapper", programMapper);
        ReflectionTestUtils.setField(service, "procedureMapper", procedureMapper);
        ReflectionTestUtils.setField(service, "dbFileMapper", dbFileMapper);
        ReflectionTestUtils.setField(service, "dbFieldMapper", dbFieldMapper);
        ReflectionTestUtils.setField(service, "relationManifestMapper", relationManifestMapper);
        ReflectionTestUtils.setField(service, "fileAccessMapper", fileAccessMapper);
        lenient().when(fileAccessMapper.selectListByTaskId(41L)).thenReturn(List.of());
        ReflectionTestUtils.setField(service, "manifestMapper", manifestMapper);
        ReflectionTestUtils.setField(service, "evidenceMapper", evidenceMapper);
        ReflectionTestUtils.setField(service, "semanticParser", parser);
        ReflectionTestUtils.setField(service, "properties", properties);
        lenient().when(procedureMapper.selectListByTaskId(41L)).thenReturn(List.of());
        lenient().when(evidenceMapper.selectListByTaskId(41L)).thenReturn(List.of());
        RpglemaRelationProjectionManifestDO relationManifest = new RpglemaRelationProjectionManifestDO();
        relationManifest.setTaskId(41L); relationManifest.setProjectId(9L); relationManifest.setProjectionStatus("COMPLETED");
        lenient().when(relationManifestMapper.selectByTaskId(41L)).thenReturn(relationManifest);
    }

    @Test
    void reusesRecordFormatAndRenameTargetsForAllRpgMutations() {
        for (String operation : List.of("WRITE", "UPDATE", "DELETE")) {
            var fact = fact(1, "DATA_WRITE", null, null, "STATIC_OBJECT", "ALIAS");
            fact.setStatement(operation + "(E) ALIAS");
            when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(semantic(fact))));
            when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
            when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L, "REALPF")));
            var access = resolvedAccess(operation, "ALIAS"); access.setRecordFormat("ALIAS");
            when(fileAccessMapper.selectListByTaskId(41L)).thenReturn(List.of(access));
            service.project(task());
        }
        var captured = ArgumentCaptor.forClass(RpglemaLineageEvidenceDO.class);
        verify(evidenceMapper, times(3)).insert(captured.capture());
        assertTrue(captured.getAllValues().stream().allMatch(r -> "RESOLVED".equals(r.getResolutionStatus())
                && Long.valueOf(201L).equals(r.getResolvedDbFileId()) && "ALIAS".equals(r.getTargetName())));
    }

    @Test
    void ambiguousOrUnresolvedRecordDoesNotFallBackToACoincidentallyNamedFile() {
        var fact = fact(1, "DATA_WRITE", null, null, "STATIC_OBJECT", "ALIAS"); fact.setStatement("UPDATE ALIAS");
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(semantic(fact))));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L, "ALIAS")));
        var access = resolvedAccess("UPDATE", "ALIAS");
        access.setResolutionStatus("AMBIGUOUS"); access.setCandidateCount(2);access.setTargetDbFileId(null);
        when(fileAccessMapper.selectListByTaskId(41L)).thenReturn(List.of(access)); service.project(task());
        access.setResolutionStatus("UNRESOLVED");access.setCandidateCount(0);service.project(task());
        var captured = ArgumentCaptor.forClass(RpglemaLineageEvidenceDO.class);
        verify(evidenceMapper,times(2)).insert(captured.capture());
        assertEquals("AMBIGUOUS",captured.getAllValues().get(0).getResolutionStatus());
        assertEquals(2,captured.getAllValues().get(0).getCandidateCount());
        assertEquals("UNRESOLVED",captured.getAllValues().get(1).getResolutionStatus());
        assertTrue(captured.getAllValues().stream().allMatch(r -> r.getResolvedDbFileId()==null));
    }

    @Test
    void rejectsForeignStaleDynamicAndDifferentStatementAccessEvidence() {
        var fact = fact(1, "DATA_WRITE", null, null, "STATIC_OBJECT", "REC");fact.setStatement("WRITE REC");
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(semantic(fact))));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L, "REALPF")));
        for (String mutation : List.of("project","task","source","batch","parse","checksum","caller","line","operation","targetParse","targetChecksum","dynamic")) {
            var access=resolvedAccess("WRITE","REC");
            switch(mutation) {
                case "project" -> access.setProjectId(10L); case "task" -> access.setTaskId(42L);
                case "source" -> access.setSourceFileId(99L); case "batch" -> access.setUploadBatchId(99L);
                case "parse" -> access.setParseResultId(99L); case "checksum" -> access.setSourceChecksum("b".repeat(64));
                case "caller" -> access.setCallerProgramId(999L); case "line" -> access.setSourceLine(2);
                case "operation" -> access.setOperation("UPDATE"); case "targetParse" -> access.setTargetParseResultId(999L);
                case "targetChecksum" -> access.setTargetSourceChecksum("d".repeat(64)); case "dynamic" -> access.setDynamicFlag(true);
            }
            when(fileAccessMapper.selectListByTaskId(41L)).thenReturn(List.of(access));service.project(task());
        }
        var captured=ArgumentCaptor.forClass(RpglemaLineageEvidenceDO.class);
        verify(evidenceMapper,times(12)).insert(captured.capture());
        assertTrue(captured.getAllValues().stream().allMatch(r -> "UNRESOLVED".equals(r.getResolutionStatus()) && r.getResolvedDbFileId()==null));
    }

    @Test
    void reusesQualifiedSqlTargetWithoutMatchingAnotherLibraryByShortName() {
        var fact = fact(1,"DATA_WRITE",null,null,"STATIC_OBJECT","LIB.CUSTPF");fact.setStatement("EXEC SQL INSERT INTO LIB/CUSTPF VALUES (1)");
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(semantic(fact))));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L,"CUSTPF")));
        var access=resolvedAccess("INSERT INTO","CUSTPF");access.setQualifiedObjectName("LIB/CUSTPF");
        when(fileAccessMapper.selectListByTaskId(41L)).thenReturn(List.of(access));service.project(task());
        access.setQualifiedObjectName("OTHER/CUSTPF");service.project(task());
        var captured=ArgumentCaptor.forClass(RpglemaLineageEvidenceDO.class);
        verify(evidenceMapper,times(2)).insert(captured.capture());
        assertEquals("RESOLVED",captured.getAllValues().get(0).getResolutionStatus());
        assertEquals("UNRESOLVED",captured.getAllValues().get(1).getResolutionStatus());
    }

    @Test
    void relationEvidenceChangesConflictWithPreviouslyPublishedLineageInsteadOfRewritingIt() {
        var fact=fact(1,"DATA_WRITE",null,null,"STATIC_OBJECT","REC");fact.setStatement("WRITE REC");
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(semantic(fact))));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L,"REALPF")));
        var access=resolvedAccess("WRITE","REC");when(fileAccessMapper.selectListByTaskId(41L)).thenReturn(List.of(access));
        service.project(task());
        var stored=ArgumentCaptor.forClass(RpglemaLineageEvidenceDO.class);verify(evidenceMapper).insert(stored.capture());
        var manifest=ArgumentCaptor.forClass(RpglemaLineageProjectionManifestDO.class);verify(manifestMapper).insert(manifest.capture());
        assertEquals("LINEAGE-2",manifest.getValue().getProjectionVersion());
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest.getValue());
        when(evidenceMapper.selectListByTaskId(41L)).thenReturn(List.of(stored.getValue()));
        assertEquals(1,service.project(task()).totalEvidenceCount());
        access.setRecordFormat("CHANGED");
        assertThrows(IllegalStateException.class,()->service.project(task()));
        verify(evidenceMapper,times(1)).insert(any(RpglemaLineageEvidenceDO.class));
    }

    private cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaFileAccessRelationDO resolvedAccess(String operation,String target) {
        var a=new cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaFileAccessRelationDO();
        a.setId(701L);a.setProjectId(9L);a.setTaskId(41L);a.setSourceFileId(51L);a.setUploadBatchId(31L);
        a.setParseResultId(11L);a.setSourceChecksum("a".repeat(64));a.setCallerProgramId(101L);a.setSourceLine(1);
        a.setObjectName(target);a.setOperation(operation);a.setDynamicFlag(false);a.setResolutionStatus("RESOLVED");a.setCandidateCount(1);
        a.setTargetDbFileId(201L);a.setTargetSourceFileId(61L);a.setTargetParseResultId(21L);a.setTargetSourceChecksum("c".repeat(64));
        return a;
    }

    @Test
    void acceptsHistoricalSemanticSnapshotsAlongsideTheFixedVersion() {
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        for (String version : List.of("SEMANTIC-1", "SEMANTIC-2", "SEMANTIC-3")) {
            var parsed = semantic(fact(1, "ASSIGN", "VARIABLE", "A", "VARIABLE", "B"));
            parsed.setSemanticVersion(version);
            var row = snapshot(parsed);
            row.setSemanticVersion(version);
            when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(row));
            assertEquals(1, service.project(task()).totalEvidenceCount(), version);
        }
        verify(evidenceMapper, times(3)).insert(any(RpglemaLineageEvidenceDO.class));
    }

    @Test
    void projectsEvidenceRolesAndResolvesOnlyExactDatabaseSubjects() {
        RpglemaSemanticParseResult parsed = semantic(fact(1, "ASSIGN", "VARIABLE", "A", "VARIABLE", "B"),
                fact(2, "CONDITION", "VARIABLE", "A", "CONDITION", "CONDITION@2"),
                fact(3, "FILE_FIELD_USE", "STATIC_OBJECT", "CUSTPF", "FIELD", "STATUS"),
                fact(4, "DATA_WRITE", null, null, "STATIC_OBJECT", "CUSTPF"));
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(parsed)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        RpglemaDbFileModelDO file = dbFile(201L, "CUSTPF");
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(file));
        when(dbFieldMapper.selectListByTaskId(41L)).thenReturn(List.of(dbField(301L, 201L, "STATUS")));

        RpglemaLineageProjectionOutcome outcome = service.project(task());

        assertEquals(4, outcome.totalEvidenceCount());
        assertEquals(1, outcome.assignCount());
        assertEquals(1, outcome.conditionCount());
        assertTrue(outcome.partialSourceIds().isEmpty());
        ArgumentCaptor<RpglemaLineageEvidenceDO> rows = ArgumentCaptor.forClass(RpglemaLineageEvidenceDO.class);
        verify(evidenceMapper, times(4)).insert(rows.capture());
        RpglemaLineageEvidenceDO assign = rows.getAllValues().get(0);
        assertEquals("DATA_FLOW", assign.getEdgeRole());
        assertTrue(assign.getTraversableFlag());
        assertNull(assign.getResolutionStatus());
        RpglemaLineageEvidenceDO condition = rows.getAllValues().get(1);
        assertEquals("CONTROL_USE", condition.getEdgeRole());
        assertFalse(condition.getTraversableFlag());
        RpglemaLineageEvidenceDO fieldUse = rows.getAllValues().get(2);
        assertEquals("RESOLVED", fieldUse.getResolutionStatus());
        assertEquals(201L, fieldUse.getResolvedDbFileId());
        assertEquals(301L, fieldUse.getResolvedDbFieldId());
        verify(manifestMapper).insert(argThat((RpglemaLineageProjectionManifestDO row) ->
                row.getTotalEvidenceCount() == 4 && row.getLineageDigest().matches("[0-9a-f]{64}")));
    }

    @Test
    void duplicateDatabaseDefinitionsRemainAmbiguousWithoutArbitraryTarget() {
        RpglemaSemanticParseResult parsed = semantic(
                fact(1, "FILE_FIELD_USE", "STATIC_OBJECT", "CUSTPF", "FIELD", "STATUS"));
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(parsed)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L, "CUSTPF"),
                dbFile(202L, "CUSTPF")));
        when(dbFieldMapper.selectListByTaskId(41L)).thenReturn(List.of(dbField(301L, 201L, "STATUS"),
                dbField(302L, 202L, "STATUS")));

        RpglemaLineageProjectionOutcome outcome = service.project(task());

        assertEquals(java.util.Set.of(51L), outcome.partialSourceIds());
        verify(evidenceMapper).insert(argThat((RpglemaLineageEvidenceDO row) ->
                "AMBIGUOUS".equals(row.getResolutionStatus()) && row.getCandidateCount() == 2
                        && row.getResolvedDbFileId() == null && row.getResolvedDbFieldId() == null));
    }

    @Test
    void callArgumentSlotIsPreservedWithoutGuessingCalleeParameter() {
        RpglemaSemanticParseResult parsed = semantic(
                fact(1, "PARAM", "VARIABLE", "ORDERQUANTITY", "CALL_ARGUMENT", "PRICEORDER.ARG.1"));
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(parsed)));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of());
        when(dbFieldMapper.selectListByTaskId(41L)).thenReturn(List.of());

        service.project(task());

        verify(evidenceMapper).insert(argThat((RpglemaLineageEvidenceDO row) ->
                "ORDERQUANTITY".equals(row.getSourceName())
                        && "PRICEORDER.ARG.1".equals(row.getTargetName())
                        && row.getResolutionStatus() == null && row.getTraversableFlag()));
    }

    @Test
    void invalidSemanticDigestProducesSanitizedPartialAndRepeatSafeZeroManifest() {
        RpglemaSemanticParseResult parsed = semantic();
        RpglemaSemanticSnapshotDO snapshot = snapshot(parsed);
        snapshot.setSemanticDigest("b".repeat(64));
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of());
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of());
        when(dbFieldMapper.selectListByTaskId(41L)).thenReturn(List.of());
        AtomicReference<RpglemaLineageProjectionManifestDO> stored = new AtomicReference<>();
        when(manifestMapper.selectByTaskId(41L)).thenAnswer(invocation -> stored.get());
        doAnswer(invocation -> { stored.set(invocation.getArgument(0)); return 1; })
                .when(manifestMapper).insert(any(RpglemaLineageProjectionManifestDO.class));

        RpglemaLineageProjectionOutcome first = service.project(task());
        RpglemaLineageProjectionOutcome repeated = service.project(task());

        assertEquals(java.util.Set.of(51L), first.partialSourceIds());
        assertEquals("LINEAGE_SEMANTIC_SNAPSHOT_INVALID", first.diagnostics().getFirst().code());
        assertEquals(first, repeated);
        verify(manifestMapper, times(1)).insert(any(RpglemaLineageProjectionManifestDO.class));
        verify(evidenceMapper, never()).insert(any(RpglemaLineageEvidenceDO.class));
    }

    @Test
    void changedZeroFactSnapshotConflictsInsteadOfReusingEmptyManifest() {
        RpglemaSemanticSnapshotDO input = snapshot(semantic());
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(input));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        service.project(task());
        ArgumentCaptor<RpglemaLineageProjectionManifestDO> manifest =
                ArgumentCaptor.forClass(RpglemaLineageProjectionManifestDO.class);
        verify(manifestMapper).insert(manifest.capture());
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest.getValue());
        assertEquals(0, service.project(task()).totalEvidenceCount());
        input.setId(502L);
        assertThrows(IllegalStateException.class, () -> service.project(task()));
        verify(manifestMapper, times(1)).insert(any(RpglemaLineageProjectionManifestDO.class));
    }

    @Test
    void nonzeroReplayIsIdempotentButPersistedEvidenceTamperingConflicts() {
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(semantic(
                fact(1, "ASSIGN", "VARIABLE", "A", "VARIABLE", "B")))));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        service.project(task());
        ArgumentCaptor<RpglemaLineageProjectionManifestDO> manifest =
                ArgumentCaptor.forClass(RpglemaLineageProjectionManifestDO.class);
        ArgumentCaptor<RpglemaLineageEvidenceDO> evidence = ArgumentCaptor.forClass(RpglemaLineageEvidenceDO.class);
        verify(manifestMapper).insert(manifest.capture());
        verify(evidenceMapper).insert(evidence.capture());
        when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest.getValue());
        when(evidenceMapper.selectListByTaskId(41L)).thenReturn(List.of(evidence.getValue()));
        assertEquals(1, service.project(task()).totalEvidenceCount());
        evidence.getValue().setExpressionText(""); // null and empty are distinct evidence.
        assertThrows(IllegalStateException.class, () -> service.project(task()));
        verify(evidenceMapper, times(1)).insert(any(RpglemaLineageEvidenceDO.class));
    }

    @Test
    void missingFactsArrayAndOversizedJsonRemainInvalidEvenWithMatchingDigest() {
        RpglemaSemanticSnapshotDO input = snapshot(semantic());
        input.setResultJson(input.getResultJson().replace("\"facts\":[]", "\"omittedFacts\":[]"));
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(input));
        assertEquals(java.util.Set.of(51L), service.project(task()).partialSourceIds());
        input.setResultJson(JsonUtils.toJsonString(semantic()));
        properties.setMaxResultJsonBytes(1);
        assertEquals(java.util.Set.of(51L), service.project(task()).partialSourceIds());
        verify(evidenceMapper, never()).insert(any(RpglemaLineageEvidenceDO.class));
    }

    @Test
    void taskRowLimitFailsBeforeAnyPublication() {
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(semantic(
                fact(1, "ASSIGN", "VARIABLE", "A", "VARIABLE", "B"),
                fact(2, "ASSIGN", "VARIABLE", "B", "VARIABLE", "C")))));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        properties.setMaxLineageRowsPerTask(1);
        assertThrows(IllegalStateException.class, () -> service.project(task()));
        verify(evidenceMapper, never()).insert(any(RpglemaLineageEvidenceDO.class));
        verify(manifestMapper, never()).insert(any(RpglemaLineageProjectionManifestDO.class));
    }

    @Test
    void foreignTaskDatabaseModelsCannotResolveEvidence() {
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(semantic(
                fact(1, "FILE_FIELD_USE", "STATIC_OBJECT", "CUSTPF", "FIELD", "STATUS")))));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        RpglemaDbFileModelDO foreign = dbFile(201L, "CUSTPF"); foreign.setTaskId(42L);
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(foreign));
        when(dbFieldMapper.selectListByTaskId(41L)).thenReturn(List.of(dbField(301L, 201L, "STATUS")));
        assertEquals(java.util.Set.of(51L), service.project(task()).partialSourceIds());
        verify(evidenceMapper).insert(argThat((RpglemaLineageEvidenceDO row) ->
                "UNRESOLVED".equals(row.getResolutionStatus()) && row.getResolvedDbFileId() == null));
    }

    @Test
    void incompleteRelationProjectionStopsBeforeReadingSemanticInputs() {
        when(relationManifestMapper.selectByTaskId(41L)).thenReturn(null);
        assertThrows(IllegalStateException.class, () -> service.project(task()));
        verifyNoInteractions(semanticMapper, programMapper, manifestMapper);
    }

    @Test
    void fieldWithDifferentParentSnapshotCannotResolveEvidence() {
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(semantic(
                fact(1, "FILE_FIELD_USE", "STATIC_OBJECT", "CUSTPF", "FIELD", "STATUS")))));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
        when(dbFileMapper.selectListByTaskId(41L)).thenReturn(List.of(dbFile(201L, "CUSTPF")));
        RpglemaDbFieldModelDO field = dbField(301L, 201L, "STATUS"); field.setParseResultId(999L);
        when(dbFieldMapper.selectListByTaskId(41L)).thenReturn(List.of(field));
        assertEquals(java.util.Set.of(51L), service.project(task()).partialSourceIds());
        verify(evidenceMapper).insert(argThat((RpglemaLineageEvidenceDO row) ->
                "UNRESOLVED".equals(row.getResolutionStatus()) && row.getResolvedDbFieldId() == null));
    }

    @Test
    void sourceFactLimitRejectsSnapshotWithoutPublishingEvidence() {
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(semantic(
                fact(1, "ASSIGN", "VARIABLE", "A", "VARIABLE", "B"),
                fact(2, "ASSIGN", "VARIABLE", "B", "VARIABLE", "C")))));
        properties.setMaxLineageFactsPerSource(1);
        assertEquals(java.util.Set.of(51L), service.project(task()).partialSourceIds());
        verify(evidenceMapper, never()).insert(any(RpglemaLineageEvidenceDO.class));
    }

    @Test
    void nullFactTypeIsRejectedWithSanitizedDiagnostic() {
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(semantic(
                fact(1, null, "VARIABLE", "A", "VARIABLE", "B")))));
        assertEquals("LINEAGE_SEMANTIC_SNAPSHOT_INVALID", service.project(task()).diagnostics().getFirst().code());
        verify(evidenceMapper, never()).insert(any(RpglemaLineageEvidenceDO.class));
    }

    private RpglemaAnalysisTaskDO task() {
        RpglemaAnalysisTaskDO row = new RpglemaAnalysisTaskDO(); row.setId(41L); row.setProjectId(9L); return row;
    }

    @Test
    void springProxyCommitsOnlyAfterEvidenceAndManifestPublication() {
        stubAssignmentInput();
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        RpglemaLineageProjectionService proxy = transactionalProxy(manager);
        assertEquals(1, proxy.project(task()).totalEvidenceCount());
        var order = inOrder(manager, evidenceMapper, manifestMapper);
        order.verify(manager).getTransaction(any());
        order.verify(evidenceMapper).insert(any(RpglemaLineageEvidenceDO.class));
        order.verify(manifestMapper).insert(any(RpglemaLineageProjectionManifestDO.class));
        order.verify(manager).commit(any(TransactionStatus.class));
        verify(manager, never()).rollback(any());
    }

    @Test
    void springProxyRollsBackWhenEvidenceInsertFailsWithoutPublishingManifest() {
        stubAssignmentInput();
        doThrow(new IllegalStateException("simulated insert failure"))
                .when(evidenceMapper).insert(any(RpglemaLineageEvidenceDO.class));
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        assertThrows(IllegalStateException.class, () -> transactionalProxy(manager).project(task()));
        verify(manager).rollback(any(TransactionStatus.class));
        verify(manager, never()).commit(any());
        verify(manifestMapper, never()).insert(any(RpglemaLineageProjectionManifestDO.class));
    }

    @Test
    void springProxyRollsBackEvidenceTransactionWhenManifestInsertFails() {
        stubAssignmentInput();
        doThrow(new IllegalStateException("simulated manifest failure"))
                .when(manifestMapper).insert(any(RpglemaLineageProjectionManifestDO.class));
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        assertThrows(IllegalStateException.class, () -> transactionalProxy(manager).project(task()));
        var order = inOrder(evidenceMapper, manifestMapper, manager);
        order.verify(evidenceMapper).insert(any(RpglemaLineageEvidenceDO.class));
        order.verify(manifestMapper).insert(any(RpglemaLineageProjectionManifestDO.class));
        order.verify(manager).rollback(any(TransactionStatus.class));
        verify(manager, never()).commit(any());
    }

    private void stubAssignmentInput() {
        when(semanticMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(semantic(
                fact(1, "ASSIGN", "VARIABLE", "A", "VARIABLE", "B")))));
        when(programMapper.selectListByTaskId(41L)).thenReturn(List.of(program(101L)));
    }

    private RpglemaLineageProjectionService transactionalProxy(PlatformTransactionManager manager) {
        when(manager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        ProxyFactory factory = new ProxyFactory(service);
        factory.setProxyTargetClass(true);
        factory.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        return (RpglemaLineageProjectionService) factory.getProxy();
    }

    private RpglemaSemanticParseResult semantic(RpglemaSemanticParseResult.Fact... facts) {
        RpglemaSemanticParseResult result = new RpglemaSemanticParseResult();
        result.setSemanticVersion(RpglemaSemanticSourceParser.VERSION); result.setObjectName("ORDERFLOW");
        result.setObjectType("RPGLE"); result.setLineCount(20); result.setFacts(new ArrayList<>(List.of(facts)));
        return result;
    }

    private RpglemaSemanticParseResult.Fact fact(int ordinal, String type, String sourceKind, String sourceName,
                                                  String targetKind, String targetName) {
        return new RpglemaSemanticParseResult.Fact(ordinal, type, sourceKind, sourceName, targetKind, targetName,
                null, ordinal, ordinal, "statement " + ordinal, "EXPLICIT_TEST", "EXPLICIT");
    }

    private RpglemaSemanticSnapshotDO snapshot(RpglemaSemanticParseResult parsed) {
        RpglemaSemanticSnapshotDO row = new RpglemaSemanticSnapshotDO(); row.setId(501L); row.setProjectId(9L);
        row.setTaskId(41L); row.setSourceFileId(51L); row.setUploadBatchId(31L); row.setParseResultId(11L);
        row.setSemanticVersion(RpglemaSemanticSourceParser.VERSION); row.setSourceChecksum("a".repeat(64));
        row.setObjectName(parsed.getObjectName()); row.setObjectType(parsed.getObjectType());
        row.setExtractionStatus("SUCCESS"); row.setFactCount(parsed.getFacts().size()); row.setDiagnosticCount(0);
        row.setResultJson(JsonUtils.toJsonString(parsed)); row.setSemanticDigest(parser.digest(parsed)); return row;
    }

    private RpglemaProgramModelDO program(Long id) {
        RpglemaProgramModelDO row = new RpglemaProgramModelDO(); row.setId(id); row.setProjectId(9L);
        row.setTaskId(41L); row.setSourceFileId(51L); row.setUploadBatchId(31L); row.setParseResultId(11L);
        row.setProgramName("ORDERFLOW"); row.setSourceChecksum("a".repeat(64)); return row;
    }

    private RpglemaDbFileModelDO dbFile(Long id, String name) {
        RpglemaDbFileModelDO row = new RpglemaDbFileModelDO(); row.setId(id); row.setProjectId(9L);
        row.setTaskId(41L); row.setObjectName(name); row.setSourceFileId(61L); row.setUploadBatchId(31L);
        row.setParseResultId(21L); row.setSourceChecksum("c".repeat(64)); return row;
    }

    private RpglemaDbFieldModelDO dbField(Long id, Long fileId, String name) {
        RpglemaDbFieldModelDO row = new RpglemaDbFieldModelDO(); row.setId(id); row.setProjectId(9L);
        row.setTaskId(41L); row.setDbFileId(fileId); row.setFieldName(name); row.setSourceFileId(61L);
        row.setUploadBatchId(31L); row.setParseResultId(21L); row.setSourceChecksum("c".repeat(64)); return row;
    }
}
