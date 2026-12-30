package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.*;
import cn.fleet.app.rpglema.controller.admin.model.vo.RpglemaProgramWorkbenchRespVO.Row;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProgramModelDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.service.analysis.*;
import cn.fleet.app.rpglema.service.source.RpglemaSourceService;
import cn.fleet.framework.common.exception.ServiceException;
import cn.fleet.framework.common.util.json.JsonUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaProgramWorkbenchServiceTest {
    @Mock RpglemaModelQueryService models;
    @Mock RpglemaSourceParseResultMapper snapshots;
    @Mock RpglemaCopyRelationMapper copies;
    @Mock RpglemaCallRelationMapper calls;
    @Mock RpglemaFileAccessRelationMapper accesses;
    @Mock RpglemaRelationProjectionManifestMapper manifests;
    @Mock RpglemaSourceService sources;
    @Mock cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper dbFiles;
    @InjectMocks RpglemaProgramWorkbenchService service;
    RpglemaSourceParseResultDO root;
    @BeforeEach void setup() {
        var model = new RpglemaProgramModelDO(); model.setId(3L); model.setProjectId(1L); model.setTaskId(2L); model.setSourceFileId(4L); model.setParseResultId(5L); model.setSourceChecksum("sum");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), "workbench-test"), RpglemaSourceParseResultDO.class);
        lenient().when(models.getProgram(1L, 3L, 2L, 9L)).thenReturn(model);
        root = snapshot("**free\nreturn;\nbegsr INIT;\nendsr;\nbegsr NEXT;\nendsr;", "LIGHT-7");
        lenient().when(snapshots.selectList(any(LambdaQueryWrapper.class))).thenAnswer(call -> List.of(root));
    }
    @Test void structureFiltersAndPaginatesWithoutChangingFullCounts() {
        var request = req("STRUCTURE"); request.setPageSize(1); request.setPageNo(2);
        var page = service.page(1L, 3L, request, 9L);
        assertEquals(2, page.getCounts().get("subroutines")); assertEquals(2, page.getTotal()); assertEquals("NEXT", page.getList().getFirst().getName());
        request.setKeyword("INIT"); request.setPageNo(1); var filtered = service.page(1L, 3L, request, 9L);
        assertEquals(1, filtered.getTotal()); assertEquals(2, filtered.getUnfilteredTotal()); assertEquals(2, filtered.getCounts().get("subroutines"));
        verifyNoInteractions(accesses, calls, copies, manifests, sources);
    }
    @Test void historicalSubroutinesAreUnknownAndDoNotModifySnapshots() {
        root = snapshot("**free\nreturn;", "LIGHT-6");
        String original = root.getResultJson(); var page = service.page(1L, 3L, req("STRUCTURE"), 9L);
        assertFalse(page.getCounts().containsKey("subroutines")); assertTrue(page.getMessage().contains("旧版本")); assertEquals(original, root.getResultJson());
    }
    @Test void tamperedEvidenceCannotBeDisplayed() {
        root.setResultJson(root.getResultJson().replace("INIT", "OTHER"));
        assertThrows(ServiceException.class, () -> service.page(1L, 3L, req("STRUCTURE"), 9L));
    }
    @Test void identificationOnlyDoesNotClaimZeroCallsOrZeroSubroutines() {
        var parsed = new RpglemaLightSourceParser().parse("C", "DEMO", "int demo(void) { return 1; }", 100);
        root.setObjectType("C"); root.setParserVersion(parsed.getParserVersion()); root.setResultJson(JsonUtils.toJsonString(parsed)); root.setResultDigest(RpglemaParserSnapshots.digest(root.getResultJson()));
        var structure = service.page(1L, 3L, req("STRUCTURE"), 9L);
        assertFalse(structure.getCounts().containsKey("subroutines"));
        assertFalse(service.page(1L, 3L, req("CALLS"), 9L).isAvailable());
        verifyNoInteractions(manifests, calls, accesses);
    }
    @Test void foreignTaskSnapshotCannotBeUsedEvenIfItsDigestIsValid() {
        root.setTaskId(77L);
        assertThrows(ServiceException.class, () -> service.page(1L, 3L, req("STRUCTURE"), 9L));
        verifyNoInteractions(sources, calls, copies);
    }
    @Test void unpublishedRelationsAreNotReportedAsZero() {
        var page = service.page(1L, 3L, req("FILES"), 9L);
        assertTrue(page.isAvailable()); assertFalse(page.getCounts().containsKey("positions")); verifyNoInteractions(accesses);
    }
    @Test void fileGroupingIsByTargetAndUnresolvedOccurrencesAreNeverGuessedTogether() {
        Row read = row("F:10", "CUSTOMER", "读"), update = row("F:10", "REC", "更新"), missing = row("U:1", "NAME", "读"), another = row("U:2", "NAME", "读");
        var grouped = RpglemaProgramWorkbenchService.group(List.of(read, update, missing, another));
        assertEquals(3, grouped.size()); assertEquals(2, grouped.getFirst().getOccurrences()); assertEquals(List.of("读", "更新"), grouped.getFirst().getOperations());
        assertEquals("定位", RpglemaProgramWorkbenchService.operation("SETLL", "READ")); assertEquals("交互读写", RpglemaProgramWorkbenchService.operation("EXFMT", "UPDATE"));
    }
    @Test void copyExpansionCannotInspectAnUnrelatedSource() {
        published(); when(copies.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        var request = req("COPIES"); request.setSourceFileId(88L);
        assertThrows(ServiceException.class, () -> service.page(1L, 3L, request, 9L)); verifyNoInteractions(sources);
    }
    @Test void sourceReadsUseTaskChecksumAndBoundedRange() {
        service.content(1L, 3L, 2L, 4L, 3, 20, 9L);
        verify(sources).getVerifiedSourceContent(1L, 4L, "sum", 3, 20, 9L);
        var query = ArgumentCaptor.forClass(LambdaQueryWrapper.class); verify(snapshots).selectList(query.capture());
        var values = query.getValue().getParamNameValuePairs(); query.getValue().getSqlSegment();
        assertTrue(values.values().containsAll(List.of(1L, 2L, 4L)));
    }
    @Test void externalProcedureAliasLocatesTheRealSymbolInsteadOfTheCallerAlias() {
        published();
        var target = snapshot("**free\nctl-opt nomain;\ndcl-proc REAL;\nreturn;\nend-proc;", "LIGHT-7");
        target.setId(66L); target.setSourceFileId(6L); target.setSourceChecksum("target");
        when(snapshots.selectList(any(LambdaQueryWrapper.class))).thenAnswer(call -> {
            LambdaQueryWrapper<?> query = call.getArgument(0); query.getSqlSegment();
            return query.getParamNameValuePairs().values().contains(6L) ? List.of(target) : List.of(root);
        });
        var relation = new RpglemaCallRelationDO(); relation.setId(88L); relation.setSourceLine(2);
        relation.setCallName("ALIAS"); relation.setCallType("CALLP"); relation.setExternalName("REAL");
        relation.setCallCategory("LOCAL"); relation.setResolutionStatus("RESOLVED");
        relation.setTargetProgramId(8L); relation.setTargetProcedureId(9L); relation.setTargetSourceFileId(6L); relation.setTargetSourceChecksum("target");
        when(calls.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(relation));
        var row = service.page(1L, 3L, req("CALLS"), 9L).getList().getFirst();
        assertEquals(3, row.getTargetLine()); assertEquals(6L, row.getTargetSourceFileId());
    }
    @Test void authorizationFailureStopsBeforeReadingAnyTaskEvidence() {
        when(models.getProgram(1L, 3L, 2L, 9L)).thenThrow(new ServiceException(123, "denied"));
        assertThrows(ServiceException.class, () -> service.page(1L, 3L, req("CALLS"), 9L)); verifyNoInteractions(snapshots, copies, calls, sources);
    }
    @Test void parameterAttributesAndDsMembersArePagedWithoutReturningWholeTrees() {
        root = snapshot("**free\ndcl-pi *n; scalar char(8) const; dcl-ds payload; id char(7); amount packed(9:2); end-ds; end-pi;", "LIGHT-8");
        String original = root.getResultJson(); var request = req("PARAMETERS");
        var list = service.page(1L, 3L, request, 9L);
        assertEquals(2, list.getCounts().get("parameters")); assertEquals("SCALAR", list.getList().getFirst().getName());
        assertEquals(8, list.getList().getFirst().getParameterDefinition().getLength());
        assertTrue(list.getList().get(1).getParameterDefinition().getFields().isEmpty());
        request.setGroupKey("PARAM:2"); request.setPageSize(1); request.setPageNo(2);
        var detail = service.page(1L, 3L, request, 9L);
        assertEquals(2, detail.getTotal()); assertEquals("AMOUNT", detail.getList().getFirst().getName());
        assertEquals(2, detail.getParameterDefinition().getFieldCount()); assertEquals(4L, detail.getList().getFirst().getSourceFileId());
        request.setKeyword("ID"); request.setPageNo(1); assertEquals(1, service.page(1L, 3L, request, 9L).getTotal());
        assertEquals(original, root.getResultJson()); verifyNoInteractions(sources, copies, calls, accesses);
    }
    @Test void oldAndUnsupportedParameterAnalysesNeverReportZero() {
        var old = service.page(1L, 3L, req("PARAMETERS"), 9L); assertFalse(old.isAvailable()); assertTrue(old.getCounts().isEmpty());
        root = snapshot("**free\nreturn;", "LIGHT-8");
        var noDeclaration = service.page(1L, 3L, req("PARAMETERS"), 9L);
        assertTrue(noDeclaration.getCounts().isEmpty()); assertTrue(noDeclaration.getMessage().contains("显式入口"));
    }
    @Test void verifiedCopyDefinitionsSupplyParameterAttributesButStaleTargetsDoNot() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(new org.apache.ibatis.builder.MapperBuilderAssistant(new com.baomidou.mybatisplus.core.MybatisConfiguration(), "copy-test"), RpglemaCopyRelationDO.class);
        root = snapshot("**free\n/copy PARAMS\ndcl-pi *n; input likeds(payload); end-pi;", "LIGHT-8"); published();
        var target = snapshot("**free\ndcl-ds payload qualified; id char(7); end-ds;", "LIGHT-8");
        target.setId(6L); target.setSourceFileId(7L); target.setSourceChecksum("copy");
        when(snapshots.selectList(any(LambdaQueryWrapper.class))).thenAnswer(call -> {
            LambdaQueryWrapper<?> query = call.getArgument(0); query.getSqlSegment();
            return query.getParamNameValuePairs().values().contains(7L) ? List.of(target) : List.of(root);
        });
        var relation = new RpglemaCopyRelationDO(); relation.setSourceFileId(4L); relation.setSourceLine(2); relation.setTargetSourceFileId(7L); relation.setTargetSourceChecksum("copy"); relation.setResolutionStatus("RESOLVED");
        when(copies.selectList(any(LambdaQueryWrapper.class))).thenAnswer(call -> {
            LambdaQueryWrapper<?> query = call.getArgument(0); query.getSqlSegment();
            return query.getParamNameValuePairs().values().contains(4L) ? List.of(relation) : List.of();
        });
        var request = req("PARAMETERS"); request.setGroupKey("PARAM:1");
        var detail = service.page(1L, 3L, request, 9L); assertEquals("RESOLVED", detail.getParameterDefinition().getStatus());
        assertEquals(7L, detail.getList().getFirst().getSourceFileId());
        relation.setTargetSourceChecksum("stale");
        assertEquals("UNRESOLVED", service.page(1L, 3L, request, 9L).getParameterDefinition().getStatus());
    }
    @Test void filesOverviewUsesDeclarationsAndKeepsSqlAndUnmatchedUsesOutsideTheFileCount() {
        root = snapshot("**free\ndcl-f master usage(*update:*output) rename(rec:alias);\ndcl-f unused;\nreturn;", "LIGHT-9"); published();
        var read = access("MASTER", "READ", "RPG", 10); var update = access("ALIAS", "UPDATE", "RPG", 20);
        var sql = access("MASTER", "SELECT", "SQL", 30); var other = access("NOTDECLARED", "READ", "RPG", 40);
        when(accesses.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(read, update, sql, other));
        var request = req("FILES"); var page = service.page(1L, 3L, request, 9L);
        assertEquals(2, page.getTotal()); assertEquals(2, page.getCounts().get("declarations")); assertEquals(2, page.getCounts().get("unmatched"));
        var master = page.getList().getFirst(); assertEquals("MASTER", master.getName()); assertEquals(2, master.getOccurrences()); assertEquals(2, master.getStartLine());
        assertEquals(List.of("*UPDATE", "*OUTPUT"), master.getDeclaredUsage()); assertEquals(1L, master.getOperationCounts().get("UPDATE"));
        assertEquals(0, page.getList().get(1).getOccurrences());
        request.setGroupKey(master.getKey()); request.setFilter("UPDATE");
        var detail = service.page(1L, 3L, request, 9L); assertEquals(1, detail.getTotal()); assertEquals(20, detail.getList().getFirst().getStartLine());
        request.setGroupKey("UNDECLARED"); request.setFilter(null);
        assertEquals(2, service.page(1L, 3L, request, 9L).getTotal());
    }
    @Test void sameRecordRenameOnTwoDeclarationsDoesNotChooseTheFirstOwner() {
        root = snapshot("**free\ndcl-f first rename(r:alias);\ndcl-f second rename(s:alias);\nreturn;", "LIGHT-9"); published();
        when(accesses.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(access("ALIAS", "WRITE", "RPG", 8)));
        var page = service.page(1L, 3L, req("FILES"), 9L);
        assertEquals(1, page.getCounts().get("unmatched")); assertTrue(page.getList().stream().allMatch(r -> r.getOccurrences() == 0));
    }
    private RpglemaFileAccessRelationDO access(String name, String opcode, String dialect, int line) {
        var row = new RpglemaFileAccessRelationDO(); row.setObjectName(name); row.setOperation(opcode); row.setAccessDialect(dialect); row.setSourceLine(line); row.setResolutionStatus("UNRESOLVED"); return row;
    }
    private void published() { var manifest = new RpglemaRelationProjectionManifestDO(); manifest.setProjectId(1L); manifest.setTaskId(2L); manifest.setProjectionStatus("COMPLETED"); when(manifests.selectByTaskId(2L)).thenReturn(manifest); }
    private RpglemaProgramWorkbenchReqVO req(String kind) { var r = new RpglemaProgramWorkbenchReqVO(); r.setTaskId(2L); r.setKind(kind); r.setPageNo(1); r.setPageSize(20); return r; }
    private Row row(String key, String name, String op) { var r = new Row(); r.setKey(key); r.setName(name); r.setOccurrences(1); r.getOperations().add(op); return r; }
    private RpglemaSourceParseResultDO snapshot(String source, String version) {
        var parsed = new RpglemaLightSourceParser().parse("RPGLE", "DEMO", source, 100); parsed.setParserVersion(version); parsed.setSourceRelativePath("DEMO.RPGLE");
        var s = new RpglemaSourceParseResultDO(); s.setId(5L); s.setProjectId(1L); s.setTaskId(2L); s.setSourceFileId(4L); s.setSourceChecksum("sum"); s.setParseStatus("SUCCESS"); s.setParserVersion(version); s.setObjectName("DEMO"); s.setObjectType("RPGLE");
        s.setResultJson(JsonUtils.toJsonString(parsed)); s.setResultDigest(RpglemaParserSnapshots.digest(s.getResultJson())); return s;
    }
}
