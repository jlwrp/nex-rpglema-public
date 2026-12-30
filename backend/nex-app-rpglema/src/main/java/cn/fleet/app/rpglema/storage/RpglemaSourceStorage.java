package cn.fleet.app.rpglema.storage;

import cn.fleet.app.rpglema.config.RpglemaStorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.UUID;
import java.util.regex.Pattern;

/** Resolves only application-owned relative object keys under one configured root. */
@Component
public class RpglemaSourceStorage {

    private static final Logger log = LoggerFactory.getLogger(RpglemaSourceStorage.class);
    private static final Pattern BATCH_NO = Pattern.compile("RPU[0-9]{14}-[a-f0-9]{8}");
    private static final Pattern REPORT_NO = Pattern.compile("RPR[0-9]{14}-[a-f0-9]{8}");

    private final RpglemaStorageProperties properties;

    public RpglemaSourceStorage(RpglemaStorageProperties properties) {
        this.properties = properties;
    }

    public Path createStagingRoot() throws IOException {
        Path root = root();
        Path staging = root.resolve(".staging").resolve(UUID.randomUUID().toString()).normalize();
        ensureOwned(root, staging);
        return Files.createDirectories(staging);
    }

    public Path publish(Path stagingRoot, Long tenantId, Long projectId, String batchNo) throws IOException {
        requirePositive(tenantId, "tenantId");
        requirePositive(projectId, "projectId");
        if (batchNo == null || !BATCH_NO.matcher(batchNo).matches()) {
            throw new IllegalArgumentException("invalid batch number");
        }
        Path root = root();
        Path source = stagingRoot.toAbsolutePath().normalize();
        ensureOwned(root, source);
        if (!source.startsWith(root.resolve(".staging"))) {
            throw new IllegalArgumentException("staging path is outside the staging area");
        }
        Path target = root.resolve("tenants").resolve(tenantId.toString())
                .resolve("projects").resolve(projectId.toString())
                .resolve("uploads").resolve(batchNo).normalize();
        ensureOwned(root, target);
        Files.createDirectories(target.getParent());
        try {
            return Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            return Files.move(source, target);
        }
    }

    public Path publishReport(Path stagingRoot, Long tenantId, Long projectId, String reportNo) throws IOException {
        requirePositive(tenantId, "tenantId");
        requirePositive(projectId, "projectId");
        if (reportNo == null || !REPORT_NO.matcher(reportNo).matches()) {
            throw new IllegalArgumentException("invalid report number");
        }
        Path root = root();
        Path source = stagingRoot.toAbsolutePath().normalize();
        ensureOwned(root, source);
        if (!source.startsWith(root.resolve(".staging"))) {
            throw new IllegalArgumentException("staging path is outside the staging area");
        }
        Path target = root.resolve("tenants").resolve(tenantId.toString())
                .resolve("projects").resolve(projectId.toString())
                .resolve("reports").resolve(reportNo).normalize();
        ensureOwned(root, target);
        Files.createDirectories(target.getParent());
        try {
            return Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            return Files.move(source, target);
        }
    }

    public String toObjectKey(Path path) throws IOException {
        Path root = root();
        Path object = path.toAbsolutePath().normalize();
        ensureOwned(root, object);
        return root.relativize(object).toString().replace('\\', '/');
    }

    public Path resolveObjectKey(String objectKey) throws IOException {
        if (objectKey == null || objectKey.isBlank() || objectKey.indexOf('\0') >= 0) {
            throw new IOException("invalid object key");
        }
        Path relative;
        try {
            relative = Paths.get(objectKey.replace('\\', '/')).normalize();
        } catch (RuntimeException exception) {
            throw new IOException("invalid object key", exception);
        }
        if (relative.isAbsolute() || relative.startsWith("..")) {
            throw new IOException("invalid object key");
        }
        Path root = root();
        Path resolved = root.resolve(relative).normalize();
        ensureOwned(root, resolved);
        return resolved;
    }

    public void deleteRecursivelyQuietly(Path target) {
        if (target == null) {
            return;
        }
        try {
            Path root = root();
            Path normalized = target.toAbsolutePath().normalize();
            ensureOwned(root, normalized);
            if (normalized.equals(root)) {
                throw new IOException("refusing to delete storage root");
            }
            if (!Files.exists(normalized)) {
                return;
            }
            try (var paths = Files.walk(normalized)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        } catch (IOException exception) {
            // Avoid exposing deployment-specific filesystem paths from cleanup failures.
            log.warn("[deleteRecursivelyQuietly][failed to clean application-owned upload residue]");
        }
    }

    private Path root() throws IOException {
        Path root = Paths.get(properties.getRootPath()).toAbsolutePath().normalize();
        if (root.getParent() == null) {
            throw new IOException("storage root cannot be a filesystem root");
        }
        return Files.createDirectories(root);
    }

    private void ensureOwned(Path root, Path candidate) throws IOException {
        if (!candidate.startsWith(root)) {
            throw new IOException("path is outside application storage");
        }
    }

    private void requirePositive(Long value, String name) {
        if (value == null || value <= 0) {
            throw new IllegalArgumentException(name + " must be positive");
        }
    }

}
