package cn.fleet.app.rpglema.service.lineage;

import java.util.List;
import java.util.Set;

public record RpglemaLineageProjectionOutcome(Set<Long> partialSourceIds, int semanticSnapshotCount,
        int assignCount, int computeCount, int conditionCount, int paramCount, int outputCount,
        int fieldUseCount, int dataWriteCount, List<Diagnostic> diagnostics) {

    public int totalEvidenceCount() {
        return assignCount + computeCount + conditionCount + paramCount + outputCount
                + fieldUseCount + dataWriteCount;
    }

    public record Diagnostic(Long sourceFileId, String code) {}
}
