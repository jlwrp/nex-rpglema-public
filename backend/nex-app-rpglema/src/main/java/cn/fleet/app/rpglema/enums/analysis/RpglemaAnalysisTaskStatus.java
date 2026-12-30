package cn.fleet.app.rpglema.enums.analysis;

import java.util.Set;

public final class RpglemaAnalysisTaskStatus {

    public static final String PENDING = "PENDING";
    public static final String RUNNING = "RUNNING";
    public static final String SUCCESS = "SUCCESS";
    public static final String PARTIAL = "PARTIAL";
    public static final String FAILED = "FAILED";
    public static final Set<String> ACTIVE = Set.of(PENDING, RUNNING);

    private RpglemaAnalysisTaskStatus() {
    }
}
