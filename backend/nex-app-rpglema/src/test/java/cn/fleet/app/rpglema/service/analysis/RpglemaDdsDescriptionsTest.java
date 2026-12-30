package cn.fleet.app.rpglema.service.analysis;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class RpglemaDdsDescriptionsTest {
    private RpglemaLightParseResult parse(String source) {
        return new RpglemaLightSourceParser().parse("DDS_PF", "CIFD01.PF", source, 1000);
    }
    @Test void realCifd01DescriptionsAreSeparatedAndCommentsBelongToPreviousField() {
        var result = parse(String.join("\n",
                "     A                                      UNIQUE",
                "     A          R CIRD01",
                "     A                                      TEXT('证件类别对照标准表')",
                "     A            C01IDTYP       1A",
                "     A                                      COLHDG('证件类别代码')",
                "     A                                      TEXT('证件类别代码')",
                "     A            C01CUSTYP      1A",
                "     A                                      COLHDG('客户类型')",
                "     A                                      TEXT('客户类型')",
                "     A*  1=个人 2=对公 3=金融",
                "     A            C01IDDES      40O",
                "     A                                      COLHDG('证件名称')",
                "     A                                      TEXT('证件名称')",
                "     A          K C01IDTYP"));
        assertEquals(RpglemaLightSourceParser.VERSION, result.getParserVersion());
        assertEquals("证件类别对照标准表", result.getRecordDescriptions().getFirst().getValues().getFirst());
        assertEquals(3, result.getRecordDescriptions().getFirst().getStartLine());
        assertEquals(3, result.getFields().size());
        var customerType = result.getFields().get(1);
        assertEquals(List.of("客户类型"), customerType.getColumnHeadings());
        assertEquals("客户类型", customerType.getFieldText());
        assertEquals("1=个人 2=对公 3=金融", customerType.getSourceComment());
        assertEquals(10, customerType.getDescriptionEvidence().getLast().getStartLine());
        assertNull(result.getFields().getFirst().getSourceComment());
        assertNull(result.getFields().getLast().getSourceComment());
    }
    @Test void multipleHeadingsEscapesAndDdsContinuationPreserveLiteralSpaces() {
        var r = parse("     A          R REC\n     A            NAME          9A\n"
                + "     A                                      COLHDG('Client' 'O''Brien')\n"
                + "     A                                      TEXT('first +\n"
                + "     A                                      second')");
        assertEquals(List.of("Client", "O'Brien"), r.getFields().getFirst().getColumnHeadings());
        assertEquals("first second", r.getFields().getFirst().getFieldText());
        assertEquals(4, r.getFields().getFirst().getDescriptionEvidence().getLast().getStartLine());
        assertEquals(5, r.getFields().getFirst().getDescriptionEvidence().getLast().getEndLine());
        var minus = parse("     A          R REC\n     A            NAME          9A\n"
                + "     A                                      TEXT('a-\n"
                + "     A                                        b')");
        assertEquals("a  b", minus.getFields().getFirst().getFieldText());
    }
    @Test void recordAndKeyCommentsDoNotBecomeFieldNotesAndNumberedCommentsAreRecognized() {
        var r = parse("     A          R REC\n     A* record note\n     A            F1            1A\n"
                + "00010A* field note\n     A          K F1\n     A* key note\n     A          R REC2\n"
                + "     A                                      TEXT('second record')\n     A            F1            1A");
        assertEquals("field note", r.getFields().getFirst().getSourceComment());
        assertNull(r.getFields().getLast().getSourceComment());
        assertEquals("REC2", r.getRecordDescriptions().getFirst().getRecordFormat());
    }
    @Test void keywordsInsideLiteralsNeverCreateAnotherDescription() {
        var r = parse("     A          R REC\n     A            F1            1A\n"
                + "     A                                      TEXT('COLHDG(''fake'')')");
        assertEquals("COLHDG('fake')", r.getFields().getFirst().getFieldText());
        assertTrue(r.getFields().getFirst().getColumnHeadings().isEmpty());
    }
    @Test void malformedOrOversizedDescriptionProducesDiagnostics() {
        var r = parse("     A          R REC\n     A            F1            1A\n"
                + "     A                                      COLHDG('one' 'two' 'three' 'four')\n"
                + "     A                                      TEXT('" + "x".repeat(513) + "')");
        assertTrue(r.getFields().getFirst().getColumnHeadings().isEmpty());
        assertNull(r.getFields().getFirst().getFieldText());
        assertTrue(r.getDiagnostics().stream().anyMatch(d -> "DDS_DESCRIPTION_SYNTAX".equals(d.getCode())));
    }
    @Test void lfLocalKeyDeclarationsRetainDocumentation() {
        var r = new RpglemaLightSourceParser().parse("DDS_LF", "CLIENT.LF",
                "     A          R REC                       PFILE(CLIENT)\n"
                + "     A                                      TEXT('Client by type')\n"
                + "     A            KIND\n     A                                      COLHDG('Type')\n"
                + "     A                                      TEXT('Customer type')\n     A* 1=personal\n     A          K KIND", 1000);
        assertEquals("Client by type", r.getRecordDescriptions().getFirst().getValues().getFirst());
        assertEquals("Type", r.getFields().getFirst().getColumnHeadings().getFirst());
        assertEquals("1=personal", r.getFields().getFirst().getSourceComment());
    }
}
