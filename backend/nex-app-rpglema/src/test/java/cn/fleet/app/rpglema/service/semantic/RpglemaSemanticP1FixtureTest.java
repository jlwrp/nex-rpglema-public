package cn.fleet.app.rpglema.service.semantic;

import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;
import org.junit.jupiter.api.Test;

import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class RpglemaSemanticP1FixtureTest {
    private final RpglemaSemanticSourceParser parser = new RpglemaSemanticSourceParser();

    @Test
    void extractsConservativeEvidenceFromFrozenSixFileFixture() throws Exception {
        Path root = fixtureRoot();
        try (var files = Files.walk(root)) {
            assertEquals(6, files.filter(Files::isRegularFile).count());
        }

        RpglemaSemanticParseResult order = parse(root, "QRPGLESRC/ORDERFLOW.RPGLE",
                RpglemaSourceFileType.RPGLE);
        assertTrue(order.getFacts().stream().anyMatch(fact -> "COMPUTE".equals(fact.getFactType())
                && "ORDERQUANTITY".equals(fact.getSourceName()) && "ORDERTOTAL".equals(fact.getTargetName())));
        assertTrue(order.getFacts().stream().anyMatch(fact -> "CONDITION".equals(fact.getFactType())
                && "STATUS".equals(fact.getSourceName()) && fact.getTargetName().startsWith("CONDITION@")));
        assertTrue(order.getFacts().stream().anyMatch(fact -> "PARAM".equals(fact.getFactType())
                && "CUSTOMERID".equals(fact.getSourceName())
                && "WRITEAUDIT.ARG.1".equals(fact.getTargetName())));
        assertTrue(order.getFacts().stream().anyMatch(fact -> "OUTPUT".equals(fact.getFactType())
                && "QUANTITY".equals(fact.getSourceName())
                && "PRICEORDER.RETURN".equals(fact.getTargetName())));
        assertTrue(order.getFacts().stream().anyMatch(fact -> "ASSIGN".equals(fact.getFactType())
                && "*INLR".equals(fact.getTargetName())));

        RpglemaSemanticParseResult audit = parse(root, "QRPGLESRC/AUDIT.RPGLE",
                RpglemaSourceFileType.RPGLE);
        assertTrue(audit.getFacts().stream().anyMatch(fact -> "DATA_WRITE".equals(fact.getFactType())
                && "AUDITREC".equals(fact.getTargetName())));
        assertTrue(audit.getFacts().stream().anyMatch(fact -> "ASSIGN".equals(fact.getFactType())
                && "CUSTOMERID".equals(fact.getSourceName()) && "AUDCUST".equals(fact.getTargetName())));
        assertFalse(audit.getFacts().stream().anyMatch(fact -> "UST".equals(fact.getTargetName())));

        RpglemaSemanticParseResult sql = parse(root, "QSQLSRC/DYNAMIC.SQLRPGLE",
                RpglemaSourceFileType.SQLRPGLE);
        for (String field : new String[]{"STATUS", "BALANCE", "CUSTID"}) {
            assertTrue(sql.getFacts().stream().anyMatch(fact -> "FILE_FIELD_USE".equals(fact.getFactType())
                    && "CUSTPF".equals(fact.getSourceName()) && field.equals(fact.getTargetName())));
        }
        assertFalse(sql.getFacts().stream().anyMatch(fact -> "CUSTOMERID".equals(fact.getSourceName())
                || "STATEMENT".equals(fact.getSourceName()) || "CUSTOMERID".equals(fact.getTargetName())
                || "STATEMENT".equals(fact.getTargetName())));

        assertFalse(parser.supports(RpglemaSourceFileType.COPY));
        assertFalse(parser.supports(RpglemaSourceFileType.DDS_PF));
    }

    private RpglemaSemanticParseResult parse(Path root, String relative, String type) throws Exception {
        return parser.parse(type, Path.of(relative).getFileName().toString(),
                Files.readString(root.resolve(relative)), 10_000);
    }

    private Path fixtureRoot() throws URISyntaxException {
        return Path.of(getClass().getClassLoader().getResource("semantic/p1").toURI());
    }
}
