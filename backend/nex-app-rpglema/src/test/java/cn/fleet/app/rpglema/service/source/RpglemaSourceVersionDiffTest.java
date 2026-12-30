package cn.fleet.app.rpglema.service.source;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static cn.fleet.app.rpglema.service.source.RpglemaSourceVersionDiff.*;

class RpglemaSourceVersionDiffTest {
    private static final String A = "a".repeat(64), B = "b".repeat(64);
    private static Entry e(String path, String hash) { return new Entry(path, hash); }

    @Test void mergePreservesUnprovidedFilesAndDistinguishesSameNamedDirectories() {
        var base = List.of(e("cis/MOD/ONE.RPGLE", A), e("cis/COPY/ONE.RPGLE", A));
        var result = compare(base, List.of(e("cis\\MOD\\ONE.RPGLE", B), e("cis/MOD/TWO.RPGLE", A)), Mode.MERGE);
        assertTrue(result.changed());
        assertEquals(3, result.result().size());
        assertTrue(result.items().contains(new Item("cis/COPY/ONE.RPGLE", Change.NOT_PROVIDED)));
        assertTrue(result.items().contains(new Item("cis/MOD/ONE.RPGLE", Change.MODIFIED)));
    }

    @Test void fullReplacementRemovesUnprovidedAndIdenticalImportIsUnchanged() {
        var base = List.of(e("a/A.PF", A), e("a/B.PF", B));
        assertFalse(compare(base, base, Mode.REPLACE).changed());
        var replacement = compare(base, List.of(e("A/a.pf", A)), Mode.REPLACE);
        assertTrue(replacement.changed());
        assertEquals(List.of(e("a/A.PF", A)), replacement.result());
    }

    @Test void rejectsDuplicatePathsAndPathTraversal() {
        assertThrows(IllegalArgumentException.class, () -> compare(List.of(), List.of(e("a/x", A), e("A/X", A)), Mode.MERGE));
        for (String path : List.of("../x", "C:/x", "/x", "a//b", "a/./b"))
            assertThrows(IllegalArgumentException.class, () -> compare(List.of(), List.of(e(path, A)), Mode.MERGE));
        assertThrows(IllegalArgumentException.class, () -> compare(List.of(), List.of(e("a/x", "bad")), Mode.MERGE));
    }
}
