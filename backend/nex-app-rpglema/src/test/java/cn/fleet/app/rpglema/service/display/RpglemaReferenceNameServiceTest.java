package cn.fleet.app.rpglema.service.display;

import cn.fleet.app.rpglema.controller.admin.relation.vo.RpglemaCopyRelationRespVO;
import cn.fleet.app.rpglema.controller.admin.ai.vo.RpglemaAiRecordRespVO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProgramModelDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProgramModelMapper;
import cn.fleet.framework.common.pojo.PageResult;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaReferenceNameServiceTest {
    @Mock private RpglemaAnalysisTaskMapper taskMapper;
    @Mock private RpglemaProgramModelMapper programMapper;
    @InjectMocks private RpglemaReferenceNameService service;

    @Test
    void resolvesOnlyReferencedProgramsInTheSameProjectAndTaskInOneQuery() {
        var a = copy(5L, 101L); var b = copy(5L, 101L);
        when(programMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of(
                program(101L, 7L, 5L, "PAYMENT"), program(999L, 7L, 5L, "UNREFERENCED")));
        var page = new PageResult<>(List.of(a, b), 200L);
        assertSame(page, service.enrich(7L, page));
        assertEquals("PAYMENT", a.getReferenceNames().get("ownerProgramId"));
        assertEquals(a.getReferenceNames(), b.getReferenceNames());
        assertEquals(200L, page.getTotal());
        ArgumentCaptor<QueryWrapper> query = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(programMapper).selectList(query.capture());
        assertTrue(query.getValue().getSqlSegment().contains("project_id"));
        assertTrue(query.getValue().getSqlSegment().contains("task_id"));
        assertTrue(query.getValue().getSqlSegment().contains("id IN"));
        assertEquals(101L, a.getOwnerProgramId());
    }

    @Test
    void neverUsesNamesFromAnotherProjectOrHistoricalTask() {
        var a = copy(5L, 101L); var b = copy(5L, 102L);
        when(programMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of(
                program(101L, 8L, 5L, "OTHER_PROJECT"), program(102L, 7L, 6L, "OTHER_TASK")));
        service.enrich(7L, List.of(a, b));
        assertFalse(a.getReferenceNames().containsKey("ownerProgramId"));
        assertFalse(b.getReferenceNames().containsKey("ownerProgramId"));
    }

    @Test
    void unresolvedAndMissingTargetsRemainUnresolvedWithoutInventingNames() {
        var row = copy(5L, null); row.setReferenceName("PAYMENT"); row.setResolutionStatus("AMBIGUOUS");
        service.enrich(7L, row);
        assertEquals("AMBIGUOUS", row.getResolutionStatus());
        assertTrue(row.getReferenceNames().isEmpty());
        verifyNoInteractions(programMapper);
    }

    @Test
    void resolvesAiTargetUsingItsTypeAndTaskWithoutChangingItsIdentifier() {
        var row = new RpglemaAiRecordRespVO(); row.setTaskId(5L); row.setTargetType("PROGRAM"); row.setTargetId(101L);
        when(programMapper.selectList(any(QueryWrapper.class))).thenReturn(List.of(program(101L, 7L, 5L, "PAYMENT")));
        service.enrich(7L, row);
        assertEquals("PAYMENT", row.getReferenceNames().get("targetId"));
        assertEquals(101L, row.getTargetId());
    }

    private RpglemaCopyRelationRespVO copy(Long taskId, Long ownerId) {
        var row = new RpglemaCopyRelationRespVO(); row.setTaskId(taskId); row.setOwnerProgramId(ownerId); return row;
    }
    private RpglemaProgramModelDO program(Long id, Long projectId, Long taskId, String name) {
        var row = new RpglemaProgramModelDO(); row.setId(id); row.setProjectId(projectId);
        row.setTaskId(taskId); row.setProgramName(name); return row;
    }
}
