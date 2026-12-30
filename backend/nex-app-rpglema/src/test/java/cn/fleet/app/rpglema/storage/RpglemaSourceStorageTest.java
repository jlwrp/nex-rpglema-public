package cn.fleet.app.rpglema.storage;

import cn.fleet.app.rpglema.config.RpglemaStorageProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class RpglemaSourceStorageTest {

    @TempDir
    private Path tempDir;

    @Test
    void publishesTenantProjectPathAndReturnsRelativeObjectKey() throws Exception {
        RpglemaSourceStorage storage = storage();
        Path staging = storage.createStagingRoot();
        Path source = staging.resolve("content/QRPGLESRC/DEMO.RPGLE");
        Files.createDirectories(source.getParent());
        Files.writeString(source, "**free\nreturn;");

        Path published = storage.publish(staging, 7L, 9L, "RPU20260820120000-abcdef12");
        String key = storage.toObjectKey(published.resolve("content/QRPGLESRC/DEMO.RPGLE"));

        assertEquals("tenants/7/projects/9/uploads/RPU20260820120000-abcdef12/content/QRPGLESRC/DEMO.RPGLE",
                key);
        assertFalse(Path.of(key).isAbsolute());
        assertEquals("**free\nreturn;", Files.readString(storage.resolveObjectKey(key)));
    }

    @Test
    void rejectsTraversalObjectKeyAndNeverDeletesRoot() throws Exception {
        RpglemaSourceStorage storage = storage();
        assertThrows(IOException.class, () -> storage.resolveObjectKey("../outside"));
        Path marker = tempDir.resolve("storage/marker.txt");
        Files.createDirectories(marker.getParent());
        Files.writeString(marker, "keep");

        storage.deleteRecursivelyQuietly(marker.getParent());

        assertTrue(Files.exists(tempDir.resolve("storage")));
    }

    @Test
    void publishesReportIntoOwnedImmutableDirectory() throws Exception {
        RpglemaSourceStorage storage = storage();
        Path staging = storage.createStagingRoot();
        Files.writeString(staging.resolve("report.md"), "# report");
        Files.writeString(staging.resolve("report.html"), "<h1>report</h1>");

        Path published = storage.publishReport(staging, 7L, 9L, "RPR20260902120000-abcdef12");

        assertEquals("tenants/7/projects/9/reports/RPR20260902120000-abcdef12/report.md",
                storage.toObjectKey(published.resolve("report.md")));
        assertThrows(IOException.class, () -> storage.publishReport(tempDir, 7L, 9L,
                "RPR20260902120000-abcdef12"));
    }

    private RpglemaSourceStorage storage() {
        RpglemaStorageProperties properties = new RpglemaStorageProperties();
        properties.setRootPath(tempDir.resolve("storage").toString());
        return new RpglemaSourceStorage(properties);
    }

}
