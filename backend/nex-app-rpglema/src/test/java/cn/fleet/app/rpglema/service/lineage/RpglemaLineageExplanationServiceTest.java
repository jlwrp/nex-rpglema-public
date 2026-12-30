package cn.fleet.app.rpglema.service.lineage;

import cn.fleet.app.rpglema.controller.admin.lineage.vo.RpglemaLineageEvidenceRespVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageEvidenceDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper;
import cn.fleet.app.rpglema.service.analysis.RpglemaLightParseResult;
import cn.fleet.app.rpglema.service.analysis.RpglemaParserSnapshots;
import cn.fleet.framework.common.util.json.JsonUtils;
import cn.fleet.framework.common.util.object.BeanUtils;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class RpglemaLineageExplanationServiceTest {
    @BeforeAll static void metadata() {
        var assistant = new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), "lineage-explanation");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, RpglemaSourceParseResultDO.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, RpglemaDbFileModelDO.class);
    }
    @Mock RpglemaSourceParseResultMapper parseMapper;
    @Mock RpglemaDbFileModelMapper dbMapper;
    RpglemaLineageExplanationService service;
    @BeforeEach void setup() {
        service=new RpglemaLineageExplanationService();
        ReflectionTestUtils.setField(service,"parseMapper",parseMapper);
        ReflectionTestUtils.setField(service,"dbFileMapper",dbMapper);
        lenient().when(dbMapper.selectList(any())).thenReturn(List.of());
    }
    @Test void explainsMissingDeclaredModelWithoutInventingRecordFormatOwnershipOrChangingEvidence() {
        var row=evidence(); var out=output(row); var snapshot=snapshot("WRITE");
        when(parseMapper.selectList(any())).thenReturn(List.of(snapshot));
        String before=JsonUtils.toJsonString(row);
        service.explain(9L,41L,List.of(row),List.of(out));
        assertEquals("WRITE",out.getOperation());
        assertEquals("DECLARED_MODELS_MISSING",out.getResolutionReasonCode());
        assertTrue(out.getResolutionExplanation().contains("BIFM25"));
        assertTrue(out.getResolutionExplanation().contains("BIRM25"));
        assertEquals("UNRESOLVED",out.getResolutionStatus()); assertNull(out.getResolvedDbFileId());
        assertEquals(before,JsonUtils.toJsonString(row));
        assertFalse(JsonUtils.toJsonString(out).contains("resultJson"));
    }
    @Test void distinguishesPresentDefinitionButStoredRecordFormatLinkMissing() {
        when(parseMapper.selectList(any())).thenReturn(List.of(snapshot("UPDATE")));
        var model=new RpglemaDbFileModelDO(); model.setProjectId(9L);model.setTaskId(41L);model.setObjectName("BIFM25");
        when(dbMapper.selectList(any())).thenReturn(List.of(model));
        var row=evidence();var out=output(row);service.explain(9L,41L,List.of(row),List.of(out));
        assertEquals("UPDATE",out.getOperation());
        assertEquals("RECORD_FORMAT_NOT_LINKED",out.getResolutionReasonCode());
        assertNull(out.getResolvedDbFileId());
    }
    @Test void refusesForeignOrCorruptedSnapshotsAndDoesNotDeriveOperationsFromThem() {
        for(boolean foreign:List.of(true,false)) {
            var snapshot=snapshot("DELETE");
            if(foreign) snapshot.setTaskId(42L);else snapshot.setResultDigest("0".repeat(64));
            when(parseMapper.selectList(any())).thenReturn(List.of(snapshot));
            var row=evidence();var out=output(row);service.explain(9L,41L,List.of(row),List.of(out));
            assertNull(out.getOperation());assertEquals("SNAPSHOT_UNAVAILABLE",out.getResolutionReasonCode());
            assertFalse(out.getResolutionExplanation().contains("BIFM25"));
        }
    }
    @Test void explainsAmbiguousCandidatesWithoutSelectingOne() {
        when(parseMapper.selectList(any())).thenReturn(List.of());
        var row=evidence();row.setResolutionStatus("AMBIGUOUS");row.setCandidateCount(2);
        var out=output(row);service.explain(9L,41L,List.of(row),List.of(out));
        assertEquals("MULTIPLE_CANDIDATES",out.getResolutionReasonCode());
        assertTrue(out.getResolutionExplanation().contains("2个候选"));assertNull(out.getResolvedDbFileId());
    }
    @Test void distinguishesWriteInsertUpdateDeleteAndMergeAndLeavesUnknownOperationsUnknown() {
        for(String op:List.of("WRITE","INSERT INTO","UPDATE","DELETE FROM","MERGE INTO","READ")) {
            when(parseMapper.selectList(any())).thenReturn(List.of(snapshot(op)));
            var row=evidence();var out=output(row);service.explain(9L,41L,List.of(row),List.of(out));
            assertEquals("READ".equals(op)?null:op.split(" ")[0],out.getOperation());
        }
    }
    @Test void doesNotRequestSnapshotsForAssignmentsOrReturnValues() {
        var row=evidence();row.setRelationType("OUTPUT");row.setParseResultId(null);
        service.explain(9L,41L,List.of(row),List.of(output(row)));
        verifyNoInteractions(parseMapper,dbMapper);
    }
    RpglemaLineageEvidenceDO evidence() {
        var row=new RpglemaLineageEvidenceDO();row.setId(7L);row.setProjectId(9L);row.setTaskId(41L);
        row.setSourceFileId(51L);row.setUploadBatchId(31L);row.setParseResultId(11L);row.setSourceChecksum("a".repeat(64));
        row.setRelationType("DATA_WRITE");row.setTargetName("BIRM25");row.setStartLine(108);row.setEndLine(108);
        row.setResolutionStatus("UNRESOLVED");row.setCandidateCount(0);return row;
    }
    RpglemaLineageEvidenceRespVO output(RpglemaLineageEvidenceDO row) {return BeanUtils.toBean(row,RpglemaLineageEvidenceRespVO.class);}
    RpglemaSourceParseResultDO snapshot(String op) {
        var parsed=new RpglemaLightParseResult();parsed.setParserVersion("LIGHT-3");parsed.setSourceRole("CODE");
        parsed.setObjectName("BIKNL017");parsed.setObjectType("RPGLE");
        parsed.getFileDeclarations().add(new RpglemaLightParseResult.FileDeclaration("BIFM25","FILE",13));
        parsed.getFileAccesses().add(new RpglemaLightParseResult.FileAccess("BIRM25","WRITE",op,108));
        var snapshot=new RpglemaSourceParseResultDO();snapshot.setId(11L);snapshot.setProjectId(9L);snapshot.setTaskId(41L);
        snapshot.setSourceFileId(51L);snapshot.setUploadBatchId(31L);snapshot.setSourceChecksum("a".repeat(64));
        snapshot.setParserVersion("LIGHT-3");snapshot.setObjectName("BIKNL017");snapshot.setObjectType("RPGLE");
        snapshot.setResultJson(JsonUtils.toJsonString(parsed));snapshot.setResultDigest(RpglemaParserSnapshots.digest(snapshot.getResultJson()));
        return snapshot;
    }
}
