package cn.fleet.app.rpglema.service.semantic;

import cn.fleet.app.rpglema.config.analysis.RpglemaAnalysisProperties;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.semantic.RpglemaSemanticSnapshotDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.app.rpglema.dal.mysql.semantic.RpglemaSemanticSnapshotMapper;
import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaSemanticSnapshotServiceTest {
    @Mock private RpglemaSemanticSnapshotMapper snapshotMapper;
    private RpglemaSemanticSnapshotService service;
    private RpglemaAnalysisProperties properties;
    private final AtomicReference<RpglemaSemanticSnapshotDO> stored = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        service = new RpglemaSemanticSnapshotService();
        properties = new RpglemaAnalysisProperties();
        ReflectionTestUtils.setField(service, "snapshotMapper", snapshotMapper);
        ReflectionTestUtils.setField(service, "parser", new RpglemaSemanticSourceParser());
        ReflectionTestUtils.setField(service, "analysisProperties", properties);
        when(snapshotMapper.selectByTaskIdAndSourceFileId(21L, 31L)).thenAnswer(invocation -> stored.get());
        doAnswer(invocation -> {
            stored.set(invocation.getArgument(0));
            return 1;
        }).when(snapshotMapper).insert(any(RpglemaSemanticSnapshotDO.class));
    }

    @Test
    void bindsLightSnapshotAndVerifiesDeterministicReplay() {
        RpglemaSemanticCaptureOutcome first = service.capture(task(), source(), parseResult(),
                "**free\ntotal = quantity * price;\n");
        RpglemaSemanticCaptureOutcome second = service.capture(task(), source(), parseResult(),
                "**free\ntotal = quantity * price;\n");

        assertTrue(first.complete());
        assertEquals(first, second);
        RpglemaSemanticSnapshotDO row = stored.get();
        assertEquals(41L, row.getParseResultId());
        assertEquals("a".repeat(64), row.getSourceChecksum());
        assertEquals(RpglemaSemanticSourceParser.VERSION, row.getSemanticVersion());
        assertEquals(64, row.getSemanticDigest().length());
        assertFalse(row.getResultJson().contains("storage"));
        verify(snapshotMapper, times(1)).insert(any(RpglemaSemanticSnapshotDO.class));
    }

    @Test
    void rejectsChangedEvidenceForSameTaskAndSource() {
        service.capture(task(), source(), parseResult(), "**free\na = b;\n");
        assertThrows(IllegalStateException.class,
                () -> service.capture(task(), source(), parseResult(), "**free\na = c;\n"));
    }

    @Test
    void persistsOnlySanitizedCodeWhenFactLimitIsExceeded() {
        properties.setMaxFactsPerFile(1);
        RpglemaSemanticCaptureOutcome outcome = service.capture(task(), source(), parseResult(),
                "**free\na = b;\nc = d;\n");

        assertFalse(outcome.complete());
        assertEquals("SEMANTIC_RESULT_LIMIT", outcome.diagnosticCode());
        assertEquals("PARTIAL", stored.get().getExtractionStatus());
        assertNull(stored.get().getResultJson());
        assertNull(stored.get().getSemanticDigest());
        assertEquals("SEMANTIC_RESULT_LIMIT", stored.get().getErrorCode());
    }

    private RpglemaAnalysisTaskDO task() {
        RpglemaAnalysisTaskDO task = new RpglemaAnalysisTaskDO();
        task.setId(21L);
        task.setProjectId(11L);
        return task;
    }

    private RpglemaSourceFileDO source() {
        RpglemaSourceFileDO source = new RpglemaSourceFileDO();
        source.setId(31L);
        source.setProjectId(11L);
        source.setUploadBatchId(51L);
        return source;
    }

    private RpglemaSourceParseResultDO parseResult() {
        RpglemaSourceParseResultDO result = new RpglemaSourceParseResultDO();
        result.setId(41L);
        result.setProjectId(11L);
        result.setTaskId(21L);
        result.setSourceFileId(31L);
        result.setUploadBatchId(51L);
        result.setObjectName("DEMO");
        result.setObjectType(RpglemaSourceFileType.RPGLE);
        result.setSourceChecksum("a".repeat(64));
        return result;
    }
}
