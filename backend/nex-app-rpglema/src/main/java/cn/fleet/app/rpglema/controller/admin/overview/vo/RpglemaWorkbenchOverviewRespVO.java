package cn.fleet.app.rpglema.controller.admin.overview.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record RpglemaWorkbenchOverviewRespVO(long projectCount, long analyzingProjectCount,
        long failedProjectCount, long readyProjectCount, List<Project> recentProjects) {
    public record Project(Long id, String projectCode, String projectName, String projectStatus,
                          Long latestTaskId, LocalDateTime latestAnalysisTime,
                          BigDecimal completenessScore, BigDecimal riskScore) {}
}
