package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.dal.dataobject.analysis.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RpglemaFileStructureQueryServiceTest {
    private final RpglemaAnalysisTaskService tasks=mock(RpglemaAnalysisTaskService.class);
    private final RpglemaSourceParseResultMapper parses=mock(RpglemaSourceParseResultMapper.class);
    private RpglemaFileStructureQueryService service() {
        var service=new RpglemaFileStructureQueryService();
        ReflectionTestUtils.setField(service,"taskService",tasks); ReflectionTestUtils.setField(service,"parseMapper",parses);
        var task=new RpglemaAnalysisTaskDO();task.setTaskStatus("PARTIAL");task.setProjectId(1L);task.setId(2L);
        when(tasks.getTask(1L,2L,3L)).thenReturn(task);return service;
    }
    private RpglemaSourceParseResultDO row() {
        var parsed=new RpglemaLightSourceParser().parse("BND","BINDER","STRPGMEXP\nEXPORT SYMBOL('Sample')\nENDPGMEXP",100);
        parsed.setSourceRelativePath("SRC/BINDER.BND");
        var row=new RpglemaSourceParseResultDO();row.setProjectId(1L);row.setTaskId(2L);row.setSourceFileId(4L);
        row.setObjectName("BINDER");row.setObjectType("BND");row.setParserVersion(RpglemaLightSourceParser.VERSION);
        row.setFactCount(parsed.factCount()); row.setParseStatus("SUCCESS");row.setResultJson(JsonUtils.toJsonString(parsed));
        row.setResultDigest(RpglemaParserSnapshots.digest(row.getResultJson()));
        return row;
    }
    @Test void publishedStructureIsReadFromImmutableTaskSnapshot() {
        var service=service();when(parses.selectList(any())).thenReturn(List.of(row()));
        var result=service.query(1L,2L,3L);
        assertEquals("AVAILABLE",result.files().getFirst().state());
        assertEquals("SRC/BINDER.BND",result.files().getFirst().path());
        assertEquals("Sample",result.files().getFirst().facts().getBindings().get(1).getValue());
    }
    @Test void membershipDenialHappensBeforeAnyEvidenceRead() {
        var service=service();doThrow(new IllegalArgumentException("denied")).when(tasks).getTask(1L,2L,3L);
        assertThrows(IllegalArgumentException.class,()->service.query(1L,2L,3L));
        verifyNoInteractions(parses);
    }
    @Test void foreignTaskAndProjectRowsAreRejected() {
        var service=service();var foreign=row();foreign.setProjectId(99L);
        var other=row();other.setTaskId(99L);
        when(parses.selectList(any())).thenReturn(List.of(foreign,other));
        assertTrue(service.query(1L,2L,3L).files().isEmpty());
    }
    @Test void corruptAndLegacyEvidenceAreNotShownAsCurrentStructure() {
        var service=service();var corrupt=row();corrupt.setResultDigest("not-a-digest");
        var old=row();old.setParserVersion("LIGHT-9");
        when(parses.selectList(any())).thenReturn(List.of(corrupt,old));
        assertTrue(service.query(1L,2L,3L).files().stream().allMatch(x->"REANALYSIS_REQUIRED".equals(x.state())&&x.facts()==null));
    }
    @Test void taskMustBePositiveAndTerminal() {
        var service=service();assertThrows(IllegalArgumentException.class,()->service.query(1L,0L,3L));
        var running=new RpglemaAnalysisTaskDO();running.setTaskStatus("RUNNING");when(tasks.getTask(1L,2L,3L)).thenReturn(running);
        assertEquals("TASK_NOT_USABLE",service.query(1L,2L,3L).state());verifyNoInteractions(parses);
    }
}
