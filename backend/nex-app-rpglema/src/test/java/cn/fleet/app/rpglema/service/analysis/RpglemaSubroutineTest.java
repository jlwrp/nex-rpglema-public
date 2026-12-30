package cn.fleet.app.rpglema.service.analysis;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RpglemaSubroutineTest {
    private final RpglemaLightSourceParser parser = new RpglemaLightSourceParser();
    @Test void freeSubroutinesAreSeparateFromProceduresAndKeepOriginalLines() {
        var r = parser.parse("RPGLE", "DEMO", "**free\nexsr INIT;\nreturn;\nbegsr INIT;\n  x=1;\nendsr;\ndcl-proc OTHER;\nreturn;\nend-proc;", 100);
        assertEquals(1, r.getSubroutines().size()); assertEquals(1, r.getProcedures().size());
        var sub = r.getSubroutines().getFirst(); assertEquals("INIT", sub.getName()); assertEquals(4, sub.getStartLine()); assertEquals(6, sub.getEndLine());
        assertEquals(7, r.getProcedures().getFirst().getStartLine());
    }
    @Test void fixedSubroutinesKeepNamesAndExcludeCommentsAndLiterals() {
        var r = parser.parse("RPGLE", "FIXED", "     C                   RETURN\n     C     @INIT         BEGSR\n     C*    FALSE         BEGSR\n     C                   ENDSR\n", 100);
        assertEquals(1, r.getSubroutines().size()); assertEquals("@INIT", r.getSubroutines().getFirst().getName());
        assertEquals(2, r.getSubroutines().getFirst().getStartLine()); assertEquals(4, r.getSubroutines().getFirst().getEndLine());
        var free = parser.parse("RPGLE", "FREE", "**free\nx='begsr FAKE;';\n// begsr FALSE;\nreturn;", 100);
        assertTrue(free.getSubroutines().isEmpty());
    }
    @Test void missingEndDoesNotClaimACompleteCodeFragment() {
        var r = parser.parse("RPGLE", "BROKEN", "**free\nreturn;\nbegsr ONE;\nx=1;\nbegsr TWO;\nendsr;", 100);
        assertNull(r.getSubroutines().getFirst().getEndLine()); assertEquals(6, r.getSubroutines().getLast().getEndLine());
        assertTrue(r.getDiagnostics().stream().anyMatch(d -> d.getCode().equals("SUBROUTINE_END_MISSING") && d.getLine() == 3));
    }
    @Test void subroutineFactsRespectTheParserLimitAndDoNotPromoteFragments() {
        String source = "**free\nbegsr A;\nendsr;\nbegsr B;\nendsr;";
        assertThrows(RpglemaLightSourceParser.FactLimitExceededException.class, () -> parser.parse("COPY", "PART", source, 1));
        assertFalse(parser.parse("COPY", "PART", source, 20).isProgramModelEligible());
    }
}
