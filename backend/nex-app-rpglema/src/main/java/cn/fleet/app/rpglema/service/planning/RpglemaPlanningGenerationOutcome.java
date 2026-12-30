package cn.fleet.app.rpglema.service.planning;

public record RpglemaPlanningGenerationOutcome(int migrationCount, int testCount,
                                                int roadmapStageCount, int roadmapItemCount) {
}
