package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.service.semantic.RpglemaSemanticSourceParser;
import cn.fleet.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Golden business inputs from RaLightSourceParserTest@5a91d03 and the migration review probe. */
class ParserCoreRepairTest {
    private final RpglemaLightSourceParser parser = new RpglemaLightSourceParser();
    private RpglemaLightParseResult parse(String type, String source) { return parser.parse(type, "DEMO", source, 1000); }

    @Test void fixedOperationsHaveRealOperandsWithoutSemicolons() {
        var r = parse("RPGLE", "     C     KEY           CHAIN     CUSTPF\n     C                   UPDATE    ORDPF\n     C                   SETON                                        LR");
        assertEquals("PROGRAM", r.getModelRole());
        assertEquals(2, r.getFileAccesses().size());
        assertEquals("CUSTPF", r.getFileAccesses().get(0).getObjectName());
        assertEquals("UPDATE", r.getFileAccesses().get(1).getOperation());
        assertEquals("ORDPF", r.getFileAccesses().get(1).getObjectName());
        assertEquals(2, r.getFileAccesses().get(1).getLine());
    }
    @Test void fixedRevisionPrefixesIndicatorsAndExtendersKeepTheActualObject() {
        String source = "CUS1+C     KEY           CHAIN(N)  CIRM221" + " ".repeat(60) + "01 CUS1+\n"
                + "V2.1+C*                  UPDATE    COMMENT_FILE\n"
                + "1283+C                   OPEN(E)   CIFM2A\n"
                + "CUS1+C                   EVAL      TOTAL = PRICE" + " ".repeat(60) + "01 REVISION\n"
                + "     C                   RETURN\n";
        var r = parse("RPGLE", source);
        assertEquals(2, r.getFileAccesses().size());
        assertEquals("CIRM221", r.getFileAccesses().getFirst().getObjectName());
        assertEquals("CIFM2A", r.getFileAccesses().getLast().getObjectName());
        assertEquals(5, r.getLineCount());
        var semantic = new RpglemaSemanticSourceParser().parse("RPGLE", "DEMO", source, 100);
        assertEquals(5, semantic.getLineCount());
        assertFalse(semantic.getFacts().stream().anyMatch(f -> "REVISION".equals(f.getSourceName())));
    }
    @Test void mainRequiresItsClosedProcedure() {
        var r = parse("RPGLE", "**free\nctl-opt main(entry);\ndcl-proc entry;\nreturn;\nend-proc;");
        assertEquals("PROGRAM", r.getModelRole()); assertEquals("MAIN_PROCEDURE", r.getModelEvidence());
        assertEquals(5, r.getProcedures().getFirst().getEndLine());
        var missing = parse("RPGLE", "**free\nctl-opt main(missing);\ndcl-proc other;\nreturn;\nend-proc;");
        assertFalse(missing.isProgramModelEligible()); assertEquals("MAIN_TARGET_MISSING", missing.getDiagnostics().getFirst().getCode());
        var unclosed = parse("RPGLE", "**free\nctl-opt nomain;\ndcl-proc other;\nreturn;");
        assertFalse(unclosed.isProgramModelEligible()); assertTrue(unclosed.getDiagnosticCount() > 0);
    }
    @Test void explicitCopyNeverBecomesExecutableEvenWithReturn() {
        var r = parse("COPY", "**free\nreturn;");
        assertFalse(r.isProgramModelEligible()); assertEquals("COPY_MEMBER", r.getSourceRole());
        assertFalse(parse("RPGLE", "**free\ndcl-proc work;\nreturn;\nend-proc;").isProgramModelEligible());
    }
    @Test void commentsAndLiteralsDoNotContributeEvidence() {
        var r = parse("RPGLE", "**free\n// ctl-opt main(entry);\nmsg = 'UPDATE FAKE; CALL EVIL; RETURN; *INLR=*ON';\n// call 'BAD';\n*inlr=*on;");
        assertEquals("PROGRAM", r.getModelRole()); assertTrue(r.getCalls().isEmpty()); assertTrue(r.getFileAccesses().isEmpty());
        var fixed = parse("RPGLE", "     C*                  UPDATE    FAKE\n     C                   RETURN");
        assertTrue(fixed.getFileAccesses().isEmpty());
    }
    @Test void sqlTargetsAreNeverHostVariablesOrColumnNames() {
        for (String source : new String[]{"update ORDPF set STATUS=:status", "delete from ORDPF where ID=:id"}) {
            var r = parse("SQLRPGLE", "**free\nexec sql " + source + ";\n*inlr=*on;");
            assertEquals(1, r.getFileAccesses().size());
            var a = r.getFileAccesses().getFirst(); assertEquals("ORDPF", a.getObjectName());
            assertEquals("SQL", a.getDialect()); assertEquals(source.startsWith("update") ? "UPDATE" : "DELETE", a.getOperation());
            assertEquals(a.getOperation(), a.getAccessType());
        }
    }
    @Test void dynamicSqlIsExplicitlyUnknown() {
        var r = parse("SQLRPGLE", "**free\nexec sql prepare S1 from :text;\nexec sql execute immediate :text;\n*inlr=*on;");
        assertEquals(2, r.getFileAccesses().size());
        r.getFileAccesses().forEach(a -> { assertTrue(a.getDynamicFlag()); assertEquals("DYNAMIC_SQL", a.getOperation()); });
    }
    @Test void ddsTypesTextsAndRecordScopesSurviveParsing() {
        var r = parse("DDS_PF", "     A          R CUSTREC\n     A            CUSTID        10A         TEXT('Customer id')\n     A            BALANCE        9  2P\n     A          K CUSTID\n     A          R OTHER\n     A            CUSTID        10A");
        assertEquals(3, r.getFields().size());
        var f = r.getFields().getFirst(); assertEquals("A", f.getDataType()); assertEquals("Customer id", f.getFieldText());
        assertEquals("CUSTREC", f.getRecordFormat()); assertTrue(f.isKey()); assertFalse(r.getFields().getLast().isKey());
        assertEquals("P", r.getFields().get(1).getDataType()); assertEquals(2, r.getFields().get(1).getDecimalPlaces());
    }
    @Test void fixedParameterAndMoveFactsAreRestored() {
        var r = new RpglemaSemanticSourceParser().parse("RPGLE", "FIXED", "     C PARM CUSTOMER CUSTOMERID\n     C MOVE INPUT OUTPUT\n     C EVAL TOTAL = PRICE * QTY\n", 100);
        assertTrue(r.getFacts().stream().anyMatch(f -> "PARAM".equals(f.getFactType()) && "CUSTOMER".equals(f.getSourceName()) && "CUSTOMERID".equals(f.getTargetName())));
        assertTrue(r.getFacts().stream().anyMatch(f -> "ASSIGN".equals(f.getFactType()) && "OUTPUT".equals(f.getTargetName())));
        assertTrue(r.getFacts().stream().anyMatch(f -> "COMPUTE".equals(f.getFactType()) && "TOTAL".equals(f.getTargetName())));
    }
    @Test void declarationOptionsAreNotCallArguments() {
        var r = new RpglemaSemanticSourceParser().parse("RPGLE", "MAIN",
                "**free\nctl-opt main(entry);\ndcl-s value like(other);\ndcl-proc entry;\ncallp work(value);\nreturn;\nend-proc;", 100);
        assertEquals(1, r.getFacts().stream().filter(f -> "CALL_ARGUMENT".equals(f.getTargetKind())).count());
        assertTrue(r.getFacts().stream().anyMatch(f -> "WORK.ARG.1".equals(f.getTargetName())));
    }
    @Test void canonicalDigestProtectsPayloadAndRejectsDuplicateKeys() {
        assertEquals(RpglemaParserSnapshots.digest("{\"z\":1,\"a\":[2,3]}"), RpglemaParserSnapshots.digest("{\"a\":[2,3],\"z\":1}"));
        assertThrows(IllegalArgumentException.class, () -> RpglemaParserSnapshots.digest("{\"a\":1,\"a\":2}"));
        var parsed = parse("RPGLE", "**free\nreturn;");
        var row = new RpglemaSourceParseResultDO(); row.setParserVersion(parsed.getParserVersion()); row.setObjectName("DEMO"); row.setObjectType("RPGLE");
        row.setResultJson(JsonUtils.toJsonString(parsed)); row.setResultDigest(RpglemaParserSnapshots.digest(row.getResultJson()));
        assertTrue(RpglemaParserSnapshots.valid(row));
        row.setResultJson(row.getResultJson().replace("RETURN_COMPLETION", "INLR_COMPLETION"));
        assertFalse(RpglemaParserSnapshots.valid(row));
    }
    @Test void fieldTextLimitIsDiagnosticRatherThanSilentTruncation() {
        var r = parse("DDS_PF", "     A          R REC\n     A            CUSTID        10A         TEXT('" + "x".repeat(513) + "')");
        assertNull(r.getFields().getFirst().getFieldText()); assertEquals("FIELD_TEXT_LIMIT", r.getDiagnostics().getFirst().getCode());
    }
    @Test void oldSnapshotsRemainReadableWithoutNewCollectionsOrDigest() {
        var parsed = parse("RPGLE", "**free\nreturn;");
        for (String version : new String[]{"LIGHT-1", "LIGHT-2"}) {
            parsed.setParserVersion(version);
            var root = JsonUtils.getObjectMapper().valueToTree(parsed);
            var object = (com.fasterxml.jackson.databind.node.ObjectNode) root;
            object.remove(java.util.List.of("fileDeclarations", "recordFormats", "diagnostics", "sourceRole"));
            String json = object.toString();
            var row = new RpglemaSourceParseResultDO(); row.setParserVersion(version); row.setObjectName("DEMO"); row.setObjectType("RPGLE");
            row.setResultJson(json);
            assertTrue(RpglemaParserSnapshots.valid(row)); assertEquals(json, row.getResultJson()); assertNull(row.getResultDigest());
        }
    }
    @Test void subroutineNamesAndClVariablesAreNotStaticCallTargets() {
        var r = parse("RPGLE", "     C     @CALL         BEGSR\n     C                   EXSR      @CALL\n     C                   CALL      'REALPGM'\n     C                   RETURN");
        assertEquals(1, r.getCalls().size());
        assertEquals("REALPGM", r.getCalls().getFirst().getName());
        var cl = parse("CL", "CALL PGM(&PGM)\nCALL PGM(LIB/REALPGM)");
        assertEquals(2, cl.getCalls().size());
        assertEquals("PGM", cl.getCalls().getFirst().getName());
        assertEquals("DYNAMIC", cl.getCalls().getFirst().getCallType());
        assertEquals("REALPGM", cl.getCalls().getLast().getName());
    }
    @Test void sqlSourceLinesAndQualifiedNamesArePreserved() {
        var parsed = parse("SQLRPGLE", "**free\nexec sql\nselect *\nfrom LIB/ORDPF a\njoin LIB.CUSTPF b on a.ID=b.ID;\nreturn;");
        assertEquals(4, parsed.getFileAccesses().getFirst().getLine());
        assertEquals(5, parsed.getFileAccesses().getLast().getLine());
        assertEquals("LIB/CUSTPF", parsed.getFileAccesses().getLast().getQualifiedName());
    }
    @Test void fileRecordRenamesStayBoundToTheirDeclarationAndPhysicalLine() {
        var r = parse("RPGLE", "CUS1+FCIFM221   UF   E           K DISK\n     F                                     RENAME(CIRM22:CIRM221)\n     FOTHER     IF   E           K DISK\n     C                   RETURN");
        assertEquals(2, r.getFileDeclarations().size());
        var file = r.getFileDeclarations().getFirst();
        assertEquals("CIFM221", file.getName());
        assertEquals("CIRM22", file.getRecordRenames().getFirst().getOriginalName());
        assertEquals("CIRM221", file.getRecordRenames().getFirst().getRenamedName());
        assertEquals(2, file.getRecordRenames().getFirst().getLine());
        assertTrue(r.getFileDeclarations().getLast().getRecordRenames().isEmpty());
        var free = parse("RPGLE", "**free\ndcl-f ORD rename(ORIG:ALIAS);\nreturn;");
        assertEquals("ALIAS", free.getFileDeclarations().getFirst().getRecordRenames().getFirst().getRenamedName());
        assertThrows(RpglemaLightSourceParser.FactLimitExceededException.class,
                () -> parser.parse("RPGLE", "DEMO", "**free\ndcl-f ORD rename(REC:ALIAS);", 1));
    }
    @Test void earlierLight3FileDeclarationsReadWithEmptyRenameMetadata() {
        var parsed = parse("RPGLE", "**free\ndcl-f ORD;\nreturn;");
        var root = (com.fasterxml.jackson.databind.node.ObjectNode) JsonUtils.getObjectMapper().valueToTree(parsed);
        ((com.fasterxml.jackson.databind.node.ObjectNode) root.path("fileDeclarations").get(0)).remove("recordRenames");
        var old = JsonUtils.parseObject(root.toString(), RpglemaLightParseResult.class);
        assertTrue(old.getFileDeclarations().getFirst().getRecordRenames().isEmpty());
        assertEquals(parsed.factCount(), old.factCount());
    }
    @Test void exportedSequenceLabelsRemainDeclarationsAndDoNotEatFreeOperations() {
        var r = parse("RPGLE", "LCXM D VALUE                      1A\nMING D OTHER                     10A\nL001A * output format comment\nL001  * another comment");
        assertEquals("DECLARATIONS",r.getCopyContentKind());
        assertFalse(r.isProgramModelEligible());
        var free = parse("RPGLE","READ FILE;\nRETURN;");
        assertEquals("FILE",free.getFileAccesses().getFirst().getObjectName());
        assertTrue(free.isProgramModelEligible());
    }
    @Test void alphabeticRevisionLabelsRecognizeStructurallyValidFixedFiles() {
        var r = parse("RPGLE", "CY   FCIFM25    IF   E           K DISK\nABCDEFCIFM26    IF   E           K DISK\n     C                   RETURN");
        assertEquals(java.util.List.of("CIFM25", "CIFM26"), r.getFileDeclarations().stream().map(RpglemaLightParseResult.FileDeclaration::getName).toList());
        assertEquals(java.util.List.of(1, 2), r.getFileDeclarations().stream().map(RpglemaLightParseResult.FileDeclaration::getLine).toList());
        assertTrue(r.getFileDeclarations().stream().allMatch(f -> "DISK".equals(f.getObjectType())));
    }
    @Test void alphabeticFileDetectionRejectsFreeOperationsCommentsAndIncompleteColumns() {
        assertFalse(RpglemaSourceText.fixedPrefix("READ FILE;"));
        assertFalse(RpglemaSourceText.fixedPrefix("CY   FCIFM25    IF   E           K"));
        assertFalse(RpglemaSourceText.fixedPrefix("CY   FCIFM25    X                DISK"));
        var r = parse("RPGLE", "CY   F* comment mentioning DISK\nREAD FILE;\nRETURN;");
        assertTrue(r.getFileDeclarations().isEmpty());
        assertEquals("FILE", r.getFileAccesses().getFirst().getObjectName());
        var free = parse("RPGLE", "**free\nCY   FCIFM25    IF   E           K DISK\ndcl-f ORD;\nread ORD;\nreturn;");
        assertEquals(java.util.List.of("ORD"), free.getFileDeclarations().stream().map(RpglemaLightParseResult.FileDeclaration::getName).toList());
    }
    @Test void subprocedureStatementsAreNotMainFlowButRemainValidCalculationCopy() {
        var r=parse("RPGLE","     PHELPER           B\n     DHELPER           PI\n     C                   RETURN\n     PHELPER           E");
        assertFalse(r.getMainFlowPresent());assertEquals("PROCEDURES",r.getCopyContentKind());
        var ref=new RpglemaLightParseResult.Reference("DEMO","DEMO",1);ref.setIncludeSpec("C");
        assertTrue(RpglemaCopyResolver.matches(ref,r));
        ref.setIncludeSpec("D");assertFalse(RpglemaCopyResolver.matches(ref,r));
    }
    @Test void subroutineOnlyCopyDoesNotBecomeProgramWhenItSetsInlrOrReturns() {
        var copy = parse("RPGLE", "     C     #EXIT         BEGSR\n     C                   SETON                                        LR\n     C                   RETURN\n     C                   ENDSR");
        assertFalse(copy.isProgramModelEligible());
        assertEquals("COPY_MEMBER", copy.getSourceRole());
        assertEquals("SUBROUTINE_ONLY", copy.getModelEvidence());
        var program = parse("RPGLE", "     C                   EXSR      #EXIT\n     C     #EXIT         BEGSR\n     C                   SETON                                        LR\n     C                   RETURN\n     C                   ENDSR");
        assertTrue(program.isProgramModelEligible());
        var sql = parse("SQLRPGLE", "**free\nexec sql select * from FILE;\nbegsr exit;\n*inlr=*on;\nendsr;");
        assertTrue(sql.isProgramModelEligible());
        var broken = parse("RPGLE", "     C     #EXIT         BEGSR\n     C                   RETURN");
        assertFalse(broken.isProgramModelEligible());
        assertEquals("UNKNOWN", broken.getSourceRole());
    }
}
