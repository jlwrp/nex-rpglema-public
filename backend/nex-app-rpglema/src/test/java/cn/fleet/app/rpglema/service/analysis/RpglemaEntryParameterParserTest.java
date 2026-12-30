package cn.fleet.app.rpglema.service.analysis;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RpglemaEntryParameterParserTest {
    private RpglemaEntryParameterFacts parse(String text) { return RpglemaEntryParameterParser.parse("RPGLE", text, 1000); }
    private String d(String name, String kind, String length, String type, String decimals, String keywords) {
        return "     D" + String.format("%-15s  %-2s%7s%7s%-1s%-2s %-37s", name, kind, "", length, type, decimals, keywords);
    }
    private String c(String factor, String opcode, String result) {
        return "     C" + "     " + String.format("%-14s%-10s%-14s%-14s", factor, opcode, "", result);
    }
    @Test void fixedEntryPlistKeepsOrderAndDoesNotIncludeCallArguments() {
        var facts = parse(d("PTR", "S", "", "*", "", "") + "\n" + d("INPUT", "DS", "", "", "", "") + "\n"
                + d("AMOUNT", "", "9", "P", "2", "") + "\n" + c("*ENTRY", "PLIST", "") + "\n" + c("", "PARM", "PTR") + "\n" + c("", "PARM", "INPUT")
                + "\n" + c("", "CALL", "OTHER") + "\n" + c("", "PARM", "NOTENTRY"));
        assertEquals("FOUND", facts.getStatus()); assertEquals(2, facts.getParameters().size());
        assertEquals("PTR", facts.getParameters().getFirst().getName());
        assertEquals("POINTER", facts.getDefinitions().getFirst().getDataType());
        assertEquals("AMOUNT", facts.getDefinitions().get(1).getFields().getFirst().getName());
        assertEquals(2, facts.getDefinitions().get(1).getFields().getFirst().getScale());
    }
    @Test void freeEntrySeparatesPrototypeAndLocalProcedureAndPreservesNestedDs() {
        var facts = parse("**free\ndcl-pr other; fake char(99); end-pr;\ndcl-pi *n; account char(10) const; amount packed(15:2); end-pi;\n"
                + "dcl-ds input qualified; id char(7); dcl-ds address; zip char(6); end-ds; end-ds;\ndcl-proc helper; dcl-pi *n; hidden int(10); end-pi; end-proc;");
        assertEquals("FOUND", facts.getStatus()); assertEquals(2, facts.getParameters().size());
        assertEquals("ACCOUNT", facts.getParameters().getFirst().getName()); assertTrue(facts.getParameters().getFirst().getDeclaration().getOptions().contains("CONST"));
        assertEquals(2, facts.getParameters().get(1).getDeclaration().getScale());
        assertEquals("ZIP", facts.getDefinitions().getFirst().getFields().get(1).getFields().getFirst().getName());
        assertNull(facts.getDefinitions().getFirst().getStatus());
    }
    @Test void namedMainSelectsOnlyItsInterfaceAndNomainHasNoEntry() {
        String source = "**free\nctl-opt main(run);\ndcl-proc helper; dcl-pi *n; hidden int(10); end-pi; end-proc;\ndcl-proc run; dcl-pi *n; actual char(5); end-pi; end-proc;";
        var facts = parse(source); assertEquals(1, facts.getParameters().size()); assertEquals("ACTUAL", facts.getParameters().getFirst().getName());
        assertEquals("NONE", parse(source.replace("main(run)", "nomain")).getStatus());
        assertEquals("FOUND", parse("**free\ndcl-s nomain char(1); dcl-pi *n; actual char(5); end-pi;").getStatus());
    }
    @Test void fixedPiAndLikeDsAreDeclarationsNotPrototypes() {
        var facts = parse(d("OTHER", "PR", "", "", "", "") + "\n" + d("IGNORE", "", "10", "A", "", "") + "\n"
                + d("MAIN", "PI", "", "", "", "") + "\n" + d("INPUT", "", "", "", "", "LIKEDS(TEMPLATE) CONST"));
        assertEquals("FOUND", facts.getStatus()); assertEquals(1, facts.getParameters().size());
        assertEquals("TEMPLATE", facts.getParameters().getFirst().getDeclaration().getLikeDs());
    }
    @Test void commentsStringsConditionalAndIncompleteDeclarationsAreNotConfirmed() {
        var facts = parse("**free\n// dcl-pi fake;\ndcl-s text char(50) inz('dcl-pi fake;');\n/if defined(test)\ndcl-pi *n; p char(5); end-pi;\n/endif");
        assertEquals("CONDITIONAL", facts.getStatus()); assertEquals(1, facts.getParameters().size());
        assertEquals("INCOMPLETE", parse("**free\ndcl-pi *n; p char(2);").getStatus());
        assertEquals("AMBIGUOUS", parse("**free\ndcl-pi *n; p char(2); end-pi; dcl-pi *n; q char(4); end-pi;").getStatus());
    }
    @Test void clContinuationsAndQuotedCommentMarkersPreserveAttributes() {
        var facts = RpglemaEntryParameterParser.parse("CL", "PGM PARM(&A +\n &B)\nDCL VAR(&A) TYPE(*CHAR) LEN(10) VALUE('/*')\n/* ignored DCL */\nDCL VAR(&B) TYPE(*DEC) LEN(9 2)\nENDPGM", 100);
        assertEquals(2, facts.getParameters().size()); assertEquals(2, facts.getDefinitions().size());
        assertEquals(2, facts.getDefinitions().get(1).getScale());
        assertEquals(2, RpglemaEntryParameterParser.parse("CL", "PGM (&A &B)", 100).getParameters().size());
    }
    @Test void factsAreBoundedIncludingInlineDsMembersAndUnknownTypesAreExplicit() {
        assertThrows(RpglemaLightSourceParser.FactLimitExceededException.class, () -> RpglemaEntryParameterParser.parse("RPGLE", "**free\ndcl-pi *n; dcl-ds p; a char(1); b char(2); end-ds; end-pi;", 3));
        assertEquals("UNSUPPORTED", RpglemaEntryParameterParser.parse("C", "int main() {}", 100).getStatus());
        var facts = parse("**free\ndcl-s template int(10); dcl-s input like(template); dcl-ds arr likeds(shape) dim(10); dcl-s after char(5);");
        assertEquals(4, facts.getDefinitions().size()); assertNull(facts.getDefinitions().get(1).getDataType());
        assertEquals(10, facts.getDefinitions().get(2).getDimension());
    }
}
