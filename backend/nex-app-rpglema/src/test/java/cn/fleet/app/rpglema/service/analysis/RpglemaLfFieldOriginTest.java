package cn.fleet.app.rpglema.service.analysis;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RpglemaLfFieldOriginTest {
    private RpglemaLightParseResult parse(String source) { return new RpglemaLightSourceParser().parse("DDS_LF", "LF.LF", source, 200); }
    private String record(String bases) { return "     A          R REC                       " + bases + "\n"; }
    @Test void implicitFieldsUseFirstPfileAndDoNotBecomePfFieldCopies() {
        var r = parse(record("PFILE(PF1 PF2)") + "     A          K F1");
        assertEquals(1, r.getFields().size()); var origin = r.getFields().getFirst().getOrigin();
        assertEquals("DIRECT", origin.getKind()); assertEquals("F1", origin.getPhysicalFieldName());
        assertEquals(List.of("PF1"), origin.getBaseFiles()); assertEquals(List.of(1), origin.getBaseOrdinals());
    }
    @Test void renameAndJrefResolveNameAndRelativePosition() {
        for (String jref : List.of("PF2", "2")) {
            var r = parse(record("JFILE(PF1 PF2)") + "     A            RENAMED                   RENAME(ORIGINAL)\n"
                    + "     A                                      JREF(" + jref + ")\n     A          K RENAMED");
            var origin = r.getFields().getFirst().getOrigin(); assertEquals("RENAME", origin.getKind());
            assertEquals("ORIGINAL", origin.getPhysicalFieldName()); assertEquals(List.of(2), origin.getBaseOrdinals());
            assertEquals(List.of("PF2"), origin.getBaseFiles());
        }
    }
    @Test void multipleFormatsKeepOwnBaseOrdinals() {
        var r = parse(record("PFILE(PF1)") + "     A          K F1\n"
                + "     A          R REC2                      PFILE(PF2)\n     A          K F1");
        assertEquals(List.of(1), r.getFields().getFirst().getOrigin().getBaseOrdinals());
        assertEquals(List.of(2), r.getFields().getLast().getOrigin().getBaseOrdinals());
    }
    @Test void joinWithoutJrefRetainsAllCandidatesAndDoesNotGuess() {
        var r = parse(record("JFILE(PF1 PF2)") + "     A            F1\n     A          K F1");
        assertEquals(List.of(1, 2), r.getFields().getFirst().getOrigin().getBaseOrdinals());
    }
    @Test void derivedAndUnsupportedBindingsNeverBecomeDirectInheritance() {
        for (String expression : List.of("CONCAT(F1 F2)", "SST(F1 1 2)")) {
            var r = parse(record("PFILE(PF1)") + "     A            COMBINED                  " + expression + "\n     A          K COMBINED");
            assertEquals("DERIVED", r.getFields().getFirst().getOrigin().getKind());
        }
        for (String expression : List.of("JREF(3)", "JREF(PF2) JREF(PF1)")) {
            var r = parse(record("JFILE(PF1 PF2)") + "     A            F1                        " + expression + "\n     A          K F1");
            assertEquals("UNSUPPORTED", r.getFields().getFirst().getOrigin().getKind());
        }
    }
    @Test void descriptionLiteralsCannotSupplyRenameOrJref() {
        var r = parse(record("PFILE(PF1)") + "     A            F1                        TEXT('RENAME(FAKE) JREF(PF2)')\n     A          K F1");
        var origin = r.getFields().getFirst().getOrigin(); assertEquals("DIRECT", origin.getKind()); assertEquals("F1", origin.getPhysicalFieldName());
    }
}
