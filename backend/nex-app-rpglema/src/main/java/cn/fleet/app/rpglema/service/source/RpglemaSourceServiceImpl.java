package cn.fleet.app.rpglema.service.source;

import cn.fleet.app.rpglema.config.RpglemaStorageProperties;
import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceContentRespVO;
import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceFilePageReqVO;
import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceFileUpdateReqVO;
import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceTreeNodeRespVO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaUploadBatchDO;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceFileMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaUploadBatchMapper;
import cn.fleet.app.rpglema.enums.project.RpglemaProjectStatus;
import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;
import cn.fleet.app.rpglema.enums.source.RpglemaSourceParseStatus;
import cn.fleet.app.rpglema.enums.source.RpglemaUploadStatus;
import cn.fleet.app.rpglema.enums.source.RpglemaUploadType;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.app.rpglema.storage.RpglemaSourceStorage;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.common.util.object.BeanUtils;
import cn.fleet.framework.tenant.core.context.TenantContextHolder;
import jakarta.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
@Validated
public class RpglemaSourceServiceImpl implements RpglemaSourceService {

    private static final Logger log = LoggerFactory.getLogger(RpglemaSourceServiceImpl.class);
    private static final long VIEW_MAX_BYTES = 5L * 1024 * 1024;
    private static final int VIEW_DEFAULT_LINES = 500;
    private static final int VIEW_MAX_LINES = 2_000;
    private static final int BUFFER_SIZE = 8192;
    private static final DateTimeFormatter BATCH_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    @Resource
    private RpglemaStorageProperties storageProperties;
    @Resource
    private RpglemaSourceStorage storage;
    @Resource
    private RpglemaProjectService projectService;
    @Resource
    private RpglemaProjectMapper projectMapper;
    @Resource
    private RpglemaUploadBatchMapper uploadBatchMapper;
    @Resource
    private RpglemaSourceFileMapper sourceFileMapper;

    @Transactional(rollbackFor = Exception.class)
    public RpglemaUploadBatchDO importVersionZip(Long projectId, MultipartFile file, Long userId) {
        return ingestZip(projectId,file,userId,true);
    }
    @Override
    @Transactional(rollbackFor = Exception.class)
    public RpglemaUploadBatchDO uploadZip(Long projectId, MultipartFile file, Long loginUserId) {
        return ingestZip(projectId,file,loginUserId,false);
    }
    private RpglemaUploadBatchDO ingestZip(Long projectId, MultipartFile file, Long loginUserId, boolean isolated) {
        validateProjectManage(projectId, loginUserId);
        rejectLegacyUploadAfterVersion(projectId, isolated);
        if (file == null || file.isEmpty()) {
            throw exception(SOURCE_UPLOAD_EMPTY);
        }
        if (file.getSize() > storageProperties.getMaxArchiveBytes()) {
            throw exception(SOURCE_ARCHIVE_TOO_LARGE);
        }
        String fileName = normalizeUploadFilename(defaultIfBlank(file.getOriginalFilename(), "source.zip"));
        if (!fileName.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            throw exception(SOURCE_UPLOAD_FAILED);
        }
        String batchNo = createBatchNo();
        Path staging = null;
        Path published = null;
        try {
            staging = storage.createStagingRoot();
            Path original = staging.resolve("original").resolve(fileName);
            Files.createDirectories(original.getParent());
            long archiveBytes;
            try (InputStream input = file.getInputStream()) {
                archiveBytes = copyArchive(input, original);
            }
            Path contentRoot = Files.createDirectories(staging.resolve("content"));
            UploadCounter counter = new UploadCounter();
            try (InputStream input = Files.newInputStream(original)) {
                unzip(input, contentRoot, counter);
            }
            if (counter.totalBytes > archiveBytes * (long) storageProperties.getMaxCompressionRatio()) {
                throw exception(SOURCE_COMPRESSION_RATIO_EXCEEDED);
            }
            List<RpglemaSourceFileDO> sources = scanDirectory(projectId, contentRoot, projectEncoding(projectId));
            if (sources.isEmpty()) {
                throw exception(SOURCE_UPLOAD_EMPTY);
            }
            published = storage.publish(staging, requiredTenantId(), projectId, batchNo);
            staging = null;
            RpglemaUploadBatchDO batch = persistBatch(projectId, batchNo, RpglemaUploadType.ZIP, fileName,
                    published.resolve("original").resolve(fileName), published.resolve("content"), sources,
                    counter.totalBytes, isolated);
            registerRollbackCleanup(published);
            if (!isolated) markProjectUploaded(projectId);
            return batch;
        } catch (IOException error) {
            cleanupUpload(staging, published);
            log.warn("[uploadZip][project({}) batch({}) failed during isolated storage processing]", projectId, batchNo);
            throw exception(SOURCE_UPLOAD_FAILED);
        } catch (RuntimeException error) {
            cleanupUpload(staging, published);
            throw error;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RpglemaUploadBatchDO uploadDirectory(Long projectId, MultipartFile[] files, String[] relativePaths,
                                                 Long loginUserId) {
        return ingestDirectory(projectId,files,relativePaths,loginUserId,false);
    }
    @Transactional(rollbackFor = Exception.class)
    public RpglemaUploadBatchDO importVersionFiles(Long projectId, MultipartFile[] files, String[] paths, Long userId) {
        return ingestDirectory(projectId,files,paths,userId,true);
    }
    private RpglemaUploadBatchDO ingestDirectory(Long projectId, MultipartFile[] files, String[] relativePaths, Long loginUserId, boolean isolated) {
        validateProjectManage(projectId, loginUserId);
        rejectLegacyUploadAfterVersion(projectId, isolated);
        if (files == null || files.length == 0) {
            throw exception(SOURCE_UPLOAD_EMPTY);
        }
        if (relativePaths == null || files.length != relativePaths.length) {
            throw exception(SOURCE_DIRECTORY_MAPPING_INVALID);
        }
        String batchNo = createBatchNo();
        Path staging = null;
        Path published = null;
        try {
            staging = storage.createStagingRoot();
            Path contentRoot = Files.createDirectories(staging.resolve("content"));
            Set<String> uploadedPaths = new HashSet<>();
            UploadCounter counter = new UploadCounter();
            for (int index = 0; index < files.length; index++) {
                MultipartFile file = files[index];
                if (file == null) {
                    throw exception(SOURCE_UPLOAD_EMPTY);
                }
                String relativePath = normalizeRelativePath(relativePaths[index]);
                validatePathLength(relativePath);
                ensureUniquePath(uploadedPaths, relativePath);
                startEntry(counter);
                Path target = resolveSafePath(contentRoot, relativePath);
                Files.createDirectories(target.getParent());
                try (InputStream input = file.getInputStream()) {
                    copyExpandedFile(input, target, counter);
                }
            }
            List<RpglemaSourceFileDO> sources = scanDirectory(projectId, contentRoot, projectEncoding(projectId));
            if (sources.isEmpty()) {
                throw exception(SOURCE_UPLOAD_EMPTY);
            }
            published = storage.publish(staging, requiredTenantId(), projectId, batchNo);
            staging = null;
            RpglemaUploadBatchDO batch = persistBatch(projectId, batchNo, RpglemaUploadType.DIRECTORY, null,
                    null, published.resolve("content"), sources, counter.totalBytes, isolated);
            registerRollbackCleanup(published);
            if (!isolated) markProjectUploaded(projectId);
            return batch;
        } catch (IOException error) {
            cleanupUpload(staging, published);
            log.warn("[uploadDirectory][project({}) batch({}) failed during isolated storage processing]",
                    projectId, batchNo);
            throw exception(SOURCE_UPLOAD_FAILED);
        } catch (RuntimeException error) {
            cleanupUpload(staging, published);
            throw error;
        }
    }

    @Override
    public PageResult<RpglemaSourceFileDO> getSourceFilePage(RpglemaSourceFilePageReqVO request,
                                                             Long loginUserId) {
        validateProjectAccess(request.getProjectId(), loginUserId);
        return sourceFileMapper.selectSourceFilePage(request);
    }

    @Override
    public List<RpglemaSourceTreeNodeRespVO> getSourceTree(Long projectId, Long loginUserId) {
        validateProjectAccess(projectId, loginUserId);
        RpglemaSourceTreeNodeRespVO root = directoryNode("/", "/", null);
        Map<String, RpglemaSourceTreeNodeRespVO> directories = new HashMap<>();
        directories.put("", root);
        for (RpglemaSourceFileDO file : sourceFileMapper.selectListByProjectId(projectId)) {
            appendTreeNode(root, directories, file);
        }
        sortTree(root.getChildren());
        return root.getChildren();
    }

    @Override
    public RpglemaSourceFileDO getSourceFile(Long projectId, Long sourceFileId, Long loginUserId) {
        validateProjectAccess(projectId, loginUserId);
        return validateSourceFile(projectId, sourceFileId);
    }

    @Override
    public RpglemaSourceContentRespVO getSourceContent(Long projectId, Long sourceFileId, Integer line,
                                                       Integer endLine, Long loginUserId) {
        RpglemaSourceFileDO source = getSourceFile(projectId, sourceFileId, loginUserId);
        if (source.getFileSize() != null && source.getFileSize() > VIEW_MAX_BYTES) {
            throw exception(SOURCE_FILE_TOO_LARGE);
        }
        int start = line == null ? 1 : Math.max(1, line);
        int end = endLine == null ? start + VIEW_DEFAULT_LINES - 1 : endLine;
        if (end < start || (long) end - start + 1 > VIEW_MAX_LINES) {
            throw exception(SOURCE_VIEW_RANGE_INVALID);
        }
        Charset charset = resolveCharset(source.getEncoding());
        List<RpglemaSourceContentRespVO.Line> lines = new ArrayList<>();
        try {
            Path object = storage.resolveObjectKey(source.getStorageObjectKey());
            if (!Files.isRegularFile(object)) {
                throw exception(SOURCE_FILE_NOT_EXISTS);
            }
            try (BufferedReader reader = bufferedReader(object, charset)) {
                String content;
                int lineNo = 0;
                while ((content = reader.readLine()) != null) {
                    lineNo++;
                    if (lineNo < start) {
                        continue;
                    }
                    if (lineNo > end) {
                        break;
                    }
                    RpglemaSourceContentRespVO.Line responseLine = new RpglemaSourceContentRespVO.Line();
                    responseLine.setLineNo(lineNo);
                    responseLine.setContent(content);
                    lines.add(responseLine);
                }
            }
        } catch (IOException error) {
            throw exception(SOURCE_FILE_NOT_EXISTS);
        }
        RpglemaSourceContentRespVO response = BeanUtils.toBean(source, RpglemaSourceContentRespVO.class);
        response.setLines(lines);
        return response;
    }

    @Override
    public RpglemaSourceContentRespVO getVerifiedSourceContent(Long projectId, Long sourceFileId,
            String expectedChecksum, Integer line, Integer endLine, Long loginUserId) {
        var source = getSourceFile(projectId, sourceFileId, loginUserId);
        int start = line == null ? 1 : line, end = endLine == null ? start + 499 : endLine;
        if (start < 1 || end < start || (long) end - start >= VIEW_MAX_LINES) throw exception(SOURCE_VIEW_RANGE_INVALID);
        if (expectedChecksum == null || !expectedChecksum.equals(source.getChecksum()))
            throw exception(SOURCE_ANALYSIS_VERSION_CHANGED);
        try {
            Path object = storage.resolveObjectKey(source.getStorageObjectKey());
            if (Files.size(object) > VIEW_MAX_BYTES) throw exception(SOURCE_FILE_TOO_LARGE);
            // Hash and decode the same bounded bytes: an upload cannot race a second disk read.
            byte[] bytes;
            try (var stream = Files.newInputStream(object)) { bytes = stream.readNBytes((int) VIEW_MAX_BYTES + 1); }
            if (bytes.length > VIEW_MAX_BYTES) throw exception(SOURCE_FILE_TOO_LARGE);
            String digest = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
            if (!expectedChecksum.equals(digest)) throw exception(SOURCE_ANALYSIS_VERSION_CHANGED);
            String text = new String(bytes, resolveCharset(source.getEncoding()));
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            var result = BeanUtils.toBean(source, RpglemaSourceContentRespVO.class);
            var rows = new ArrayList<RpglemaSourceContentRespVO.Line>();
            String[] all = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
            int count = cn.fleet.app.rpglema.service.analysis.RpglemaSourceText.lineCount(all);
            result.setLineCount(count);
            for (int i = start; i <= Math.min(end, count); i++) {
                var row = new RpglemaSourceContentRespVO.Line(); row.setLineNo(i); row.setContent(all[i - 1]); rows.add(row);
            }
            result.setLines(rows); return result;
        } catch (java.io.IOException | java.security.NoSuchAlgorithmException error) { throw exception(SOURCE_FILE_NOT_EXISTS); }
    }

    @Override
    public void updateSourceFile(Long projectId, Long sourceFileId, RpglemaSourceFileUpdateReqVO request,
                                 Long loginUserId) {
        validateProjectManage(projectId, loginUserId);
        if (!RpglemaSourceFileType.VALUES.contains(request.getManualFileType())) {
            throw exception(SOURCE_UPLOAD_FAILED);
        }
        Charset charset = resolveCharset(defaultIfBlank(request.getEncoding(), StandardCharsets.UTF_8.name()));
        RpglemaSourceFileDO source = validateSourceFile(projectId, sourceFileId);
        if (source.getSourceVersionId() != null && source.getSourceVersionId() != 0L) throw exception(SOURCE_ANALYSIS_VERSION_CHANGED);
        source.setManualFileType(request.getManualFileType());
        source.setEncoding(charset.name());
        source.setDescription(request.getDescription());
        sourceFileMapper.updateById(source);
    }

    @Override
    public List<RpglemaUploadBatchDO> getUploadBatches(Long projectId, Long loginUserId) {
        validateProjectAccess(projectId, loginUserId);
        return uploadBatchMapper.selectListByProjectId(projectId);
    }

    private RpglemaUploadBatchDO persistBatch(Long projectId, String batchNo, String uploadType,
                                               String originalFileName, Path original, Path contentRoot,
                                               List<RpglemaSourceFileDO> sources, long totalBytes, boolean isolated) throws IOException {
        RpglemaUploadBatchDO batch = new RpglemaUploadBatchDO();
        batch.setProjectId(projectId);
        batch.setBatchNo(batchNo);
        batch.setUploadType(uploadType);
        batch.setOriginalFileName(originalFileName);
        batch.setOriginalObjectKey(original == null ? null : storage.toObjectKey(original));
        batch.setContentRootObjectKey(storage.toObjectKey(contentRoot));
        batch.setFileCount(sources.size());
        batch.setTotalSize(totalBytes);
        batch.setUploadStatus(RpglemaUploadStatus.SUCCESS);
        uploadBatchMapper.insert(batch);
        for (RpglemaSourceFileDO source : sources) {
            source.setUploadBatchId(batch.getId());
            source.setStorageObjectKey(storage.toObjectKey(contentRoot.resolve(source.getRelativePath())));
            if (isolated) { source.setSourceVersionId(batch.getId()); sourceFileMapper.insert(source); }
            else { source.setSourceVersionId(0L); upsertSourceFile(source); }
        }
        return batch;
    }

    private void upsertSourceFile(RpglemaSourceFileDO source) {
        RpglemaSourceFileDO existing = sourceFileMapper.selectByProjectIdAndRelativePathKey(
                source.getProjectId(), source.getRelativePathKey());
        if (existing == null) {
            sourceFileMapper.insert(source);
            return;
        }
        source.setId(existing.getId());
        source.setManualFileType(existing.getManualFileType());
        source.setDescription(existing.getDescription());
        if (existing.getEncoding() != null && !existing.getEncoding().isBlank()) {
            source.setEncoding(existing.getEncoding());
        }
        sourceFileMapper.updateById(source);
    }

    private List<RpglemaSourceFileDO> scanDirectory(Long projectId, Path root, Charset charset) throws IOException {
        List<RpglemaSourceFileDO> sources = new ArrayList<>();
        try (var paths = Files.walk(root)) {
            for (Path path : paths.filter(Files::isRegularFile).sorted().toList()) {
                String relativePath = root.relativize(path).toString().replace('\\', '/');
                if (isMetadataPath(relativePath)) {
                    continue;
                }
                SourceLineStats stats = countLines(path, charset);
                RpglemaSourceFileDO source = new RpglemaSourceFileDO();
                source.setProjectId(projectId);
                source.setRelativePath(relativePath);
                source.setRelativePathKey(sha256Text(relativePath.toLowerCase(Locale.ROOT)));
                source.setFileName(path.getFileName().toString());
                source.setMemberName(resolveMemberName(source.getFileName()));
                source.setModuleName(resolveModuleName(relativePath));
                source.setFileType(detectFileType(relativePath, path, charset));
                source.setEncoding(charset.name());
                source.setFileSize(Files.size(path));
                source.setLineCount(stats.lineCount);
                source.setCodeLineCount(stats.codeLineCount);
                source.setCommentLineCount(stats.commentLineCount);
                source.setBlankLineCount(stats.blankLineCount);
                source.setParseStatus(RpglemaSourceParseStatus.SCANNED);
                source.setChecksum(sha256(path));
                sources.add(source);
            }
        }
        return sources;
    }

    private void unzip(InputStream input, Path targetRoot, UploadCounter counter) throws IOException {
        Set<String> paths = new HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(input, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                startEntry(counter);
                String relativePath = normalizeRelativePath(entry.getName());
                validatePathLength(relativePath);
                ensureUniquePath(paths, relativePath);
                Path target = resolveSafePath(targetRoot, relativePath);
                if (entry.isDirectory()) {
                    Files.createDirectories(target);
                } else {
                    if (entry.getSize() > storageProperties.getMaxEntryBytes()) {
                        throw exception(SOURCE_ENTRY_TOO_LARGE);
                    }
                    Files.createDirectories(target.getParent());
                    copyExpandedFile(zip, target, counter);
                }
                zip.closeEntry();
            }
        }
    }

    private long copyArchive(InputStream input, Path target) throws IOException {
        long total = 0;
        byte[] buffer = new byte[BUFFER_SIZE];
        try (OutputStream output = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
            int length;
            while ((length = input.read(buffer)) != -1) {
                total += length;
                if (total > storageProperties.getMaxArchiveBytes()) {
                    throw exception(SOURCE_ARCHIVE_TOO_LARGE);
                }
                output.write(buffer, 0, length);
            }
        }
        return total;
    }

    private void copyExpandedFile(InputStream input, Path target, UploadCounter counter) throws IOException {
        long entryBytes = 0;
        byte[] buffer = new byte[BUFFER_SIZE];
        try (OutputStream output = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
            int length;
            while ((length = input.read(buffer)) != -1) {
                entryBytes += length;
                counter.totalBytes += length;
                if (entryBytes > storageProperties.getMaxEntryBytes()) {
                    throw exception(SOURCE_ENTRY_TOO_LARGE);
                }
                if (counter.totalBytes > storageProperties.getMaxTotalBytes()) {
                    throw exception(SOURCE_EXPANDED_SIZE_EXCEEDED);
                }
                output.write(buffer, 0, length);
            }
        }
    }

    private void startEntry(UploadCounter counter) {
        counter.entries++;
        if (counter.entries > storageProperties.getMaxEntries()) {
            throw exception(SOURCE_ENTRY_COUNT_EXCEEDED);
        }
    }

    static String normalizeRelativePath(String value) {
        String normalized = value == null ? "" : value.replace('\\', '/');
        if (normalized.isBlank() || normalized.startsWith("/") || normalized.matches("^[A-Za-z]:.*")) {
            throw exception(SOURCE_UPLOAD_INVALID_PATH);
        }
        try {
            Path relative = Paths.get(normalized).normalize();
            String result = relative.toString().replace('\\', '/');
            if (result.isBlank() || result.equals("..") || result.startsWith("../") || relative.isAbsolute()) {
                throw exception(SOURCE_UPLOAD_INVALID_PATH);
            }
            return result;
        } catch (InvalidPathException error) {
            throw exception(SOURCE_UPLOAD_INVALID_PATH);
        }
    }

    static String normalizeUploadFilename(String value) {
        String normalized = value == null ? "" : value.replace('\\', '/');
        if (normalized.isBlank() || normalized.length() > 255 || normalized.contains("/")
                || normalized.equals(".") || normalized.equals("..")) {
            throw exception(SOURCE_UPLOAD_INVALID_PATH);
        }
        return normalized;
    }

    static void ensureUniquePath(Set<String> paths, String relativePath) {
        if (!paths.add(relativePath.toLowerCase(Locale.ROOT))) {
            throw exception(SOURCE_UPLOAD_DUPLICATE_PATH, relativePath);
        }
    }

    static String detectNonDatabaseDdsType(String lowerPath) {
        if (lowerPath.endsWith(".bnd") || lowerPath.endsWith(".bnd.txt")) return RpglemaSourceFileType.BND;
        if (lowerPath.endsWith(".dspf")) {
            return RpglemaSourceFileType.DDS_DSPF;
        }
        if (lowerPath.endsWith(".prtf")) {
            return RpglemaSourceFileType.DDS_PRTF;
        }
        return null;
    }

    private void validatePathLength(String relativePath) {
        if (relativePath.length() > storageProperties.getMaxPathLength()) {
            throw exception(SOURCE_UPLOAD_INVALID_PATH);
        }
        for (String segment : relativePath.split("/")) {
            if (segment.isBlank() || segment.length() > 255) {
                throw exception(SOURCE_UPLOAD_INVALID_PATH);
            }
        }
    }

    private Path resolveSafePath(Path root, String relativePath) {
        Path target = root.resolve(relativePath).normalize();
        if (!target.startsWith(root)) {
            throw exception(SOURCE_UPLOAD_INVALID_PATH);
        }
        return target;
    }

    private SourceLineStats countLines(Path path, Charset charset) throws IOException {
        SourceLineStats stats = new SourceLineStats();
        try (BufferedReader reader = bufferedReader(path, charset)) {
            String line;
            while ((line = reader.readLine()) != null) {
                stats.lineCount++;
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    stats.blankLineCount++;
                } else if (trimmed.startsWith("*") || trimmed.startsWith("//")) {
                    stats.commentLineCount++;
                } else {
                    stats.codeLineCount++;
                }
            }
        }
        return stats;
    }

    private BufferedReader bufferedReader(Path path, Charset charset) throws IOException {
        return new BufferedReader(new InputStreamReader(Files.newInputStream(path), charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE).onUnmappableCharacter(CodingErrorAction.REPLACE)));
    }

    private String detectFileType(String relativePath, Path path, Charset charset) throws IOException {
        String lower = relativePath.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".c") || lower.endsWith(".c.txt")) return RpglemaSourceFileType.C;
        if (lower.endsWith(".h") || lower.endsWith(".h.txt")) return RpglemaSourceFileType.C_HEADER;
        String nonDatabaseDds = detectNonDatabaseDdsType(lower);
        if (nonDatabaseDds != null) return nonDatabaseDds;
        if (lower.endsWith(".sqlrpgle") || lower.endsWith(".sqlrpgle.txt")) return RpglemaSourceFileType.SQLRPGLE;
        if (lower.endsWith(".rpgle") || lower.endsWith(".rpg") || lower.endsWith(".rpgsrc")
                || lower.endsWith(".rpgle.txt")) return RpglemaSourceFileType.RPGLE;
        if (lower.endsWith(".cl") || lower.endsWith(".clle") || lower.endsWith(".clp")
                || lower.endsWith(".cl.txt")) return RpglemaSourceFileType.CL;
        if (lower.endsWith(".cpy") || lower.endsWith(".copy") || lower.endsWith(".copybook")) {
            return RpglemaSourceFileType.COPY;
        }
        if (lower.endsWith(".pf") || lower.endsWith(".pfdds")) return RpglemaSourceFileType.DDS_PF;
        if (lower.endsWith(".lf") || lower.endsWith(".lfdds")) return RpglemaSourceFileType.DDS_LF;
        return detectDdsByContent(path, charset);
    }

    private String detectDdsByContent(Path path, Charset charset) throws IOException {
        try (BufferedReader reader = bufferedReader(path, charset)) {
            String line;
            int count = 0;
            boolean recordFormat = false;
            boolean pfile = false;
            while ((line = reader.readLine()) != null && count++ < 80) {
                String upper = line.toUpperCase(Locale.ROOT);
                if (upper.matches("^.{5}A(?!\\*).{10}R\\s+[\\w#$@]{1,10}\\b.*")) recordFormat = true;
                if (upper.contains("PFILE(")) pfile = true;
            }
            if (recordFormat) return pfile ? RpglemaSourceFileType.DDS_LF : RpglemaSourceFileType.DDS_PF;
        }
        return RpglemaSourceFileType.OTHER;
    }

    private String resolveMemberName(String fileName) {
        int dot = fileName.indexOf('.');
        return (dot > 0 ? fileName.substring(0, dot) : fileName).toUpperCase(Locale.ROOT);
    }

    private String resolveModuleName(String relativePath) {
        int slash = relativePath.lastIndexOf('/');
        return slash > 0 ? relativePath.substring(0, slash) : "";
    }

    private String sha256(Path path) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = Files.newInputStream(path)) {
                byte[] buffer = new byte[BUFFER_SIZE];
                int length;
                while ((length = input.read(buffer)) != -1) digest.update(buffer, 0, length);
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }

    private String sha256Text(String value) {
        try {
            return java.util.HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable", error);
        }
    }

    private boolean isMetadataPath(String relativePath) {
        return relativePath.startsWith("__MACOSX/") || relativePath.equals(".DS_Store")
                || relativePath.contains("/.DS_Store") || relativePath.startsWith("._")
                || relativePath.contains("/._");
    }

    private void appendTreeNode(RpglemaSourceTreeNodeRespVO root,
                                Map<String, RpglemaSourceTreeNodeRespVO> directories,
                                RpglemaSourceFileDO file) {
        String[] segments = file.getRelativePath().split("/");
        String currentPath = "";
        RpglemaSourceTreeNodeRespVO parent = root;
        for (int index = 0; index < segments.length; index++) {
            String segment = segments[index];
            boolean last = index == segments.length - 1;
            currentPath = currentPath.isEmpty() ? segment : currentPath + "/" + segment;
            if (last) {
                RpglemaSourceTreeNodeRespVO node = new RpglemaSourceTreeNodeRespVO();
                node.setKey("file-" + file.getId());
                node.setTitle(segment);
                node.setDirectory(false);
                node.setSourceFileId(file.getId());
                node.setRelativePath(file.getRelativePath());
                node.setFileType(defaultIfBlank(file.getManualFileType(), file.getFileType()));
                parent.getChildren().add(node);
            } else {
                RpglemaSourceTreeNodeRespVO directory = directories.get(currentPath);
                if (directory == null) {
                    directory = directoryNode("dir-" + currentPath, segment, currentPath);
                    directories.put(currentPath, directory);
                    parent.getChildren().add(directory);
                }
                parent = directory;
            }
        }
    }

    private RpglemaSourceTreeNodeRespVO directoryNode(String key, String title, String path) {
        RpglemaSourceTreeNodeRespVO node = new RpglemaSourceTreeNodeRespVO();
        node.setKey(key);
        node.setTitle(title);
        node.setDirectory(true);
        node.setRelativePath(path);
        return node;
    }

    private void sortTree(List<RpglemaSourceTreeNodeRespVO> nodes) {
        nodes.sort(Comparator.comparing(RpglemaSourceTreeNodeRespVO::getDirectory).reversed()
                .thenComparing(RpglemaSourceTreeNodeRespVO::getTitle));
        nodes.forEach(node -> sortTree(node.getChildren()));
    }

    private RpglemaSourceFileDO validateSourceFile(Long projectId, Long sourceFileId) {
        RpglemaSourceFileDO source = sourceFileMapper.selectById(sourceFileId);
        if (source == null || !projectId.equals(source.getProjectId())) {
            throw exception(SOURCE_FILE_NOT_EXISTS);
        }
        return source;
    }

    private void validateProjectAccess(Long projectId, Long userId) {
        if (projectMapper.selectById(projectId) == null) throw exception(PROJECT_NOT_EXISTS);
        if (!projectService.hasProjectAccess(projectId, userId)) throw exception(PROJECT_ACCESS_DENIED);
    }

    private void validateProjectManage(Long projectId, Long userId) {
        if (projectMapper.selectById(projectId) == null) throw exception(PROJECT_NOT_EXISTS);
        if (!projectService.isProjectOwnerOrAdmin(projectId, userId)) throw exception(PROJECT_ACCESS_DENIED);
    }

    private void rejectLegacyUploadAfterVersion(Long projectId, boolean isolated) {
        if (isolated) return;
        Long scope = sourceFileMapper.currentScope(projectId);
        if (scope != null && scope != 0L) throw exception(SOURCE_ANALYSIS_VERSION_CHANGED);
    }

    private Charset projectEncoding(Long projectId) {
        RpglemaProjectDO project = projectMapper.selectById(projectId);
        return resolveCharset(project == null ? null : project.getDefaultEncoding());
    }

    private Charset resolveCharset(String value) {
        try {
            return Charset.forName(defaultIfBlank(value, StandardCharsets.UTF_8.name()));
        } catch (RuntimeException error) {
            throw exception(SOURCE_ENCODING_INVALID);
        }
    }

    private void markProjectUploaded(Long projectId) {
        RpglemaProjectDO project = new RpglemaProjectDO();
        project.setId(projectId);
        project.setProjectStatus(RpglemaProjectStatus.UPLOADED);
        projectMapper.updateById(project);
    }

    private Long requiredTenantId() {
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null || tenantId <= 0) throw exception(SOURCE_UPLOAD_FAILED);
        return tenantId;
    }

    private String createBatchNo() {
        return "RPU" + BATCH_TIME_FORMATTER.format(LocalDateTime.now()) + "-"
                + UUID.randomUUID().toString().substring(0, 8);
    }

    private void registerRollbackCleanup(Path published) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) storage.deleteRecursivelyQuietly(published);
            }
        });
    }

    private void cleanupUpload(Path staging, Path published) {
        storage.deleteRecursivelyQuietly(staging);
        storage.deleteRecursivelyQuietly(published);
    }

    private String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static final class UploadCounter {
        private int entries;
        private long totalBytes;
    }

    private static final class SourceLineStats {
        private int lineCount;
        private int codeLineCount;
        private int commentLineCount;
        private int blankLineCount;
    }

}
