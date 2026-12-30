package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.config.analysis.RpglemaAnalysisProperties;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.model.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;
import cn.fleet.app.rpglema.service.analysis.RpglemaLightParseResult;
import cn.fleet.app.rpglema.service.analysis.RpglemaLightSourceParser;
import cn.fleet.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaModelProjectionServiceTest {
    @Mock private RpglemaSourceParseResultMapper parseResultMapper;
    @Mock private RpglemaProgramModelMapper programMapper;
    @Mock private RpglemaProcedureModelMapper procedureMapper;
    @Mock private RpglemaDbFileModelMapper dbFileMapper;
    @Mock private RpglemaDbFieldModelMapper dbFieldMapper;
    private RpglemaModelProjectionService service;
    private final RpglemaLightSourceParser parser = new RpglemaLightSourceParser();

    @BeforeEach
    void setUp() {
        service = new RpglemaModelProjectionService();
        ReflectionTestUtils.setField(service, "parseResultMapper", parseResultMapper);
        ReflectionTestUtils.setField(service, "programMapper", programMapper);
        ReflectionTestUtils.setField(service, "procedureMapper", procedureMapper);
        ReflectionTestUtils.setField(service, "dbFileMapper", dbFileMapper);
        ReflectionTestUtils.setField(service, "dbFieldMapper", dbFieldMapper);
        ReflectionTestUtils.setField(service, "properties", new RpglemaAnalysisProperties());
        AtomicLong ids = new AtomicLong(100);
        lenient().doAnswer(invocation -> { ((RpglemaProgramModelDO) invocation.getArgument(0)).setId(ids.incrementAndGet()); return 1; })
                .when(programMapper).insert(any(RpglemaProgramModelDO.class));
        lenient().doAnswer(invocation -> { ((RpglemaDbFileModelDO) invocation.getArgument(0)).setId(ids.incrementAndGet()); return 1; })
                .when(dbFileMapper).insert(any(RpglemaDbFileModelDO.class));
    }

    @Test
    void projectsDeterministicModelsFromPersistedSnapshotsOnly() {
        RpglemaAnalysisTaskDO task = task();
        RpglemaLightParseResult program = parser.parse(RpglemaSourceFileType.SQLRPGLE, "ORDER.SQLRPGLE",
                "ctl-opt nomain;\ndcl-proc RUN;\nexec sql select * from ORDERS;\nend-proc;", 100);
        RpglemaLightParseResult db = parser.parse(RpglemaSourceFileType.DDS_PF, "ORDERS.DDS",
                "     A          R ORDREC\n     A            ORDERNO       10A\n     A          K ORDERNO", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(1L, 11L, program),
                snapshot(2L, 12L, db)));

        RpglemaModelProjectionOutcome outcome = service.project(task);

        assertEquals(0, outcome.partialSourceCount());
        assertEquals(1, outcome.programCount());
        assertEquals(1, outcome.procedureCount());
        assertEquals(1, outcome.dbFileCount());
        assertEquals(1, outcome.dbFieldCount());
        verify(programMapper).insert(argThat((RpglemaProgramModelDO item) -> item.getSourceFileId().equals(11L)
                && item.getSqlAccessCount() == 1 && item.getSourceChecksum().equals("a".repeat(64))));
        verify(procedureMapper).insert(argThat((RpglemaProcedureModelDO item) -> item.getProgramId() != null
                && item.getProcedureName().equals("RUN")));
        verify(dbFileMapper).insert(argThat((RpglemaDbFileModelDO item) -> item.getFieldCount() == 1
                && item.getKeyFieldCount() == 1));
        verify(dbFieldMapper).insert(argThat((RpglemaDbFieldModelDO item) -> item.getFieldName().equals("ORDERNO")
                && item.getOrdinalPosition() == 1 && item.getDbFileId() != null));
    }

    @Test
    void excludesCopyLikeDataStructureAndIncompleteRpgSourcesFromProgramModels() {
        RpglemaLightParseResult copyLike = parser.parse(RpglemaSourceFileType.RPGLE, "COPYLIKE.RPGLE",
                "/COPY QCPYSRC,COMMON", 100);
        RpglemaLightParseResult dataOnly = parser.parse(RpglemaSourceFileType.RPGLE, "DATA.RPGLE",
                "**free\ndcl-ds Customer qualified;\n id char(10);\nend-ds;", 100);
        RpglemaLightParseResult fragment = parser.parse(RpglemaSourceFileType.RPGLE, "FRAGMENT.RPGLE",
                "**free\ncall 'HELPER';", 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(
                snapshot(5L, 15L, copyLike), snapshot(6L, 16L, dataOnly), snapshot(7L, 17L, fragment)));

        RpglemaModelProjectionOutcome outcome = service.project(task());

        assertEquals(0, outcome.partialSourceCount());
        assertEquals(0, outcome.programCount());
        verify(programMapper, never()).insert(any(RpglemaProgramModelDO.class));
    }

    @Test
    void malformedSnapshotIsPartialWithoutPublishingModel() {
        RpglemaSourceParseResultDO invalid = snapshot(3L, 13L,
                parser.parse(RpglemaSourceFileType.RPGLE, "BAD.RPGLE", "call 'X';", 10));
        invalid.setResultJson("{not-json");
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(invalid));

        RpglemaModelProjectionOutcome outcome = service.project(task());

        assertEquals(1, outcome.partialSourceCount());
        assertEquals("MODEL_SNAPSHOT_INVALID", outcome.diagnostics().getFirst().code());
        verify(programMapper, never()).insert(any(RpglemaProgramModelDO.class));
        verify(dbFileMapper, never()).insert(any(RpglemaDbFileModelDO.class));
    }

    @Test
    void rowLimitFailsBeforeAnyPublication() {
        RpglemaAnalysisProperties properties = new RpglemaAnalysisProperties();
        properties.setMaxModelRowsPerTask(10);
        ReflectionTestUtils.setField(service, "properties", properties);
        String source = "ctl-opt nomain;\n" + "dcl-proc P1;\nend-proc;\n".repeat(10);
        RpglemaLightParseResult parsed = parser.parse(RpglemaSourceFileType.RPGLE, "MANY.RPGLE", source, 100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(4L, 14L, parsed)));

        assertThrows(IllegalStateException.class, () -> service.project(task()));
        verify(programMapper, never()).insert(any(RpglemaProgramModelDO.class));
    }


    @Test void deviceAndBinderStructuresNeverGenerateProgramOrDatabaseModels() {
        var display=parser.parse("DDS_DSPF","SCREEN","     A          R SCREEN",100);
        var binder=parser.parse("BND","INTERFACE","STRPGMEXP\nEXPORT SYMBOL('Sample')\nENDPGMEXP",100);
        when(parseResultMapper.selectListByTaskId(41L)).thenReturn(List.of(snapshot(21L,121L,display),snapshot(22L,122L,binder)));
        var outcome=service.project(task());
        assertEquals(0,outcome.programCount());assertEquals(0,outcome.dbFileCount());
        assertEquals(0,outcome.partialSourceCount());
        verify(programMapper,never()).insert(any(RpglemaProgramModelDO.class));
        verify(dbFileMapper,never()).insert(any(RpglemaDbFileModelDO.class));
    }

    private RpglemaAnalysisTaskDO task() {
        RpglemaAnalysisTaskDO task = new RpglemaAnalysisTaskDO();
        task.setId(41L);
        task.setProjectId(9L);
        return task;
    }

    private RpglemaSourceParseResultDO snapshot(Long id, Long sourceId, RpglemaLightParseResult parsed) {
        RpglemaSourceParseResultDO result = new RpglemaSourceParseResultDO();
        result.setId(id);
        result.setProjectId(9L);
        result.setTaskId(41L);
        result.setSourceFileId(sourceId);
        result.setUploadBatchId(31L);
        result.setParserVersion(RpglemaLightSourceParser.VERSION);
        result.setParseStatus("SUCCESS");
        result.setObjectName(parsed.getObjectName());
        result.setObjectType(parsed.getObjectType());
        result.setSourceChecksum("a".repeat(64));
        result.setFactCount(parsed.factCount());
        result.setResultJson(JsonUtils.toJsonString(parsed));
        result.setResultDigest(cn.fleet.app.rpglema.service.analysis.RpglemaParserSnapshots.digest(result.getResultJson()));
        return result;
    }
}
