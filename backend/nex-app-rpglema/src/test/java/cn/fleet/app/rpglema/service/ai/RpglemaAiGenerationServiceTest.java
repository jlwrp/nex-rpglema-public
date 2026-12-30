package cn.fleet.app.rpglema.service.ai;

import cn.fleet.app.rpglema.config.RpglemaAiProperties;
import cn.fleet.app.rpglema.controller.admin.ai.vo.RpglemaAiConfirmReqVO;
import cn.fleet.app.rpglema.controller.admin.ai.vo.RpglemaAiGenerateReqVO;
import cn.fleet.app.rpglema.dal.dataobject.ai.RpglemaAiGenerationRecordDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProgramModelDO;
import cn.fleet.app.rpglema.dal.mysql.ai.RpglemaAiGenerationRecordMapper;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProgramModelMapper;
import cn.fleet.app.rpglema.dal.mysql.planning.RpglemaMigrationSuggestionMapper;
import cn.fleet.app.rpglema.dal.mysql.planning.RpglemaRoadmapStageMapper;
import cn.fleet.app.rpglema.dal.mysql.planning.RpglemaTestSuggestionMapper;
import cn.fleet.app.rpglema.dal.mysql.risk.RpglemaRiskCandidateMapper;
import cn.fleet.app.rpglema.dal.mysql.rule.RpglemaBusinessRuleCandidateMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.atomic.AtomicLong;
import java.util.List;
import java.net.http.HttpTimeoutException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaAiGenerationServiceTest {
    @Mock RpglemaAiProvider provider; @Mock RpglemaAiGenerationRecordMapper recordMapper;
    @Mock RpglemaAnalysisTaskMapper taskMapper; @Mock RpglemaProjectService projectService;
    @Mock RpglemaProgramModelMapper programMapper; @Mock RpglemaBusinessRuleCandidateMapper ruleMapper;
    @Mock RpglemaRiskCandidateMapper riskMapper; @Mock RpglemaMigrationSuggestionMapper migrationMapper;
    @Mock RpglemaTestSuggestionMapper testMapper; @Mock RpglemaRoadmapStageMapper roadmapStageMapper;
    RpglemaAiGenerationService service; RpglemaAiProperties properties; RpglemaAiGenerationRecordDO inserted;

    @BeforeEach void setUp() {
        service = new RpglemaAiGenerationService(); properties = new RpglemaAiProperties();
        ReflectionTestUtils.setField(service, "properties", properties); ReflectionTestUtils.setField(service, "provider", provider);
        ReflectionTestUtils.setField(service, "recordMapper", recordMapper); ReflectionTestUtils.setField(service, "taskMapper", taskMapper);
        ReflectionTestUtils.setField(service, "projectService", projectService);
        ReflectionTestUtils.setField(service, "programMapper", programMapper); ReflectionTestUtils.setField(service, "ruleMapper", ruleMapper);
        ReflectionTestUtils.setField(service, "riskMapper", riskMapper); ReflectionTestUtils.setField(service, "migrationMapper", migrationMapper);
        ReflectionTestUtils.setField(service, "testMapper", testMapper); ReflectionTestUtils.setField(service, "roadmapStageMapper", roadmapStageMapper);
        var task = new RpglemaAnalysisTaskDO(); task.setId(7L); task.setProjectId(8L); when(taskMapper.selectById(7L)).thenReturn(task);
        when(projectService.isProjectOwnerOrAdmin(8L, 9L)).thenReturn(true);
        var program = new RpglemaProgramModelDO(); program.setId(11L); program.setProjectId(8L);
        program.setProgramName("ORDERFLOW"); program.setProgramType("RPGLE"); program.setInferredEntryFlag(true);
        when(programMapper.selectListByTaskId(7L)).thenReturn(List.of(program));
        AtomicLong ids = new AtomicLong(100L);
        doAnswer(i -> { inserted = i.getArgument(0); inserted.setId(ids.getAndIncrement()); return 1; })
                .when(recordMapper).insert(any(RpglemaAiGenerationRecordDO.class));
    }

    @Test void disabledModeCreatesAuditableAttemptWithoutCallingProvider() {
        var record = service.generate(8L, request(), 9L);
        assertEquals("DISABLED", record.getGenerationStatus()); assertNull(record.getOutputContent());
        assertEquals("PENDING", record.getConfirmStatus());
        assertTrue(record.getSourceRefs().contains("\"type\":\"TASK\""));
        assertTrue(record.getSourceRefs().contains("\"type\":\"PROGRAM\""));
        verifyNoInteractions(provider);
    }

    @Test void successfulOutputIsBoundedAndRequiresExplicitConfirmation() throws Exception {
        properties.setEnabled(true); properties.setApiKey("runtime-only"); properties.setMaxOutputChars(5);
        when(provider.generate(any())).thenReturn("123456789");
        var record = service.generate(8L, request(), 9L);
        assertEquals("SUCCESS", record.getGenerationStatus()); assertEquals("12345", record.getOutputContent());
        verify(provider).generate(argThat(prompt -> prompt.contains("ORDERFLOW") && prompt.contains("taskId=7")));
        when(recordMapper.selectById(record.getId())).thenReturn(record);
        var confirmation = new RpglemaAiConfirmReqVO(); confirmation.setConfirmStatus("CONFIRMED"); confirmation.setManualRemark(" reviewed ");
        service.confirm(8L, record.getId(), confirmation, 9L);
        assertEquals("CONFIRMED", record.getConfirmStatus()); assertEquals(9L, record.getConfirmedBy());
        assertNotNull(record.getConfirmedTime()); assertEquals("reviewed", record.getManualRemark());
        verify(recordMapper).updateById(record);
        confirmation.setConfirmStatus("IGNORED"); service.confirm(8L, record.getId(), confirmation, 9L);
        assertEquals("IGNORED", record.getConfirmStatus());
        assertTrue(service.status(8L, 9L).apiKeyConfigured());
    }

    @Test void failedAndTimedOutRetriesAreAppendOnlyAndRedactRuntimeSecret() throws Exception {
        properties.setEnabled(true); properties.setApiKey("runtime-only");
        when(provider.generate(any())).thenThrow(new IllegalStateException("provider rejected runtime-only"));
        var failed = service.generate(8L, request(), 9L);
        assertEquals("FAILED", failed.getGenerationStatus()); assertFalse(failed.getErrorMessage().contains("runtime-only"));
        assertTrue(failed.getErrorMessage().contains("***"));
        when(recordMapper.selectById(failed.getId())).thenReturn(failed);
        reset(provider); when(provider.generate(any())).thenThrow(new RuntimeException(new HttpTimeoutException("slow")));
        var retried = service.retry(8L, failed.getId(), 9L);
        assertEquals("TIMEOUT", retried.getGenerationStatus()); assertEquals(failed.getId(), retried.getRetryOfId());
        assertNotEquals(failed.getId(), retried.getId());
    }

    private static RpglemaAiGenerateReqVO request() {
        var request = new RpglemaAiGenerateReqVO(); request.setTaskId(7L); request.setTargetType("PROGRAM");
        request.setTargetId(11L); request.setGenerationType("SUMMARY"); request.setPromptSummary("program facts"); return request;
    }
}
