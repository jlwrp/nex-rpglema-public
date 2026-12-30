package cn.fleet.app.rpglema.service.risk;

import cn.fleet.app.rpglema.dal.dataobject.analysis.*;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageProjectionManifestDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageEvidenceDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.*;
import cn.fleet.app.rpglema.dal.dataobject.risk.*;
import cn.fleet.app.rpglema.dal.dataobject.rule.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageProjectionManifestMapper;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageEvidenceMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.dal.mysql.risk.*;
import cn.fleet.app.rpglema.dal.mysql.rule.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaRiskProjectionServiceTest {
    @Mock RpglemaRelationProjectionManifestMapper relationManifestMapper; @Mock RpglemaLineageProjectionManifestMapper lineageManifestMapper;
    @Mock RpglemaBusinessRuleProjectionManifestMapper ruleManifestMapper; @Mock RpglemaSourceParseResultMapper parseResultMapper;
    @Mock RpglemaLineageEvidenceMapper lineageEvidenceMapper; @Mock RpglemaDbFileModelMapper dbFileModelMapper;
    @Mock RpglemaCopyRelationMapper copyMapper; @Mock RpglemaCallRelationMapper callMapper; @Mock RpglemaFileAccessRelationMapper fileAccessMapper;
    @Mock RpglemaDbFileRelationMapper dbFileMapper; @Mock RpglemaBusinessRuleCandidateMapper ruleCandidateMapper;
    @Mock RpglemaRiskProjectionManifestMapper manifestMapper; @Mock RpglemaRiskCandidateMapper candidateMapper;
    RpglemaRiskProjectionService service; List<RpglemaRiskCandidateDO> inserted; RpglemaRiskProjectionManifestDO published;

    @BeforeEach void setUp() {
        service = new RpglemaRiskProjectionService(); inserted = new ArrayList<>();
        for (String field : List.of("relationManifestMapper","lineageManifestMapper","ruleManifestMapper","parseResultMapper","lineageEvidenceMapper","dbFileModelMapper","copyMapper","callMapper","fileAccessMapper","dbFileMapper","ruleCandidateMapper","manifestMapper","candidateMapper"))
            ReflectionTestUtils.setField(service, field, switch (field) { case "relationManifestMapper" -> relationManifestMapper; case "lineageManifestMapper" -> lineageManifestMapper;
                case "ruleManifestMapper" -> ruleManifestMapper; case "parseResultMapper" -> parseResultMapper;
                case "lineageEvidenceMapper" -> lineageEvidenceMapper; case "dbFileModelMapper" -> dbFileModelMapper;
                case "copyMapper" -> copyMapper; case "callMapper" -> callMapper;
                case "fileAccessMapper" -> fileAccessMapper; case "dbFileMapper" -> dbFileMapper; case "ruleCandidateMapper" -> ruleCandidateMapper;
                case "manifestMapper" -> manifestMapper; default -> candidateMapper; });
        doAnswer(invocation -> { RpglemaRiskCandidateDO item = invocation.getArgument(0); item.setId(100L + inserted.size()); inserted.add(item); return 1; }).when(candidateMapper).insert(any(RpglemaRiskCandidateDO.class));
        doAnswer(invocation -> { published = invocation.getArgument(0); published.setId(90L); return 1; }).when(manifestMapper).insert(any(RpglemaRiskProjectionManifestDO.class));
        when(copyMapper.selectListByTaskId(7L)).thenReturn(List.of()); when(dbFileMapper.selectListByTaskId(7L)).thenReturn(List.of());
        when(lineageEvidenceMapper.selectListByTaskId(7L)).thenReturn(List.of());
        when(dbFileModelMapper.selectListByTaskId(7L)).thenReturn(List.of());
    }

    @Test void systemCallsDoNotCreateMissingSourceRisksButDynamicAndUnknownCallsDo() {
        var relation = new RpglemaRelationProjectionManifestDO(); relation.setId(1L); relation.setProjectionVersion("RELATION-3"); relation.setProjectionStatus("COMPLETED");
        var lineage = new RpglemaLineageProjectionManifestDO(); lineage.setId(2L); lineage.setProjectionVersion("LINEAGE-1"); lineage.setProjectionStatus("COMPLETED");
        var rule = new RpglemaBusinessRuleProjectionManifestDO(); rule.setId(3L); rule.setProjectionVersion("RULE-1"); rule.setProjectionStatus("COMPLETED");
        when(relationManifestMapper.selectByTaskId(7L)).thenReturn(relation);
        when(lineageManifestMapper.selectByTaskId(7L)).thenReturn(lineage);
        when(ruleManifestMapper.selectByTaskId(7L)).thenReturn(rule);
        var system = new RpglemaCallRelationDO(); system.setId(12L); system.setCallName("QCMDEXC"); system.setCallType("CALL"); system.setCallCategory("SYSTEM"); system.setResolutionStatus("EXTERNAL");
        var dynamic = new RpglemaCallRelationDO(); dynamic.setId(13L); dynamic.setCallName("&PGM"); dynamic.setCallType("DYNAMIC"); dynamic.setCallCategory("DYNAMIC"); dynamic.setResolutionStatus("UNRESOLVED");
        var unknown = new RpglemaCallRelationDO(); unknown.setId(14L); unknown.setCallName("QBUSINESS"); unknown.setCallType("CALL"); unknown.setCallCategory("UNKNOWN_EXTERNAL"); unknown.setResolutionStatus("UNRESOLVED");
        when(callMapper.selectListByTaskId(7L)).thenReturn(List.of(system,dynamic,unknown));
        var task = new RpglemaAnalysisTaskDO(); task.setId(7L); task.setProjectId(8L);
        assertEquals(2,service.project(task).riskCount());
        assertEquals(Set.of("DYNAMIC","DEPENDENCY"),inserted.stream().map(RpglemaRiskCandidateDO::getRiskCategory).collect(java.util.stream.Collectors.toSet()));
        assertTrue(inserted.stream().noneMatch(r -> r.getEvidenceId().equals(12L)));
    }

    @Test void projectsProvableRisksWithFrozenScoreAndReplaysDeterministically() {
        var relation = new RpglemaRelationProjectionManifestDO(); relation.setId(1L); relation.setProjectionVersion("RELATION-2"); relation.setProjectionStatus("COMPLETED");
        var lineage = new RpglemaLineageProjectionManifestDO(); lineage.setId(2L); lineage.setProjectionVersion("LINEAGE-1"); lineage.setProjectionStatus("COMPLETED");
        var ruleManifest = new RpglemaBusinessRuleProjectionManifestDO(); ruleManifest.setId(3L); ruleManifest.setProjectionVersion("RULE-1"); ruleManifest.setProjectionStatus("COMPLETED");
        when(relationManifestMapper.selectByTaskId(7L)).thenReturn(relation); when(lineageManifestMapper.selectByTaskId(7L)).thenReturn(lineage); when(ruleManifestMapper.selectByTaskId(7L)).thenReturn(ruleManifest);
        var parse = new RpglemaSourceParseResultDO(); parse.setId(11L); parse.setSourceFileId(21L); parse.setParseStatus("PARTIAL"); parse.setErrorMessage("RESULT_LIMIT");
        when(parseResultMapper.selectListByTaskId(7L)).thenReturn(List.of(parse));
        var call = new RpglemaCallRelationDO(); call.setId(12L); call.setSourceFileId(21L); call.setCallerProgramId(31L); call.setCallName("TARGET"); call.setCallType("DYNAMIC"); call.setResolutionStatus("UNRESOLVED"); call.setSourceLine(4);
        when(callMapper.selectListByTaskId(7L)).thenReturn(List.of(call));
        var keyTable = new RpglemaDbFileModelDO(); keyTable.setId(44L); keyTable.setManualKeyTableFlag(true);
        when(dbFileModelMapper.selectListByTaskId(7L)).thenReturn(List.of(keyTable));
        var access = new RpglemaFileAccessRelationDO(); access.setId(13L); access.setSourceFileId(21L); access.setCallerProgramId(31L); access.setObjectName("ORDERS"); access.setOperation("DELETE"); access.setResolutionStatus("RESOLVED"); access.setTargetDbFileId(44L); access.setSourceLine(5);
        when(fileAccessMapper.selectListByTaskId(7L)).thenReturn(List.of(access));
        var lineageEvidence = new RpglemaLineageEvidenceDO(); lineageEvidence.setId(15L); lineageEvidence.setSourceFileId(21L); lineageEvidence.setOwnerProgramId(31L);
        lineageEvidence.setRelationType("FILE_FIELD_USE"); lineageEvidence.setSourceName("ORDERS"); lineageEvidence.setTargetName("STATUS");
        lineageEvidence.setResolutionStatus("UNRESOLVED"); lineageEvidence.setStartLine(7); lineageEvidence.setStatementText("status = :value");
        when(lineageEvidenceMapper.selectListByTaskId(7L)).thenReturn(List.of(lineageEvidence));
        var rule = new RpglemaBusinessRuleCandidateDO(); rule.setId(14L); rule.setSourceFileId(21L); rule.setOwnerProgramId(31L); rule.setRuleTitle("订单校验"); rule.setStartLine(6); rule.setStatementText("IF INVALID"); rule.setCertainty("HIGH");
        when(ruleCandidateMapper.selectListByTaskId(7L)).thenReturn(List.of(rule));
        var task = new RpglemaAnalysisTaskDO(); task.setId(7L); task.setProjectId(8L);

        var outcome = service.project(task);
        assertEquals(5, outcome.riskCount()); assertEquals(new BigDecimal("45.00"), outcome.riskScore());
        assertEquals(List.of("DATA","DYNAMIC","LINEAGE","PARSE_COMPLETENESS","RULE"), inserted.stream().map(RpglemaRiskCandidateDO::getRiskCategory).sorted().toList());
        assertEquals("CRITICAL", inserted.stream().filter(item -> "DATA".equals(item.getRiskCategory())).findFirst().orElseThrow().getRiskLevel());
        assertNotNull(published); assertEquals(64, published.getRiskDigest().length());

        when(manifestMapper.selectByTaskId(7L)).thenReturn(published); when(candidateMapper.selectListByTaskId(7L)).thenReturn(inserted);
        assertEquals(outcome, service.project(task)); verify(candidateMapper, times(5)).insert(any(RpglemaRiskCandidateDO.class));
    }
}
