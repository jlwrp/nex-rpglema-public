package cn.fleet.app.rpglema.enums.source;

import java.util.Set;

public final class RpglemaSourceFileType {

    public static final String RPGLE = "RPGLE";
    public static final String SQLRPGLE = "SQLRPGLE";
    public static final String COPY = "COPY";
    public static final String DDS_PF = "DDS_PF";
    public static final String DDS_LF = "DDS_LF";
    public static final String DDS_DSPF = "DDS_DSPF";
    public static final String DDS_PRTF = "DDS_PRTF";
    public static final String CL = "CL";
    public static final String C = "C";
    public static final String C_HEADER = "C_HEADER";
    public static final String BND = "BND";
    public static final String OTHER = "OTHER";
    public static final Set<String> VALUES = Set.of(RPGLE, SQLRPGLE, COPY, DDS_PF, DDS_LF,
            DDS_DSPF, DDS_PRTF, CL, C, C_HEADER, BND, OTHER);

    private RpglemaSourceFileType() {
    }

}
