package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.service.analysis.*;
import cn.fleet.app.rpglema.service.analysis.RpglemaEntryParameterFacts.Definition;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RpglemaEntryParameterResolverTest {
    private List<Definition> definitions(String text) { return RpglemaEntryParameterParser.parse("RPGLE", "**free\n" + text, 1000).getDefinitions(); }
    private RpglemaEntryParameterResolver resolver(List<Definition> definitions, boolean complete) { return new RpglemaEntryParameterResolver(definitions, n -> List.of(), complete); }
    @Test void resolvesScalarAndLikeDsWithNestedFieldsWithoutMutatingFacts() {
        var definitions = definitions("dcl-s amount packed(15:2); dcl-s alias like(amount); dcl-ds template qualified; id char(7); dcl-ds nested; value int(10); end-ds; end-ds; dcl-ds input likeds(template) dim(5);");
        var r = resolver(definitions, true); var scalar = r.parameter("ALIAS", "GLOBAL", null);
        assertEquals("PACKED", scalar.getDataType()); assertEquals(2, scalar.getScale()); assertEquals("RESOLVED", scalar.getStatus());
        var ds = r.parameter("INPUT", "GLOBAL", null); assertEquals("DS", ds.getKind()); assertEquals(3, ds.getFieldCount()); assertEquals(5, ds.getDimension());
        assertEquals("RESOLVED", ds.getStatus()); assertTrue(definitions.getLast().getFields().isEmpty());
    }
    @Test void missingAmbiguousConditionalAndCyclesRemainUnknown() {
        var definitions = definitions("dcl-s a like(b); dcl-s b like(a); dcl-s dup char(1); dcl-s dup char(2);");
        var r = resolver(definitions, true);
        assertEquals("CYCLE_OR_LIMIT", r.parameter("A", "GLOBAL", null).getStatus());
        assertEquals("AMBIGUOUS", r.parameter("DUP", "GLOBAL", null).getStatus());
        assertEquals("UNRESOLVED", r.parameter("MISSING", "GLOBAL", null).getStatus());
        definitions.get(2).setConditional(true); assertEquals("CONDITIONAL", r.parameter("DUP", "GLOBAL", definitions.get(2)).getStatus());
    }
    @Test void incompleteCopyScopeIsQualifiedAndLocalScopesTakePrecedence() {
        var defs = definitions("dcl-s item char(10); dcl-proc helper; dcl-s item int(10); end-proc;");
        assertEquals("CHAR", resolver(defs, true).parameter("ITEM", "GLOBAL", null).getDataType());
        assertEquals("INT", resolver(defs, true).parameter("ITEM", "HELPER", null).getDataType());
        assertEquals("PARTIAL", resolver(defs, false).parameter("ITEM", "GLOBAL", null).getStatus());
    }
    @Test void qualifiedDsMemberAndUnsupportedExternalOrLikeDsDoNotInventDefinitions() {
        var defs = definitions("dcl-ds input qualified; id char(8); end-ds; dcl-s alias like(input); dcl-ds ext extname('MISSING');");
        var r = resolver(defs, true); assertEquals(8, r.parameter("INPUT.ID", "GLOBAL", null).getLength());
        assertEquals("UNRESOLVED", r.parameter("ID", "GLOBAL", null).getStatus());
        assertEquals("UNRESOLVED", r.parameter("ALIAS", "GLOBAL", null).getStatus());
        assertEquals("UNRESOLVED", r.parameter("EXT", "GLOBAL", null).getStatus());
    }
    @Test void repeatedTemplateExpansionIsBoundedAcrossTheRequest() {
        StringBuilder source = new StringBuilder("dcl-ds base qualified; leaf char(1); end-ds;");
        for (int i = 0; i < 9; i++) {
            String previous = i == 0 ? "base" : "shape" + (i - 1);
            source.append("dcl-ds shape").append(i).append(" qualified;");
            for (int n = 0; n < 4; n++) source.append("dcl-ds child").append(n).append(" likeds(").append(previous).append(");");
            source.append("end-ds;");
        }
        var result = resolver(definitions(source.toString()), true).parameter("SHAPE8", "GLOBAL", null);
        assertEquals("PARTIAL", result.getStatus());
        assertTrue(result.getFieldCount() < 11000);
    }
}
