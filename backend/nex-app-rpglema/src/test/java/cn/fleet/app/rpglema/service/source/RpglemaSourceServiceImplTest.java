package cn.fleet.app.rpglema.service.source;

import cn.fleet.app.rpglema.config.RpglemaStorageProperties;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaUploadBatchDO;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceFileMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaUploadBatchMapper;
import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.app.rpglema.storage.RpglemaSourceStorage;
import cn.fleet.framework.common.exception.ServiceException;
import cn.fleet.framework.tenant.core.context.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RpglemaSourceServiceImplTest {

    @TempDir
    private Path tempDir;
    @Mock
    private RpglemaProjectService projectService;
    @Mock
    private RpglemaProjectMapper projectMapper;
    @Mock
    private RpglemaUploadBatchMapper uploadBatchMapper;
    @Mock
    private RpglemaSourceFileMapper sourceFileMapper;

    private RpglemaStorageProperties properties;
    private RpglemaSourceStorage storage;
    private RpglemaSourceServiceImpl service;
    private RpglemaSourceFileDO persistedSource;

    @BeforeEach
    void setUp() {
        properties = new RpglemaStorageProperties();
        properties.setRootPath(tempDir.resolve("storage").toString());
        storage = new RpglemaSourceStorage(properties);
        service = new RpglemaSourceServiceImpl();
        ReflectionTestUtils.setField(service, "storageProperties", properties);
        ReflectionTestUtils.setField(service, "storage", storage);
        ReflectionTestUtils.setField(service, "projectService", projectService);
        ReflectionTestUtils.setField(service, "projectMapper", projectMapper);
        ReflectionTestUtils.setField(service, "uploadBatchMapper", uploadBatchMapper);
        ReflectionTestUtils.setField(service, "sourceFileMapper", sourceFileMapper);
        TenantContextHolder.setTenantId(7L);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void uploadsZipIntoRelativeTenantObjectAndBrowsesBoundedContent() throws Exception {
        stubWritableProject();
        stubPersistence();
        when(projectService.hasProjectAccess(9L, 20L)).thenReturn(true);
        byte[] archive = zip("QRPGLESRC/DEMO.RPGLE", "**free\n// comment\nreturn;\n");
        MockMultipartFile file = new MockMultipartFile("file", "demo.zip", "application/zip", archive);

        RpglemaUploadBatchDO batch = service.uploadZip(9L, file, 20L);

        assertEquals(31L, batch.getId());
        assertEquals(1, batch.getFileCount());
        assertFalse(Path.of(batch.getOriginalObjectKey()).isAbsolute());
        assertTrue(batch.getOriginalObjectKey().startsWith("tenants/7/projects/9/uploads/"));
        assertNotNull(persistedSource);
        assertEquals(RpglemaSourceFileType.RPGLE, persistedSource.getFileType());
        assertEquals("QRPGLESRC/DEMO.RPGLE", persistedSource.getRelativePath());
        assertEquals(3, persistedSource.getLineCount());
        assertFalse(Path.of(persistedSource.getStorageObjectKey()).isAbsolute());
        when(sourceFileMapper.selectById(41L)).thenReturn(persistedSource);

        var content = service.getSourceContent(9L, 41L, 2, 3, 20L);

        assertEquals(List.of(2, 3), content.getLines().stream().map(line -> line.getLineNo()).toList());
        assertEquals("// comment", content.getLines().get(0).getContent());
        var verified = service.getVerifiedSourceContent(9L, 41L, persistedSource.getChecksum(), 2, 3, 20L);
        assertEquals(List.of(2, 3), verified.getLines().stream().map(line -> line.getLineNo()).toList());
        assertServiceError(() -> service.getVerifiedSourceContent(9L, 41L, "old-checksum", 1, 3, 20L), SOURCE_ANALYSIS_VERSION_CHANGED.getCode());
        assertServiceError(() -> service.getVerifiedSourceContent(9L, 41L, persistedSource.getChecksum(), 1, 2001, 20L), SOURCE_VIEW_RANGE_INVALID.getCode());
        Files.writeString(storage.resolveObjectKey(persistedSource.getStorageObjectKey()), "changed bytes");
        assertServiceError(() -> service.getVerifiedSourceContent(9L, 41L, persistedSource.getChecksum(), 1, 3, 20L), SOURCE_ANALYSIS_VERSION_CHANGED.getCode());
    }

    @Test
    void rejectsTraversalZipAndCleansAllStagedFiles() throws Exception {
        stubWritableProject();
        MockMultipartFile file = new MockMultipartFile("file", "bad.zip", "application/zip",
                zip("../outside.RPGLE", "return;"));

        assertServiceError(() -> service.uploadZip(9L, file, 20L), SOURCE_UPLOAD_INVALID_PATH.getCode());

        assertEquals(0, regularFileCount(tempDir.resolve("storage")));
        verify(uploadBatchMapper, never()).insert(any(RpglemaUploadBatchDO.class));
    }

    @Test
    void rejectsExpandedSizeAndCaseInsensitiveDuplicateDirectoryPaths() throws Exception {
        stubWritableProject();
        properties.setMaxTotalBytes(4);
        MockMultipartFile archive = new MockMultipartFile("file", "large.zip", "application/zip",
                zip("DEMO.RPGLE", "12345"));
        assertServiceError(() -> service.uploadZip(9L, archive, 20L), SOURCE_EXPANDED_SIZE_EXCEEDED.getCode());

        properties.setMaxTotalBytes(100);
        MockMultipartFile first = new MockMultipartFile("files", "A.RPGLE", "text/plain", "a".getBytes());
        MockMultipartFile second = new MockMultipartFile("files", "a.rpgle", "text/plain", "b".getBytes());
        assertServiceError(() -> service.uploadDirectory(9L, new MockMultipartFile[]{first, second},
                new String[]{"QRPGLESRC/A.RPGLE", "qrpglesrc/a.rpgle"}, 20L),
                SOURCE_UPLOAD_DUPLICATE_PATH.getCode());
        assertEquals(0, regularFileCount(tempDir.resolve("storage")));
    }

    @Test
    void viewerCannotUploadAndLargeViewRangeIsRejected() {
        RpglemaProjectDO project = new RpglemaProjectDO();
        project.setId(9L);
        project.setDefaultEncoding("UTF-8");
        when(projectMapper.selectById(9L)).thenReturn(project);
        when(projectService.isProjectOwnerOrAdmin(9L, 30L)).thenReturn(false);
        MockMultipartFile file = new MockMultipartFile("file", "demo.zip", "application/zip", new byte[]{1});
        assertServiceError(() -> service.uploadZip(9L, file, 30L), PROJECT_ACCESS_DENIED.getCode());

        RpglemaSourceFileDO source = new RpglemaSourceFileDO();
        source.setId(41L);
        source.setProjectId(9L);
        source.setFileSize(1L);
        source.setEncoding("UTF-8");
        when(sourceFileMapper.selectById(41L)).thenReturn(source);
        when(projectService.hasProjectAccess(9L, 20L)).thenReturn(true);
        assertServiceError(() -> service.getSourceContent(9L, 41L, 1, 2001, 20L),
                SOURCE_VIEW_RANGE_INVALID.getCode());
    }

    @Test
    void pathAndFilenameNormalizationRejectAbsoluteAndTraversalInputs() {
        assertEquals("QCLSRC/START.CLLE",
                RpglemaSourceServiceImpl.normalizeRelativePath("QRPGLESRC/../QCLSRC/START.CLLE"));
        assertServiceError(() -> RpglemaSourceServiceImpl.normalizeRelativePath("../outside"),
                SOURCE_UPLOAD_INVALID_PATH.getCode());
        assertServiceError(() -> RpglemaSourceServiceImpl.normalizeRelativePath("C:\\outside.RPGLE"),
                SOURCE_UPLOAD_INVALID_PATH.getCode());
        assertServiceError(() -> RpglemaSourceServiceImpl.normalizeUploadFilename("../demo.zip"),
                SOURCE_UPLOAD_INVALID_PATH.getCode());
    }

    private byte[] zip(String path, String content) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry(path));
            zip.write(content.getBytes());
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    private void stubWritableProject() {
        RpglemaProjectDO project = new RpglemaProjectDO();
        project.setId(9L);
        project.setDefaultEncoding("UTF-8");
        when(projectMapper.selectById(9L)).thenReturn(project);
        when(projectService.isProjectOwnerOrAdmin(9L, 20L)).thenReturn(true);
    }

    private void stubPersistence() {
        doAnswer(invocation -> {
            ((RpglemaUploadBatchDO) invocation.getArgument(0)).setId(31L);
            return 1;
        }).when(uploadBatchMapper).insert(any(RpglemaUploadBatchDO.class));
        doAnswer(invocation -> {
            persistedSource = invocation.getArgument(0);
            persistedSource.setId(41L);
            return 1;
        }).when(sourceFileMapper).insert(any(RpglemaSourceFileDO.class));
    }

    private long regularFileCount(Path root) throws Exception {
        if (!Files.exists(root)) return 0;
        try (var paths = Files.walk(root)) {
            return paths.filter(Files::isRegularFile).count();
        }
    }

    private void assertServiceError(Runnable action, int expectedCode) {
        ServiceException error = assertThrows(ServiceException.class, action::run);
        assertEquals(expectedCode, error.getCode());
    }

    @Test void detectsBinderFilesWithoutRequiringManualMetadataChanges() {
        assertEquals("BND",RpglemaSourceServiceImpl.detectNonDatabaseDdsType("src/interface.bnd"));
        assertEquals("BND",RpglemaSourceServiceImpl.detectNonDatabaseDdsType("src/interface.bnd.txt"));
    }

}
