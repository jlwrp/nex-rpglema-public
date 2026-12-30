package cn.fleet.app.rpglema.service.source;

import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceVersionDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceVersionHeadDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceFileUpdateReqVO;
import cn.fleet.app.rpglema.storage.RpglemaSourceStorage;
import cn.fleet.framework.common.util.json.JsonUtils;
import org.junit.jupiter.api.io.TempDir;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceVersionHeadMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceVersionMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RpglemaSourceVersionServiceTest {
    private final RpglemaSourceVersionService service = new RpglemaSourceVersionService();
    private final RpglemaProjectMapper projects = mock(RpglemaProjectMapper.class);
    private final RpglemaProjectService access = mock(RpglemaProjectService.class);
    private final RpglemaSourceVersionMapper versions = mock(RpglemaSourceVersionMapper.class);
    private final RpglemaSourceVersionHeadMapper heads = mock(RpglemaSourceVersionHeadMapper.class);

    @BeforeEach void setup() {
        ReflectionTestUtils.setField(service,"projects",projects);
        ReflectionTestUtils.setField(service,"access",access);
        ReflectionTestUtils.setField(service,"versions",versions);
        ReflectionTestUtils.setField(service,"heads",heads);
        when(projects.selectById(1L)).thenReturn(new RpglemaProjectDO());
    }
    @Test void rejectsCrossProjectVersionBeforeReturningItsContents() {
        when(access.hasProjectAccess(1L,7L)).thenReturn(true);
        var other = new RpglemaSourceVersionDO();other.setProjectId(2L);
        when(versions.selectById(30L)).thenReturn(other);
        assertThrows(RuntimeException.class,()->service.get(1L,30L,7L));
    }
    @Test void stalePreviewCannotAdvanceCurrentVersion() {
        when(access.isProjectOwnerOrAdmin(1L,7L)).thenReturn(true);
        var draft = new RpglemaSourceVersionDO();draft.setProjectId(1L);draft.setBaseVersionId(10L);draft.setVersionStatus("DRAFT");
        var head = new RpglemaSourceVersionHeadDO();head.setVersionId(11L);
        when(versions.selectById(30L)).thenReturn(draft);when(heads.selectByProject(1L)).thenReturn(head);
        assertThrows(RuntimeException.class,()->service.publish(1L,30L,7L));
        verify(versions,never()).updateById(any(RpglemaSourceVersionDO.class));
        verify(heads,never()).updateById(any(RpglemaSourceVersionHeadDO.class));
    }
    @Test void readAndPublishRequireProjectMembershipAndManagement() {
        assertThrows(RuntimeException.class,()->service.list(1L,7L));
        assertThrows(RuntimeException.class,()->service.publish(1L,30L,7L));
        verifyNoInteractions(versions,heads);
    }
    @Test void correctingMetadataCreatesDraftWithoutChangingPublishedManifest(@TempDir java.nio.file.Path temp) throws Exception {
        when(access.isProjectOwnerOrAdmin(1L,7L)).thenReturn(true);
        var storage=mock(RpglemaSourceStorage.class);ReflectionTestUtils.setField(service,"storage",storage);
        var path=temp.resolve("source.rpgle");byte[] contents="**FREE\nRETURN;\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        java.nio.file.Files.write(path,contents);when(storage.resolveObjectKey("owned/source")).thenReturn(path);
        var file=new RpglemaSourceFileDO();file.setId(9L);file.setProjectId(1L);file.setRelativePath("cis/TEST.RPGLE");
        file.setStorageObjectKey("owned/source");file.setFileSize((long)contents.length);file.setFileType("RPGLE");file.setEncoding("UTF-8");
        file.setChecksum(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(contents)));
        var current=new RpglemaSourceVersionDO();current.setProjectId(1L);current.setVersionStatus("PUBLISHED");
        String original=JsonUtils.toJsonString(java.util.List.of(file));current.setManifestJson(original);
        var head=new RpglemaSourceVersionHeadDO();head.setVersionId(21L);
        when(heads.selectByProject(1L)).thenReturn(head);when(versions.selectById(21L)).thenReturn(current);
        var request=new RpglemaSourceFileUpdateReqVO();request.setManualFileType("RPGLE");request.setEncoding("UTF-8");request.setDescription("校正说明");
        service.prepareMetadata(1L,9L,request,7L);
        var captured=org.mockito.ArgumentCaptor.forClass(RpglemaSourceVersionDO.class);
        verify(versions).insert(captured.capture());
        assertEquals("DRAFT",captured.getValue().getVersionStatus());assertEquals(21L,captured.getValue().getBaseVersionId());
        assertTrue(captured.getValue().getVersionName().matches("V\\d{14}-[0-9a-f]{8}"));
        assertTrue(captured.getValue().getPreviewJson().contains("MODIFIED"));
        assertTrue(captured.getValue().getManifestJson().contains("校正说明"));assertEquals(original,current.getManifestJson());
        verify(versions,never()).updateById(any(RpglemaSourceVersionDO.class));
    }
}
