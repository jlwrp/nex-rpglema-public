package cn.fleet.app.rpglema.controller.admin.overview.vo;

import java.math.BigDecimal;

public record RpglemaProjectOverviewRespVO(Long projectId, Long taskId, String taskStatus,
        BigDecimal completenessScore, BigDecimal riskScore, long programCount, long dbFileCount,
        long callCount, long fileAccessCount, long ruleCount, long riskCount, long migrationCount,
        long testCount, long roadmapStageCount, long roadmapItemCount, long aiAttemptCount) {
}
