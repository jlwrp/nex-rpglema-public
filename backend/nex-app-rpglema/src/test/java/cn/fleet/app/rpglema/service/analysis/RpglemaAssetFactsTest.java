package cn.fleet.app.rpglema.service.analysis;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RpglemaAssetFactsTest {
    private final RpglemaLightSourceParser parser = new RpglemaLightSourceParser();
    @Test void cAssetsExposeOnlyIdentityAndKeepSymbolCaseAndVisibility() {
        var c = parser.parse("C", "src/WORK.c", "/* int fake() {} */\nstatic int Private(int x) { return x; }\nint memcpy(void *p) { puts(\"fake() {}\");\nif(p) { return 1; }\nelse if(p == 0) { return 0; }\nreturn 1; }", 100);
        assertEquals("MODULE", c.getModelRole()); assertEquals("IDENTIFICATION_ONLY", c.getAnalysisScope());
        assertEquals(List.of("Private","memcpy"), c.getProcedures().stream().map(RpglemaLightParseResult.Procedure::getName).toList());
        assertFalse(c.getProcedures().getFirst().getExported()); assertTrue(c.getProcedures().getLast().getExported());
        assertTrue(c.getCalls().isEmpty()); assertTrue(c.getFileAccesses().isEmpty());
        assertFalse(parser.parse("C_HEADER", "src/WORK.h", "int Work();", 100).isProgramModelEligible());
    }
    @Test void lfKeepsOnlyOwnKeysAndOrderedSelectOmitConditionsWithoutPf() {
        var r = parser.parse("DDS_LF", "CIFM221.LF", "     A                                      UNIQUE\n     A          R CIRM22                    PFILE(CIFM22)\n     A            NONKEY        10A\n     A          K C22PBKTYP\n     A          K C22PBKNUM                  DESCEND\n     A          S FLAG                      VALUES('1')\n     A            STATUS                    COMP(NE 'X')\n     A          O ALL\n     A          R SECOND                    JFILE(PF1 PF2)\n     A          K OTHER", 100);
        assertEquals(List.of("C22PBKTYP","C22PBKNUM","OTHER"), r.getFields().stream().map(RpglemaLightParseResult.DdsField::getName).toList());
        assertEquals("DESC",r.getFields().get(1).getKeyDirection()); assertNull(r.getFields().getFirst().getLength());
        assertEquals("SECOND",r.getFields().getLast().getRecordFormat());
        assertEquals("DECLARED",r.getLfAccessPath().getUniqueState());
        assertEquals(List.of("OR","AND","OR"),r.getLfAccessPath().getFilters().stream().map(RpglemaLightParseResult.LfFilter::getCombination).toList());
        assertEquals("OMIT",r.getLfAccessPath().getFilters().getLast().getAction());
        assertEquals(List.of("CIFM22","PF1","PF2"),r.getBasedOnFiles().stream().map(RpglemaLightParseResult.Reference::getName).toList());
    }
    @Test void incompleteFilterIsPresentAndPendingAndNoDeclarationIsDistinct() {
        var r = parser.parse("DDS_LF", "TEST.LF", "     A          R REC PFILE(PF)\n     A          S FLAG VALUES('1'", 100);
        assertEquals("PRESENT",r.getLfAccessPath().getFilteringState());
        assertEquals("PENDING",r.getLfAccessPath().getFilters().getFirst().getInterpretation());
        assertEquals("NOT_DECLARED",r.getLfAccessPath().getUniqueState());
        assertEquals("NONE",parser.parse("DDS_LF","EMPTY.LF","     A          R REC PFILE(PF)",100).getLfAccessPath().getFilteringState());
    }
    @Test void prototypesBindExplicitAndExpressionCallsWithoutGuessingFromAlias() {
        var r = parser.parse("RPGLE", "CALLER.RPGLE", "**free\ndcl-pr MemCpy pointer extproc('_MEMMOVE');\nend-pr;\ndcl-pr CCopy pointer extproc('memcpy');\nend-pr;\ndcl-pr Unknown extproc('vendor_entry');\nend-pr;\ndcl-pr Dynamic extproc(procPtr);\nend-pr;\ncallp MemCpy(p:q:len);\np = CCopy(p:q:len);\ncallp Unknown();\ncallp Dynamic();\n// CCopy(p);\nx = 'MemCpy(p)';\nreturn;", 100);
        assertEquals(4,r.getCalls().size()); assertEquals("_MEMMOVE",r.getCalls().getFirst().getExternalName());
        assertEquals(2,r.getCalls().getFirst().getPrototypeLine());
        assertEquals("memcpy",r.getCalls().get(1).getExternalName()); assertEquals(11,r.getCalls().get(1).getLine());
        assertEquals("DYNAMIC",r.getCalls().getLast().getCallType());
    }
    @Test void fixedPrototypeAndDclcasePreserveActualTarget() {
        var fixed=parser.parse("RPGLE","FIXED.RPGLE","     DMemCpy           PR              *   EXTPROC('_MEMMOVE')\n     C                   CALLP     MemCpy(a:b:c)\n     C                   RETURN",100);
        assertEquals("_MEMMOVE",fixed.getCalls().getFirst().getExternalName());
        var free=parser.parse("RPGLE","CASE.RPGLE","**free\ndcl-pr MixedCase extproc(*dclcase);\nend-pr;\ncallp MixedCase();\nreturn;",100);
        assertEquals("MixedCase",free.getCalls().getFirst().getExternalName());
    }
}
