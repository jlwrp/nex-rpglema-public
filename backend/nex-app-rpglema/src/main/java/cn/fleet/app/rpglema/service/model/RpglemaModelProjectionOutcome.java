package cn.fleet.app.rpglema.service.model;

import java.util.List;
import java.util.Set;

public record RpglemaModelProjectionOutcome(Set<Long> partialSourceIds, int programCount, int procedureCount,
                                             int dbFileCount, int dbFieldCount,
                                             List<Diagnostic> diagnostics) {
    public RpglemaModelProjectionOutcome {
        partialSourceIds = Set.copyOf(partialSourceIds);
        diagnostics = List.copyOf(diagnostics);
    }
    public int partialSourceCount() { return partialSourceIds.size(); }
    public record Diagnostic(Long sourceFileId, String code) {}
}
