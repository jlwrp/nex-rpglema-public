package cn.fleet.app.rpglema.enums.project;

/** Persisted project states frozen by the migration baseline. */
public final class RpglemaProjectStatus {

    public static final String CREATED = "CREATED";
    public static final String UPLOADED = "UPLOADED";
    public static final String ANALYZING = "ANALYZING";
    public static final String ANALYZED = "ANALYZED";
    public static final String PARTIAL = "PARTIAL";
    public static final String FAILED = "FAILED";
    public static final String ARCHIVED = "ARCHIVED";

    private RpglemaProjectStatus() {
    }

}
