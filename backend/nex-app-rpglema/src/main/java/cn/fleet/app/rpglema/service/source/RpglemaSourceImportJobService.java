package cn.fleet.app.rpglema.service.source;
import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceImportJobDO;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceImportJobMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.*;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

/** Durable user-visible intent. In-flight state lost on restart is shown as unknown, never retried automatically. */
@Service
public class RpglemaSourceImportJobService {
    @Resource private RpglemaSourceImportJobMapper jobs;
    @Resource private RpglemaProjectMapper projects;
    @Resource private RpglemaProjectService access;
    private final Set<Long> active = ConcurrentHashMap.newKeySet();
    @Transactional(rollbackFor=Exception.class)
    public Long create(Long projectId,String name,RpglemaSourceVersionDiff.Mode mode,Long userId) {
        check(projectId,userId,true);
        if(mode==null) throw new IllegalArgumentException("请选择导入用途");
        var job=new RpglemaSourceImportJobDO();job.setProjectId(projectId);job.setVersionName("导入 " + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        job.setImportMode(mode.name());job.setJobStatus("WAITING");jobs.insert(job);return job.getId();
    }
    public List<RpglemaSourceImportJobDO> list(Long projectId,Long userId) {
        check(projectId,userId,false);var rows=jobs.selectByProject(projectId);
        rows.forEach(j->{if("PROCESSING".equals(j.getJobStatus())&&!active.contains(j.getId()))j.setJobStatus("UNKNOWN");});
        return rows;
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,rollbackFor=Exception.class)
    public void begin(Long projectId,Long id,String name,RpglemaSourceVersionDiff.Mode mode,Long userId) {
        check(projectId,userId,true);projects.selectByIdForUpdate(projectId);var job=require(projectId,id);
        if(!"WAITING".equals(job.getJobStatus()) || !job.getImportMode().equals(mode.name()))
            throw exception(SOURCE_IMPORT_JOB_INVALID);
        job.setJobStatus("PROCESSING");jobs.updateById(job);active.add(id);
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW,rollbackFor=Exception.class)
    public void finish(Long projectId,Long id,Long versionId,boolean success,Long userId) {
        check(projectId,userId,true);var job=require(projectId,id);
        if(!"PROCESSING".equals(job.getJobStatus()))throw new IllegalStateException("导入记录状态已变化");
        job.setJobStatus(success?"SUCCESS":"FAILED");job.setVersionId(versionId);jobs.updateById(job);active.remove(id);
    }
    private RpglemaSourceImportJobDO require(Long projectId,Long id) {
        var job=jobs.selectById(id);if(job==null || !projectId.equals(job.getProjectId()))throw exception(SOURCE_FILE_NOT_EXISTS);return job;
    }
    private void check(Long projectId,Long userId,boolean manage) {
        if(projects.selectById(projectId)==null)throw exception(PROJECT_NOT_EXISTS);
        if(manage?!access.isProjectOwnerOrAdmin(projectId,userId):!access.hasProjectAccess(projectId,userId))throw exception(PROJECT_ACCESS_DENIED);
    }
}
