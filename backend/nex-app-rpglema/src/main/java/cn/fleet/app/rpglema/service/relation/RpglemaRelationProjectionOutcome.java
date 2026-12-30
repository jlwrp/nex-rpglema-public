package cn.fleet.app.rpglema.service.relation;

import java.util.List;
import java.util.Set;

public record RpglemaRelationProjectionOutcome(Set<Long> partialSourceIds, int copyRelationCount,
        int callRelationCount, int fileAccessRelationCount, int dbFileRelationCount,
        List<Diagnostic> diagnostics) {
    public RpglemaRelationProjectionOutcome {
        partialSourceIds = Set.copyOf(partialSourceIds);
        diagnostics = List.copyOf(diagnostics);
    }
    public record Diagnostic(Long sourceFileId, String code) {}
}
