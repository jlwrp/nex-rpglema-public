package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.dal.mysql.source.RpglemaSourceVersionMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/** Only input display metadata is returned; source manifests and contents are never loaded. */
@Service
public class RpglemaTaskInputService {
    @Resource private RpglemaProjectService projectService;
    @Resource private RpglemaSourceVersionMapper versionMapper;

    public record Input(Long versionId, String versionName, String type) {}

    public Map<Long, Input> describe(Long projectId, Collection<Long> batchIds, Long userId) {
        projectService.getProject(projectId, userId);
        Map<Long, Input> result = new HashMap<>();
        if (batchIds.isEmpty()) return result;
        for (var version : versionMapper.selectPublishedInputs(projectId, batchIds)) {
            if (!projectId.equals(version.getProjectId()) || !batchIds.contains(version.getAnalysisBatchId())) continue;
            Long batchId = version.getAnalysisBatchId();
            if (result.containsKey(batchId)) result.put(batchId, new Input(null, null, "UNKNOWN"));
            else result.put(batchId, new Input(version.getId(), version.getVersionName(), "SOURCE_VERSION"));
        }
        return result;
    }
}
