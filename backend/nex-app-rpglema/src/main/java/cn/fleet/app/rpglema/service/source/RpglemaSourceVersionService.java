package cn.fleet.app.rpglema.service.source;

import cn.fleet.app.rpglema.dal.dataobject.source.*;
import cn.fleet.app.rpglema.dal.mysql.source.*;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.app.rpglema.storage.RpglemaSourceStorage;
import cn.fleet.framework.common.util.json.JsonUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.nio.file.Files;
import java.security.MessageDigest;
import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

/** Durable complete manifests; publication serializes on the application project row. */
@Service
public class RpglemaSourceVersionService {
    @Resource private RpglemaSourceVersionMapper versions;
    @Resource private RpglemaSourceVersionHeadMapper heads;
    @Resource private RpglemaSourceFileMapper files;
    @Resource private RpglemaUploadBatchMapper batches;
    @Resource private RpglemaProjectMapper projects;
    @Resource private RpglemaProjectService access;
    @Resource private RpglemaSourceStorage storage;
    @Resource private RpglemaSourceServiceImpl ingestion;

    /** Import and draft publication share one transaction; failed previews leave no successful orphan batch. */
    @Transactional(rollbackFor = Exception.class)
    public Long importDraft(Long projectId, String name, RpglemaSourceVersionDiff.Mode mode,
                            org.springframework.web.multipart.MultipartFile archive,
                            org.springframework.web.multipart.MultipartFile[] incoming, String[] paths, Long userId) {
        check(projectId,userId,true);
        var batch = archive != null ? ingestion.importVersionZip(projectId,archive,userId)
                : ingestion.importVersionFiles(projectId,incoming,paths,userId);
        return prepare(projectId,name,mode,importedFileIds(projectId,batch.getId(),userId),userId);
    }

    public List<Long> importedFileIds(Long projectId, Long batchId, Long userId) {
        check(projectId,userId,true);
        return files.selectListByProjectIdAndUploadBatchId(projectId,batchId).stream().map(RpglemaSourceFileDO::getId).toList();
    }

    public List<RpglemaSourceVersionDO> list(Long projectId, Long userId) {
        check(projectId, userId, false);
        var head = heads.selectByProject(projectId);
        var rows = versions.selectByProject(projectId);
        rows.forEach(row -> row.setCurrentVersion(head != null && Objects.equals(head.getVersionId(), row.getId())));
        return rows;
    }

    public RpglemaSourceVersionDO get(Long projectId, Long id, Long userId) {
        check(projectId, userId, false);
        return require(projectId, id);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long prepare(Long projectId, String name, RpglemaSourceVersionDiff.Mode mode,
                        List<Long> incomingFileIds, Long userId) {
        check(projectId, userId, true);
        if (incomingFileIds == null
                || incomingFileIds.isEmpty() || incomingFileIds.size() > 20000)
            throw new IllegalArgumentException("invalid source version request");
        projects.selectByIdForUpdate(projectId);
        var head = heads.selectByProject(projectId);
        List<RpglemaSourceFileDO> previous = head == null ? files.selectListByProjectId(projectId) : manifest(require(projectId, head.getVersionId()));
        List<RpglemaSourceFileDO> incoming = new ArrayList<>();
        for (Long id : incomingFileIds) {
            var file = files.selectById(id);
            if (file == null || !projectId.equals(file.getProjectId())) throw exception(SOURCE_FILE_NOT_EXISTS);
            verify(file); incoming.add(file);
        }
        var diff = RpglemaSourceVersionDiff.compare(entries(previous), entries(incoming), mode);
        previous.forEach(this::verify);
        if (!diff.changed() && head != null) return head.getVersionId();
        Map<String,RpglemaSourceFileDO> byPath = new HashMap<>();
        previous.forEach(f -> byPath.put(key(f.getRelativePath()), f));
        incoming.forEach(f -> {
            String pathKey=key(f.getRelativePath());
            var old=byPath.get(pathKey);
            if (old != null && old.getChecksum().equalsIgnoreCase(f.getChecksum())) return;
            if (old != null) {
                f.setManualFileType(old.getManualFileType());
                f.setDescription(old.getDescription());
                if (old.getEncoding()!=null && !old.getEncoding().isBlank()) f.setEncoding(old.getEncoding());
            }
            byPath.put(pathKey,f);
        });
        var complete = diff.result().stream().map(e -> byPath.get(key(e.path())))
                .sorted(Comparator.comparing(RpglemaSourceFileDO::getRelativePath)).toList();
        complete.forEach(this::verify);
        var version = new RpglemaSourceVersionDO();
        version.setProjectId(projectId); version.setVersionName(newVersionNumber());
        version.setBaseVersionId(head == null ? null : head.getVersionId());
        version.setBaseManifestDigest(fingerprint(previous));
        version.setVersionStatus("DRAFT"); version.setImportMode(mode.name());
        version.setManifestJson(JsonUtils.toJsonString(complete));
        version.setPreviewJson(JsonUtils.toJsonString(diff.items()));
        version.setManifestDigest(digest(version.getManifestJson().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        version.setFileCount(complete.size()); versions.insert(version);
        return version.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void publish(Long projectId, Long versionId, Long userId) {
        check(projectId, userId, true);
        var lockedProject = projects.selectByIdForUpdate(projectId);
        var version = require(projectId, versionId);
        if ("PUBLISHED".equals(version.getVersionStatus())) return;
        var head = heads.selectByProject(projectId);
        if (!Objects.equals(version.getBaseVersionId(), head == null ? null : head.getVersionId()))
            throw exception(SOURCE_VERSION_PREVIEW_STALE);
        if (head == null && !fingerprint(files.selectListByProjectId(projectId)).equals(version.getBaseManifestDigest()))
            throw exception(SOURCE_VERSION_PREVIEW_STALE);
        if (!"DRAFT".equals(version.getVersionStatus())) throw new IllegalStateException("版本不可发布");
        String actual = digest(version.getManifestJson().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (!actual.equals(version.getManifestDigest())) throw new IllegalStateException("版本清单校验失败");
        var complete = manifest(version);
        if (complete.size() != version.getFileCount()) throw new IllegalStateException("版本文件数量不符");
        complete.forEach(this::verify);
        var batch = new RpglemaUploadBatchDO(); batch.setProjectId(projectId);
        batch.setBatchNo("RPU"+java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))+"-"+UUID.randomUUID().toString().substring(0,8));
        batch.setUploadType("DIRECTORY");batch.setOriginalFileName(version.getVersionName());
        batch.setContentRootObjectKey("version-manifest");batch.setFileCount(complete.size());
        batch.setTotalSize(complete.stream().mapToLong(RpglemaSourceFileDO::getFileSize).sum());batch.setUploadStatus("SUCCESS");batches.insert(batch);
        for (var file : complete) {
            file.setId(null);file.setUploadBatchId(batch.getId());file.setSourceVersionId(batch.getId());
            file.setCreateTime(null);file.setUpdateTime(null);files.insert(file);
        }
        version.setAnalysisBatchId(batch.getId());
        version.setManifestJson(JsonUtils.toJsonString(complete));
        version.setManifestDigest(digest(version.getManifestJson().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        version.setVersionStatus("PUBLISHED"); versions.updateById(version);
        if (lockedProject != null && !cn.fleet.app.rpglema.enums.project.RpglemaProjectStatus.ANALYZING.equals(lockedProject.getProjectStatus())) {
            var project = new cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO();
            project.setId(projectId); project.setProjectStatus(cn.fleet.app.rpglema.enums.project.RpglemaProjectStatus.UPLOADED);
            projects.updateById(project);
        }
        if (head == null) {
            head = new RpglemaSourceVersionHeadDO();head.setProjectId(projectId);head.setVersionId(versionId);heads.insert(head);
        } else { head.setVersionId(versionId);heads.updateById(head); }
    }

    @Transactional(rollbackFor = Exception.class)
    public Long prepareMetadata(Long projectId, Long fileId,
            cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceFileUpdateReqVO request, Long userId) {
        check(projectId,userId,true);
        if (!cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType.VALUES.contains(request.getManualFileType()))
            throw exception(SOURCE_UPLOAD_FAILED);
        String encoding;
        try { encoding=java.nio.charset.Charset.forName(request.getEncoding()==null || request.getEncoding().isBlank()
                ? "UTF-8" : request.getEncoding()).name(); }
        catch (RuntimeException error) { throw exception(SOURCE_ENCODING_INVALID); }
        projects.selectByIdForUpdate(projectId);
        var head=heads.selectByProject(projectId);
        if(head==null) throw exception(SOURCE_VERSION_PREVIEW_STALE);
        var current=require(projectId,head.getVersionId());
        if(!"PUBLISHED".equals(current.getVersionStatus())) throw exception(SOURCE_VERSION_PREVIEW_STALE);
        var previous=manifest(current);
        var target=previous.stream().filter(f->fileId.equals(f.getId())).findFirst()
                .orElseThrow(()->exception(SOURCE_VERSION_PREVIEW_STALE));
        previous.forEach(this::verify);
        if(Objects.equals(target.getManualFileType(),request.getManualFileType())
                && Objects.equals(target.getEncoding(),encoding)
                && Objects.equals(target.getDescription(),request.getDescription())) return head.getVersionId();
        String baseDigest=fingerprint(previous);
        target.setManualFileType(request.getManualFileType());target.setEncoding(encoding);target.setDescription(request.getDescription());
        var items=previous.stream().map(f->new RpglemaSourceVersionDiff.Item(f.getRelativePath(),
                fileId.equals(f.getId()) ? RpglemaSourceVersionDiff.Change.MODIFIED : RpglemaSourceVersionDiff.Change.SAME)).toList();
        var draft=new RpglemaSourceVersionDO();draft.setProjectId(projectId);
        draft.setVersionName(newVersionNumber());
        draft.setBaseVersionId(head.getVersionId());draft.setBaseManifestDigest(baseDigest);
        draft.setVersionStatus("DRAFT");draft.setImportMode("MERGE");draft.setFileCount(previous.size());
        draft.setPreviewJson(JsonUtils.toJsonString(items));draft.setManifestJson(JsonUtils.toJsonString(previous));
        draft.setManifestDigest(digest(draft.getManifestJson().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        versions.insert(draft);return draft.getId();
    }

    public List<RpglemaSourceFileDO> publishedFiles(Long projectId, Long versionId, Long userId) {
        var version = get(projectId, versionId, userId);
        if (!"PUBLISHED".equals(version.getVersionStatus())) throw new IllegalStateException("请选择已发布源码版本");
        var complete = manifest(version);complete.forEach(this::verify);return complete;
    }

    private RpglemaSourceVersionDO require(Long projectId, Long id) {
        var version = versions.selectById(id);
        if (version == null || !projectId.equals(version.getProjectId())) throw exception(SOURCE_FILE_NOT_EXISTS);
        return version;
    }
    private void check(Long projectId, Long userId, boolean manage) {
        if (projects.selectById(projectId) == null) throw exception(PROJECT_NOT_EXISTS);
        if (manage ? !access.isProjectOwnerOrAdmin(projectId, userId) : !access.hasProjectAccess(projectId, userId))
            throw exception(PROJECT_ACCESS_DENIED);
    }
    private List<RpglemaSourceFileDO> manifest(RpglemaSourceVersionDO version) {
        try { return JsonUtils.getObjectMapper().readValue(version.getManifestJson(),
                JsonUtils.getObjectMapper().getTypeFactory().constructCollectionType(List.class, RpglemaSourceFileDO.class)); }
        catch (java.io.IOException e) { throw new IllegalStateException("版本清单不可读", e); }
    }
    private static List<RpglemaSourceVersionDiff.Entry> entries(List<RpglemaSourceFileDO> rows) {
        return rows.stream().map(f -> new RpglemaSourceVersionDiff.Entry(f.getRelativePath(), f.getChecksum())).toList();
    }
    private static String key(String path) { return path.replace('\\','/').toLowerCase(Locale.ROOT); }
    private static String fingerprint(List<RpglemaSourceFileDO> rows) {
        var values = rows.stream().sorted(Comparator.comparing(RpglemaSourceFileDO::getRelativePath))
                .map(f -> List.of(f.getRelativePath(), f.getChecksum(),
                        Objects.toString(f.getManualFileType(), f.getFileType()), Objects.toString(f.getEncoding(), "")))
                .toList();
        return digest(JsonUtils.toJsonString(values).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    private void verify(RpglemaSourceFileDO file) {
        try {
            var path = storage.resolveObjectKey(file.getStorageObjectKey());
            if (!Files.isRegularFile(path) || Files.size(path) != file.getFileSize()) throw new IllegalStateException("源码文件不可用");
            try (var input = Files.newInputStream(path)) {
                var hash = MessageDigest.getInstance("SHA-256");var buffer = new byte[8192];int count;
                while ((count = input.read(buffer)) >= 0) hash.update(buffer,0,count);
                if (!HexFormat.of().formatHex(hash.digest()).equals(file.getChecksum())) throw new IllegalStateException("源码校验值不符");
            }
        } catch (java.io.IOException | java.security.NoSuchAlgorithmException e) { throw new IllegalStateException("源码版本文件读取失败",e); }
    }
    private static String newVersionNumber() {
        return "V" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
    private static String digest(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
