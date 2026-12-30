package cn.fleet.app.rpglema.service.semantic;

import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RpglemaSemanticSourceParserTest {
    private final RpglemaSemanticSourceParser parser = new RpglemaSemanticSourceParser();

    @Test
    void excludesApqry407TrailingAnnotationWithoutLosingTheRealConditionOrLineNumber() {
        String source = "      *\n".repeat(52)
                + "     C                   IF        A407I_ACCT = *BLANK                                               B01                \n";
        RpglemaSemanticParseResult result = parser.parse(RpglemaSourceFileType.RPGLE, "APQRY407", source, 100);
        assertEquals(1, result.getFacts().size());
        var condition = result.getFacts().getFirst();
        assertEquals("CONDITION", condition.getFactType());
        assertEquals("A407I_ACCT", condition.getSourceName());
        assertEquals("A407I_ACCT = *BLANK", condition.getExpression());
        assertEquals("IF A407I_ACCT = *BLANK", condition.getStatement());
        assertEquals(53, condition.getStartLine());
        assertEquals(53, condition.getEndLine());
        assertEquals(53, result.getLineCount());
    }

    @Test
    void ignoresOnlyFixedCColumnsAfter80AcrossAllSemanticExtractors() {
        String source = String.format("%-80s%s%n", "     C                   EVAL      TOTAL = AMOUNT", " + FAKE; if PHANTOM; OTHER.FIELD; send(GHOST)")
                + String.format("%-80s%s%n", "     C                   UPDATE    ORDREC", " CHANGED")
                + "     C                   IF        B01 = FLAG\n"
                + "     C                   EVAL      TEXT = 'B01 // literal'\n"
                + "      *                  EVAL      COMMENTED = BAD\n";
        var result = parser.parse(RpglemaSourceFileType.RPGLE, "FIXED", source, 100);
        assertTrue(result.getFacts().stream().anyMatch(f -> "AMOUNT".equals(f.getSourceName()) && "TOTAL".equals(f.getTargetName())));
        assertTrue(result.getFacts().stream().anyMatch(f -> "B01".equals(f.getSourceName()) && f.getStartLine() == 3));
        assertTrue(result.getFacts().stream().anyMatch(f -> "DATA_WRITE".equals(f.getFactType()) && "ORDREC".equals(f.getTargetName())));
        assertTrue(result.getFacts().stream().anyMatch(f -> f.getStatement().contains("'B01 // literal'")));
        assertTrue(result.getFacts().stream().noneMatch(f -> f.getStatement().matches(".*(FAKE|PHANTOM|OTHER|GHOST|CHANGED|COMMENTED).*")));
    }

    @Test
    void keepsFreeFormOperandsAfterColumn80AndQuotedCommentMarkers() {
        String source = "**free\n" + "     /free\n"
                + "if " + " ".repeat(82) + "B01 = FLAG; // ignored COMMENT\nendif;\n"
                + "TEXT = 'B01 // literal';\n";
        var result = parser.parse(RpglemaSourceFileType.RPGLE, "FREE", source, 100);
        assertTrue(result.getFacts().stream().anyMatch(f -> "B01".equals(f.getSourceName())));
        assertTrue(result.getFacts().stream().anyMatch(f -> "FLAG".equals(f.getSourceName())));
        assertTrue(result.getFacts().stream().noneMatch(f -> "COMMENT".equals(f.getSourceName())));
        assertTrue(result.getFacts().stream().anyMatch(f -> f.getStatement().contains("'B01 // literal'")));
    }

    @Test
    void preservesFullyFreeColumnsThatResembleFixedSpecifications() {
        RpglemaSemanticParseResult result = parser.parse(RpglemaSourceFileType.RPGLE, "FREE.RPGLE",
                "**free\n  AUDCUST = customerId;\n     Customer = amount;\nX = A*B;\n*inlr = *on;\n", 100);
        assertTrue(result.getFacts().stream().anyMatch(f -> "AUDCUST".equals(f.getTargetName())
                && "CUSTOMERID".equals(f.getSourceName()) && f.getStartLine() == 2));
        assertTrue(result.getFacts().stream().anyMatch(f -> "CUSTOMER".equals(f.getTargetName())
                && "AMOUNT".equals(f.getSourceName())));
        assertEquals(2, result.getFacts().stream().filter(f -> "COMPUTE".equals(f.getFactType())
                && "X".equals(f.getTargetName())).count());
        assertFalse(result.getFacts().stream().anyMatch(f -> "UST".equals(f.getTargetName())));
        assertTrue(result.getFacts().stream().anyMatch(f -> "ASSIGN".equals(f.getFactType())
                && "*INLR".equals(f.getTargetName())));
    }

    @Test
    void respectsFreeBlocksAndKeepsFixedCalculationsAndComments() {
        RpglemaSemanticParseResult result = parser.parse(RpglemaSourceFileType.RPGLE, "MIXED.RPGLE",
                "     /free\n     Customer = amount;\n     /end-free\n"
                        + "00010C     eval total = source;\n00020* ignored = value;\n", 100);
        assertTrue(result.getFacts().stream().anyMatch(f -> "CUSTOMER".equals(f.getTargetName())
                && "AMOUNT".equals(f.getSourceName())));
        assertTrue(result.getFacts().stream().anyMatch(f -> "TOTAL".equals(f.getTargetName())
                && "SOURCE".equals(f.getSourceName()) && f.getStartLine() == 4));
        assertFalse(result.getFacts().stream().anyMatch(f -> "IGNORED".equals(f.getTargetName())));
    }

    @Test
    void extractsSixFileP1FixtureWithoutInventingResolvedLineage() {
        List<Fixture> fixtures = List.of(
                new Fixture("ASSIGN.RPGLE", RpglemaSourceFileType.RPGLE,
                        "**free\ncustomerName = inputName;\n", "ASSIGN"),
                new Fixture("COMPUTE.RPGLE", RpglemaSourceFileType.RPGLE,
                        "**free\ntotal = quantity * price;\n", "COMPUTE"),
                new Fixture("CONDITION.RPGLE", RpglemaSourceFileType.RPGLE,
                        "**free\nif total > creditLimit;\nendif;\n", "CONDITION"),
                new Fixture("PARAM.RPGLE", RpglemaSourceFileType.RPGLE,
                        "**free\ndcl-pi *n;\n customerId packed(10);\nend-pi;\nreturn customerId;\n", "PARAM"),
                new Fixture("WRITE.SQLRPGLE", RpglemaSourceFileType.SQLRPGLE,
                        "**free\nexec sql update CUST set CUST.STATUS = :newStatus where CUST.ID = :customerId;\n",
                        "DATA_WRITE"),
                new Fixture("OUTPUT.RPGLE", RpglemaSourceFileType.RPGLE,
                        "**free\nreturn resultValue;\n", "OUTPUT"));

        for (Fixture fixture : fixtures) {
            RpglemaSemanticParseResult result = parser.parse(fixture.type(), fixture.name(), fixture.source(), 100);
            assertTrue(result.getFacts().stream().anyMatch(fact -> fixture.expectedType().equals(fact.getFactType())),
                    fixture.name());
            assertEquals(RpglemaSemanticSourceParser.VERSION, result.getSemanticVersion());
            assertEquals(parser.digest(result), parser.digest(
                    parser.parse(fixture.type(), fixture.name(), fixture.source(), 100)));
            for (int index = 0; index < result.getFacts().size(); index++) {
                assertEquals(index + 1, result.getFacts().get(index).getOrdinal());
                assertEquals("EXPLICIT", result.getFacts().get(index).getCertainty());
            }
        }

        RpglemaSemanticParseResult sql = parser.parse(RpglemaSourceFileType.SQLRPGLE, "WRITE",
                fixtures.get(4).source(), 100);
        assertTrue(sql.getFacts().stream().anyMatch(fact -> "FILE_FIELD_USE".equals(fact.getFactType())
                && "CUST".equals(fact.getSourceName()) && "STATUS".equals(fact.getTargetName())
                && "QUALIFIER".equals(fact.getSourceKind())));
        assertFalse(sql.getFacts().stream().anyMatch(fact -> "NEWSTATUS".equals(fact.getSourceName())
                || "CUSTOMERID".equals(fact.getSourceName()) || "NEWSTATUS".equals(fact.getTargetName())
                || "CUSTOMERID".equals(fact.getTargetName())));
    }

    @Test
    void preservesDynamicAndCrossProgramUnknownsByNotEmittingClaims() {
        String source = "**free\nexec sql execute immediate :dynamicSql;\n"
                + "callp(e) %paddr(resolveLater)(target);\n";
        RpglemaSemanticParseResult result = parser.parse(RpglemaSourceFileType.SQLRPGLE, "DYNAMIC", source, 100);
        assertTrue(result.getFacts().isEmpty());
    }

    @Test
    void enforcesBoundedFacts() {
        assertThrows(RpglemaSemanticSourceParser.FactLimitExceededException.class,
                () -> parser.parse(RpglemaSourceFileType.RPGLE, "LIMIT",
                        "**free\na = b;\nc = d;\n", 1));
    }

    @Test
    void preservesMultilineEvidenceRange() {
        RpglemaSemanticParseResult result = parser.parse(RpglemaSourceFileType.RPGLE, "MULTI",
                "**free\ntotal =\n quantity * price;\n", 10);
        assertEquals(2, result.getFacts().size());
        assertTrue(result.getFacts().stream().allMatch(fact -> "COMPUTE".equals(fact.getFactType())));
        assertTrue(result.getFacts().stream().allMatch(fact -> fact.getStartLine() == 2));
        assertTrue(result.getFacts().stream().allMatch(fact -> fact.getEndLine() == 3));
    }

    private record Fixture(String name, String type, String source, String expectedType) {}
}
