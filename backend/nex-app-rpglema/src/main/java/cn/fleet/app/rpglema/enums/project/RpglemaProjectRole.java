package cn.fleet.app.rpglema.enums.project;

import java.util.Set;

/** Roles scoped to one RPGLE-MA project. */
public final class RpglemaProjectRole {

    public static final String PROJECT_OWNER = "PROJECT_OWNER";
    public static final String VIEWER = "VIEWER";
    public static final Set<String> VALUES = Set.of(PROJECT_OWNER, VIEWER);

    private RpglemaProjectRole() {
    }

}
