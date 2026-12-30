package cn.fleet.app.rpglema.service.overview;

import cn.fleet.app.rpglema.controller.admin.overview.vo.RpglemaProjectOverviewRespVO;
import cn.fleet.app.rpglema.controller.admin.overview.vo.RpglemaWorkbenchOverviewRespVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.project.RpglemaProjectDO;
import cn.fleet.app.rpglema.dal.mysql.ai.RpglemaAiGenerationRecordMapper;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProgramModelMapper;
import cn.fleet.app.rpglema.dal.mysql.planning.*;
import cn.fleet.app.rpglema.dal.mysql.project.RpglemaProjectMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.RpglemaCallRelationMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.RpglemaFileAccessRelationMapper;
import cn.fleet.app.rpglema.dal.mysql.risk.RpglemaRiskCandidateMapper;
import cn.fleet.app.rpglema.dal.mysql.rule.RpglemaBusinessRuleCandidateMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.*;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.ANALYSIS_TASK_NOT_EXISTS;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
public class RpglemaOverviewService {
    @Resource private RpglemaProjectService projectService; @Resource private RpglemaProjectMapper projectMapper;
    @Resource private RpglemaAnalysisTaskMapper taskMapper; @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper; @Resource private RpglemaCallRelationMapper callMapper;
    @Resource private RpglemaFileAccessRelationMapper accessMapper; @Resource private RpglemaBusinessRuleCandidateMapper ruleMapper;
    @Resource private RpglemaRiskCandidateMapper riskMapper; @Resource private RpglemaMigrationSuggestionMapper migrationMapper;
    @Resource private RpglemaTestSuggestionMapper testMapper; @Resource private RpglemaRoadmapStageMapper stageMapper;
    @Resource private RpglemaRoadmapItemMapper itemMapper; @Resource private RpglemaAiGenerationRecordMapper aiMapper;

    public RpglemaProjectOverviewRespVO project(Long projectId, Long taskId, Long userId) {
        RpglemaProjectDO project = projectService.getProject(projectId, userId);
        RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        if (task == null || !projectId.equals(task.getProjectId())) throw exception(ANALYSIS_TASK_NOT_EXISTS);
        return new RpglemaProjectOverviewRespVO(projectId, taskId, task.getTaskStatus(), task.getCompletenessScore(),
                project.getRiskScore(), programMapper.selectCountByTaskId(taskId), dbFileMapper.selectCountByTaskId(taskId),
                callMapper.selectListByTaskId(taskId).size(), accessMapper.selectListByTaskId(taskId).size(),
                ruleMapper.selectListByTaskId(taskId).size(), riskMapper.selectListByTaskId(taskId).size(),
                migrationMapper.selectListByTaskId(taskId).size(), testMapper.selectListByTaskId(taskId).size(),
                stageMapper.selectListByTaskId(taskId).size(), itemMapper.selectListByTaskId(taskId).size(),
                aiMapper.selectListByTaskId(taskId).size());
    }

    public RpglemaWorkbenchOverviewRespVO workbench(Long userId) {
        Collection<Long> ids = projectService.getAccessibleProjectIds(userId);
        if (ids.isEmpty()) return new RpglemaWorkbenchOverviewRespVO(0, 0, 0, 0, List.of());
        List<RpglemaProjectDO> projects = projectMapper.selectBatchIds(ids).stream()
                .sorted(Comparator.comparing(RpglemaProjectDO::getId).reversed()).toList();
        long analyzing = projects.stream().filter(i -> "ANALYZING".equals(i.getProjectStatus())).count();
        long failed = projects.stream().filter(i -> "FAILED".equals(i.getProjectStatus())).count();
        long ready = projects.stream().filter(i -> Set.of("ANALYZED", "PARTIAL").contains(i.getProjectStatus())).count();
        List<RpglemaWorkbenchOverviewRespVO.Project> recent = projects.stream().limit(5).map(i ->
                new RpglemaWorkbenchOverviewRespVO.Project(i.getId(), i.getProjectCode(), i.getProjectName(),
                        i.getProjectStatus(), i.getLatestTaskId(), i.getLatestAnalysisTime(),
                        i.getCompletenessScore(), i.getRiskScore())).toList();
        return new RpglemaWorkbenchOverviewRespVO(projects.size(), analyzing, failed, ready, recent);
    }
}
