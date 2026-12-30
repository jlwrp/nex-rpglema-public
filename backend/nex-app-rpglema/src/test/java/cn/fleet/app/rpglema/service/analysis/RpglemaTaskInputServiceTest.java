package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceVersionDO;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceVersionMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaTaskInputServiceTest {
    @Mock private RpglemaProjectService projects;
    @Mock private RpglemaSourceVersionMapper versions;
    private RpglemaTaskInputService service;

    @BeforeEach void setUp() {
        service = new RpglemaTaskInputService();
        ReflectionTestUtils.setField(service, "projectService", projects);
        ReflectionTestUtils.setField(service, "versionMapper", versions);
    }

    @Test void rejectsUnauthorizedProjectBeforeReadingVersions() {
        when(projects.getProject(9L, 7L)).thenThrow(new IllegalStateException("denied"));
        assertThrows(IllegalStateException.class, () -> service.describe(9L, List.of(10L), 7L));
        verifyNoInteractions(versions);
    }

    @Test void resolvesOnlyTheTasksInputBatchAndRejectsForeignRows() {
        when(versions.selectPublishedInputs(9L, List.of(10L))).thenReturn(List.of(
                version(11L, 9L, 10L, "historical-input"),
                version(12L, 9L, 99L, "new-head"),
                version(13L, 8L, 10L, "foreign-project")));
        var result = service.describe(9L, List.of(10L), 7L);
        assertEquals(1, result.size());
        assertEquals("historical-input", result.get(10L).versionName());
        assertEquals(11L, result.get(10L).versionId());
        assertEquals("SOURCE_VERSION", result.get(10L).type());
    }

    @Test void ambiguousInputsRemainUnknownRatherThanChoosingNewestVersion() {
        when(versions.selectPublishedInputs(9L, List.of(10L))).thenReturn(List.of(
                version(11L, 9L, 10L, "one"), version(12L, 9L, 10L, "two")));
        var input = service.describe(9L, List.of(10L), 7L).get(10L);
        assertEquals("UNKNOWN", input.type());
        assertNull(input.versionId());
        assertNull(input.versionName());
    }

    @Test void noVersionMappingDoesNotSubstituteTheCurrentProjectHead() {
        when(versions.selectPublishedInputs(9L, List.of(10L))).thenReturn(List.of());
        assertTrue(service.describe(9L, List.of(10L), 7L).isEmpty());
        assertTrue(service.describe(9L, List.of(), 7L).isEmpty());
        verify(versions, times(1)).selectPublishedInputs(9L, List.of(10L));
        verifyNoMoreInteractions(versions);
    }

    private RpglemaSourceVersionDO version(long id, long projectId, long batchId, String name) {
        var row = new RpglemaSourceVersionDO();
        row.setId(id); row.setProjectId(projectId); row.setAnalysisBatchId(batchId); row.setVersionName(name);
        return row;
    }
}
