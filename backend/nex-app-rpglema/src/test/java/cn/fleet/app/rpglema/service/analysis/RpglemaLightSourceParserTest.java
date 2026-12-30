package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;
import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RpglemaLightSourceParserTest {

    private final RpglemaLightSourceParser parser = new RpglemaLightSourceParser();

    @Test
    void parsesRpgCallsCopiesFilesAndMultilineSql() {
        String source = """
                **free
                ctl-opt nomain;
                /copy qcpysrc,common
                dcl-proc Work;
                  callp Helper();
                  call 'LEGACY';
                  chain key CUSTOMER;
                  exec sql
                    select *
                      from MYLIB/ORDERHDR h
                      join ORDERDTL d on d.ID = h.ID;
                end-proc;
                """;

        RpglemaLightParseResult result = parser.parse(
                RpglemaSourceFileType.SQLRPGLE, "src/DEMO.SQLRPGLE", source, 100);

        assertEquals("DEMO", result.getObjectName());
        assertEquals(RpglemaLightParseResult.MODEL_ROLE_MODULE, result.getModelRole());
        assertEquals("NOMAIN_PROCEDURE", result.getModelEvidence());
        assertEquals("WORK", result.getProcedures().getFirst().getName());
        assertEquals(12, result.getProcedures().getFirst().getEndLine());
        assertEquals("COMMON", result.getCopyReferences().getFirst().getName());
        assertTrue(result.getCalls().stream().anyMatch(call -> call.getName().equals("HELPER")));
        assertTrue(result.getCalls().stream().anyMatch(call -> call.getName().equals("LEGACY")));
        assertTrue(result.getFileAccesses().stream().anyMatch(access ->
                access.getObjectName().equals("CUSTOMER") && access.getOperation().equals("CHAIN")));
        assertTrue(result.getFileAccesses().stream().anyMatch(access ->
                access.getObjectName().equals("ORDERHDR") && access.getOperation().equals("SELECT") && "SQL".equals(access.getDialect())));
        assertTrue(result.getFileAccesses().stream().anyMatch(access ->
                access.getObjectName().equals("ORDERDTL") && access.getOperation().equals("SELECT") && "SQL".equals(access.getDialect())));
    }

    @Test
    void classifiesOnlyCompleteProgramsAndNoMainModulesAsProgramModels() {
        RpglemaLightParseResult inlr = parser.parse(RpglemaSourceFileType.RPGLE, "MAIN.RPGLE",
                "**free\n*inlr = *on;", 20);
        assertEquals(RpglemaLightParseResult.MODEL_ROLE_PROGRAM, inlr.getModelRole());
        assertEquals("INLR_COMPLETION", inlr.getModelEvidence());

        RpglemaLightParseResult returned = parser.parse(RpglemaSourceFileType.SQLRPGLE, "RETURNED.SQLRPGLE",
                "**free\nreturn;", 20);
        assertEquals(RpglemaLightParseResult.MODEL_ROLE_PROGRAM, returned.getModelRole());
        assertEquals("RETURN_COMPLETION", returned.getModelEvidence());

        RpglemaLightParseResult fixed = parser.parse(RpglemaSourceFileType.RPGLE, "FIXED.RPGLE",
                "     C                   SETON                                        LR", 20);
        assertEquals(RpglemaLightParseResult.MODEL_ROLE_PROGRAM, fixed.getModelRole());

        RpglemaLightParseResult module = parser.parse(RpglemaSourceFileType.RPGLE, "MODULE.RPGLE", """
                **free
                ctl-opt nomain;
                dcl-proc Work;
                  return;
                end-proc;
                """, 20);
        assertEquals(RpglemaLightParseResult.MODEL_ROLE_MODULE, module.getModelRole());
        assertEquals("NOMAIN_PROCEDURE", module.getModelEvidence());

        RpglemaLightParseResult fixedModule = parser.parse(RpglemaSourceFileType.RPGLE, "FIXMOD.RPGLE", """
                     H NOMAIN
                     PMYPROC          B                   EXPORT
                     C                   RETURN
                     P                 E
                """, 20);
        assertEquals(RpglemaLightParseResult.MODEL_ROLE_MODULE, fixedModule.getModelRole());
        assertEquals("MYPROC", fixedModule.getProcedures().getFirst().getName());
        assertEquals(4, fixedModule.getProcedures().getFirst().getEndLine());
    }

    @Test
    void rejectsCopiesDataStructuresAndCodeFragmentsAsProgramModels() {
        List.of(
                parser.parse(RpglemaSourceFileType.RPGLE, "COPYLIKE.RPGLE",
                        "/copy qcpysrc,common", 20),
                parser.parse(RpglemaSourceFileType.RPGLE, "DATA.RPGLE",
                        "**free\ndcl-ds Customer qualified;\n id char(10);\nend-ds;", 20),
                parser.parse(RpglemaSourceFileType.RPGLE, "FRAGMENT.RPGLE",
                        "**free\ncall 'HELPER';\nchain key CUSTOMER;", 20),
                parser.parse(RpglemaSourceFileType.RPGLE, "PROCFRAG.RPGLE", """
                        **free
                        dcl-proc Work;
                          return;
                        end-proc;
                        """, 20)
        ).forEach(parsed -> {
            assertEquals(RpglemaLightParseResult.MODEL_ROLE_FRAGMENT, parsed.getModelRole());
            assertFalse(parsed.isProgramModelEligible());
        });
    }

    @Test
    void parsesClSubmittedCallsAndDdsMetadata() {
        RpglemaLightParseResult cl = parser.parse(RpglemaSourceFileType.CL, "START.CLLE",
                "SBMJOB CMD(CALL PGM(MYLIB/WORKER))", 20);
        assertEquals("WORKER", cl.getCalls().getFirst().getName());
        assertEquals("SBMJOB", cl.getCalls().getFirst().getCallType());

        String dds = """
                     A          R REC                     PFILE(MYLIB/CUSTBASE)
                     A            CUSTNO        10A
                     A            BALANCE        9  2
                     A          K CUSTNO
                """;
        RpglemaLightParseResult parsedDds = parser.parse(RpglemaSourceFileType.DDS_LF, "CUSTL1.DDS", dds, 20);
        assertEquals("CUSTBASE", parsedDds.getBasedOnFiles().getFirst().getName());
        assertTrue(parsedDds.getFields().stream().anyMatch(field ->
                field.getName().equals("CUSTNO") && field.isKey() && field.getLength() == null));
        assertEquals(1, parsedDds.getFields().size());
    }

    @Test
    void rejectsUnsupportedTypesAndEnforcesFactLimit() {
        assertTrue(parser.supports(RpglemaSourceFileType.DDS_DSPF));
        assertFalse(parser.supports(RpglemaSourceFileType.OTHER));
        assertThrows(IllegalArgumentException.class, () -> parser.parse(
                RpglemaSourceFileType.OTHER, "UNKNOWN", "", 10));
        assertThrows(RpglemaLightSourceParser.FactLimitExceededException.class, () -> parser.parse(
                RpglemaSourceFileType.RPGLE, "DEMO.RPGLE", "call 'ONE';\ncall 'TWO';", 1));
    }
}
