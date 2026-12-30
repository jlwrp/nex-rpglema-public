package cn.fleet.app.rpglema.service.source;

import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceImportJobDO;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceImportJobMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RpglemaSourceImportJobServiceTest {
    @Test void unfinishedImportAfterRestartIsUnknownAndNeverAutoRetried() {
        var service=new RpglemaSourceImportJobService();var jobs=mock(RpglemaSourceImportJobMapper.class);
        var projects=mock(RpglemaProjectMapper.class);var access=mock(RpglemaProjectService.class);
        ReflectionTestUtils.setField(service,"jobs",jobs);ReflectionTestUtils.setField(service,"projects",projects);
        ReflectionTestUtils.setField(service,"access",access);
        when(projects.selectById(1L)).thenReturn(new RpglemaProjectDO());when(access.hasProjectAccess(1L,7L)).thenReturn(true);
        var job=new RpglemaSourceImportJobDO();job.setId(9L);job.setProjectId(1L);job.setJobStatus("PROCESSING");
        when(jobs.selectByProject(1L)).thenReturn(List.of(job));
        assertEquals("UNKNOWN",service.list(1L,7L).getFirst().getJobStatus());
        verify(jobs,never()).updateById(any(RpglemaSourceImportJobDO.class));
    }
}
