package cn.fleet.app.rpglema.service.analysis;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RpglemaFileDeclarationAttributesTest {
    @Test void fixedColumnsSeparateUpdateCapabilityFromAdditionAndObservedOperations() {
        var facts = new RpglemaLightSourceParser().parse("RPGLE", "DEMO",
                "     FMASTER    UF A E           K DISK\n     FINONLY    IF   E           K DISK\n     FOUTFILE   O    E             PRINTER\n     C                   RETURN", 100);
        var d = facts.getFileDeclarations().getFirst();
        assertEquals("U", d.getFileType()); assertEquals("F", d.getFileDesignation()); assertTrue(d.getFileAddition()); assertTrue(d.getKeyed());
        assertEquals(java.util.List.of("U"), d.getDeclaredUsage()); assertEquals("EXPLICIT", d.getUsageStatus());
        assertEquals("I", facts.getFileDeclarations().get(1).getFileType()); assertFalse(facts.getFileDeclarations().get(1).getFileAddition());
        assertEquals("O", facts.getFileDeclarations().get(2).getFileType()); assertTrue(facts.getFileAccesses().isEmpty());
    }
    @Test void freeFormUsageAcrossLinesAndDeviceDefaultsAreExplicitlyDistinguished() {
        var facts = new RpglemaLightSourceParser().parse("RPGLE", "DEMO", "**free\ndcl-f master\n usage(*update : *output) keyed;\ndcl-f input;\ndcl-f print printer;\ndcl-f display workstn;\ndcl-f alias likefile(master);\nreturn;", 100);
        var d = facts.getFileDeclarations().getFirst(); assertEquals(java.util.List.of("*UPDATE", "*OUTPUT"), d.getDeclaredUsage()); assertTrue(d.getKeyed());
        assertEquals("DEFAULT", facts.getFileDeclarations().get(1).getUsageStatus()); assertEquals(java.util.List.of("*INPUT"), facts.getFileDeclarations().get(1).getDeclaredUsage());
        assertEquals(java.util.List.of("*OUTPUT"), facts.getFileDeclarations().get(2).getDeclaredUsage());
        assertEquals(java.util.List.of("*INPUT", "*OUTPUT"), facts.getFileDeclarations().get(3).getDeclaredUsage());
        assertEquals("INHERITED_UNKNOWN", facts.getFileDeclarations().get(4).getUsageStatus());
    }
    @Test void incompleteAndConditionalFreeDeclarationsDoNotClaimConfirmedCapabilities() {
        var facts = new RpglemaLightSourceParser().parse("RPGLE", "DEMO", "**free\ndcl-f master\n/if defined(test)\n usage(*update)\n/else\n usage(*input)\n/endif\n;", 100);
        assertEquals("CONDITIONAL", facts.getFileDeclarations().getFirst().getUsageStatus());
        facts = new RpglemaLightSourceParser().parse("RPGLE", "DEMO", "**free\ndcl-f master usage(*update)", 100);
        assertEquals("INCOMPLETE", facts.getFileDeclarations().getFirst().getUsageStatus());
    }
}
