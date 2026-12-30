package cn.fleet.app.rpglema.service.rule;

import cn.fleet.app.rpglema.controller.admin.rule.vo.*;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.rule.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.rule.*;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.framework.common.pojo.PageResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaBusinessRuleQueryServiceTest {
    @Mock RpglemaProjectService projectService; @Mock RpglemaAnalysisTaskMapper taskMapper;
    @Mock RpglemaBusinessRuleProjectionManifestMapper manifestMapper;
    @Mock RpglemaBusinessRuleCandidateMapper candidateMapper; @Mock RpglemaBusinessRuleDecisionMapper decisionMapper;
    RpglemaBusinessRuleQueryService service;

    @BeforeEach void setup() {
        service = new RpglemaBusinessRuleQueryService();
        ReflectionTestUtils.setField(service, "projectService", projectService);
        ReflectionTestUtils.setField(service, "taskMapper", taskMapper);
        ReflectionTestUtils.setField(service, "manifestMapper", manifestMapper);
        ReflectionTestUtils.setField(service, "candidateMapper", candidateMapper);
        ReflectionTestUtils.setField(service, "decisionMapper", decisionMapper);
    }

    @Test void summaryAndPageKeepPendingDistinctFromManualDecision() {
        published(); RpglemaBusinessRuleDecisionDO decision = decision(7L, "CONFIRMED");
        when(decisionMapper.selectByTaskAndStatus(41L, null)).thenReturn(List.of(decision));
        var summary = service.summary(9L, 41L, 1L);
        assertEquals("AVAILABLE", summary.getState()); assertEquals(1, summary.getPendingCount());
        RpglemaBusinessRulePageReqVO request = new RpglemaBusinessRulePageReqVO();
        request.setTaskId(41L); request.setPageNo(1); request.setPageSize(20);
        when(candidateMapper.selectPageByTask(eq(9L), eq(request), isNull()))
                .thenReturn(new PageResult<>(List.of(candidate(7L), candidate(8L)), 2L));
        when(decisionMapper.selectByCandidateIds(any())).thenReturn(List.of(decision));
        var page = service.page(9L, request, 1L);
        assertEquals("CONFIRMED", page.getList().get(0).getDecisionStatus());
        assertEquals("PENDING", page.getList().get(1).getDecisionStatus());
    }

    @Test void blankOptionalPageFiltersAreNormalizedAsAbsent() {
        published();
        RpglemaBusinessRulePageReqVO request = new RpglemaBusinessRulePageReqVO();
        request.setTaskId(41L); request.setPageNo(1); request.setPageSize(20);
        request.setRuleType(""); request.setCertainty("  "); request.setKeyword("");
        when(candidateMapper.selectPageByTask(eq(9L), eq(request), isNull()))
                .thenReturn(new PageResult<>(List.of(), 0L));
        when(decisionMapper.selectByCandidateIds(List.of())).thenReturn(List.of());

        assertEquals(0L, service.page(9L, request, 1L).getTotal());
        assertNull(request.getRuleType()); assertNull(request.getCertainty()); assertNull(request.getKeyword());
    }

    @Test void onlyOwnerOrAdminCanCreateDecisionOverlay() {
        published(); when(decisionMapper.selectByTaskAndStatus(41L, null)).thenReturn(List.of());
        when(candidateMapper.selectByTaskAndId(41L, 7L)).thenReturn(candidate(7L));
        RpglemaBusinessRuleDecisionReqVO request = new RpglemaBusinessRuleDecisionReqVO();
        request.setDecisionStatus("CONFIRMED"); request.setManualRemark(" reviewed ");
        assertThrows(RuntimeException.class, () -> service.decide(9L, 41L, 7L, request, 1L));
        when(projectService.isProjectOwnerOrAdmin(9L, 1L)).thenReturn(true);
        service.decide(9L, 41L, 7L, request, 1L);
        verify(decisionMapper).insert(argThat((RpglemaBusinessRuleDecisionDO row) -> "reviewed".equals(row.getManualRemark())
                && Long.valueOf(1L).equals(row.getDecidedBy())));
    }

    private void published() {
        RpglemaAnalysisTaskDO task = new RpglemaAnalysisTaskDO(); task.setId(41L); task.setProjectId(9L);
        task.setTaskStatus("SUCCESS"); when(taskMapper.selectById(41L)).thenReturn(task);
        RpglemaBusinessRuleProjectionManifestDO manifest = new RpglemaBusinessRuleProjectionManifestDO();
        manifest.setTaskId(41L); manifest.setProjectionVersion("RULE-1"); manifest.setCandidateCount(2);
        manifest.setRuleDigest("a".repeat(64)); when(manifestMapper.selectByTaskId(41L)).thenReturn(manifest);
    }
    private RpglemaBusinessRuleCandidateDO candidate(Long id) {
        var row = new RpglemaBusinessRuleCandidateDO(); row.setId(id); row.setProjectId(9L); row.setTaskId(41L);
        row.setRuleTitle("规则" + id); row.setRuleSummary("摘要"); return row;
    }
    private RpglemaBusinessRuleDecisionDO decision(Long candidateId, String status) {
        var row = new RpglemaBusinessRuleDecisionDO(); row.setCandidateId(candidateId); row.setDecisionStatus(status);
        return row;
    }
}
