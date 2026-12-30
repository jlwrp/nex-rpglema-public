package cn.fleet.app.rpglema.service.rule;

import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.*;
import cn.fleet.app.rpglema.dal.dataobject.rule.*;
import cn.fleet.app.rpglema.dal.mysql.lineage.*;
import cn.fleet.app.rpglema.dal.mysql.rule.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaBusinessRuleProjectionServiceTest {
    @Mock RpglemaLineageProjectionManifestMapper lineageManifestMapper;
    @Mock RpglemaLineageEvidenceMapper lineageEvidenceMapper;
    @Mock RpglemaBusinessRuleProjectionManifestMapper manifestMapper;
    @Mock RpglemaBusinessRuleCandidateMapper candidateMapper;
    RpglemaBusinessRuleProjectionService service;
    List<RpglemaBusinessRuleCandidateDO> inserted;
    RpglemaBusinessRuleProjectionManifestDO published;

    @BeforeEach void setup() {
        service = new RpglemaBusinessRuleProjectionService(); inserted = new ArrayList<>();
        ReflectionTestUtils.setField(service, "lineageManifestMapper", lineageManifestMapper);
        ReflectionTestUtils.setField(service, "lineageEvidenceMapper", lineageEvidenceMapper);
        ReflectionTestUtils.setField(service, "manifestMapper", manifestMapper);
        ReflectionTestUtils.setField(service, "candidateMapper", candidateMapper);
    }

    @Test void projectsOnlyProvableCandidateFactsAndReplaysExactly() {
        doAnswer(call -> { inserted.add(call.getArgument(0)); return 1; }).when(candidateMapper)
                .insert(any(RpglemaBusinessRuleCandidateDO.class));
        doAnswer(call -> { published = call.getArgument(0); published.setId(99L); return 1; })
                .when(manifestMapper).insert(any(RpglemaBusinessRuleProjectionManifestDO.class));
        RpglemaAnalysisTaskDO task = new RpglemaAnalysisTaskDO(); task.setId(41L); task.setProjectId(9L);
        RpglemaLineageProjectionManifestDO lineage = new RpglemaLineageProjectionManifestDO();
        lineage.setId(11L); lineage.setTaskId(41L); lineage.setProjectionVersion("LINEAGE-1");
        lineage.setProjectionStatus("COMPLETED"); lineage.setLineageDigest("a".repeat(64));
        when(lineageManifestMapper.selectByTaskId(41L)).thenReturn(lineage);
        when(lineageEvidenceMapper.selectListByTaskId(41L)).thenReturn(List.of(
                fact(1L, "CONDITION", "%EOF(FILE)", "IF %EOF(FILE)"),
                fact(2L, "COMPUTE", "PRICE * QTY", "TOTAL = PRICE * QTY"),
                fact(3L, "DATA_WRITE", null, "UPDATE ORDERPF"),
                fact(4L, "FILE_FIELD_USE", null, "SELECT STATUS")));

        assertEquals(3, service.project(task).candidateCount());
        assertEquals(List.of("VALIDATION", "CALCULATION", "DATA_WRITE"),
                inserted.stream().map(RpglemaBusinessRuleCandidateDO::getRuleType).toList());
        assertEquals(List.of("HIGH", "HIGH", "HIGH"),
                inserted.stream().map(RpglemaBusinessRuleCandidateDO::getCertainty).toList());
        assertEquals("BR-41-000001", inserted.get(0).getRuleNo());
        assertEquals(3, published.getCandidateCount());
        assertEquals(64, published.getRuleDigest().length());

        when(manifestMapper.selectByTaskId(41L)).thenReturn(published);
        when(candidateMapper.selectListByTaskId(41L)).thenReturn(inserted);
        assertEquals(3, service.project(task).candidateCount());
        verify(candidateMapper, times(3)).insert(any(RpglemaBusinessRuleCandidateDO.class));
    }

    @Test void refusesProjectionWithoutCompletedLineage() {
        RpglemaAnalysisTaskDO task = new RpglemaAnalysisTaskDO(); task.setId(41L); task.setProjectId(9L);
        assertThrows(IllegalStateException.class, () -> service.project(task));
        verifyNoInteractions(lineageEvidenceMapper, candidateMapper);
    }

    private RpglemaLineageEvidenceDO fact(Long id, String type, String expression, String statement) {
        RpglemaLineageEvidenceDO row = new RpglemaLineageEvidenceDO(); row.setId(id); row.setProjectId(9L);
        row.setTaskId(41L); row.setSourceFileId(51L); row.setOwnerProgramId(71L); row.setRelationType(type);
        row.setSourceName("ORDERPF"); row.setTargetName("TOTAL"); row.setExpressionText(expression);
        row.setStartLine(id.intValue()); row.setEndLine(id.intValue()); row.setStatementText(statement);
        row.setCertainty("EXPLICIT"); return row;
    }
}
