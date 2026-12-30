package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;

/** Adapted from RaSourceAnalysisRoleClassifier/collectProgramRoleEvidence at rpgle-ma@5a91d03. */
public final class RpglemaSourceRoleClassifier {
    private RpglemaSourceRoleClassifier() {}

    public static void classify(RpglemaLightParseResult result, boolean noMain, String main,
                                boolean inlr, boolean returned, boolean declarationsOnly, boolean unclosed) {
        result.setSourceRole("UNKNOWN");
        result.setModelRole(RpglemaLightParseResult.MODEL_ROLE_FRAGMENT);
        result.setModelEvidence("NO_PROGRAM_COMPLETION");
        if (RpglemaSourceFileType.COPY.equals(result.getObjectType())) {
            result.setSourceRole("COPY_MEMBER");
            result.setModelRole(RpglemaLightParseResult.MODEL_ROLE_OTHER);
            result.setModelEvidence("EXPLICIT_COPY_TYPE"); return;
        }
        if (unclosed) { result.diagnostic("PROCEDURE_UNCLOSED", result.getLineCount()); return; }
        if (noMain && main != null) { result.diagnostic("PROGRAM_ROLE_CONFLICT", 1); return; }
        if (main != null) {
            boolean found = result.getProcedures().stream().anyMatch(p -> main.equals(p.getName())
                    && p.getEndLine() > p.getStartLine());
            if (!found) { result.diagnostic("MAIN_TARGET_MISSING", 1); return; }
            result.setModelRole(RpglemaLightParseResult.MODEL_ROLE_PROGRAM);
            result.setModelEvidence("MAIN_PROCEDURE");
        } else if (noMain) {
            if (result.getProcedures().isEmpty()) { result.diagnostic("NOMAIN_WITHOUT_PROCEDURE", 1); return; }
            result.setModelRole(RpglemaLightParseResult.MODEL_ROLE_MODULE);
            result.setModelEvidence("NOMAIN_PROCEDURE");
        } else if (inlr || returned) {
            result.setModelRole(RpglemaLightParseResult.MODEL_ROLE_PROGRAM);
            result.setModelEvidence(inlr ? "INLR_COMPLETION" : "RETURN_COMPLETION");
        } else if (declarationsOnly && result.getProcedures().isEmpty()) {
            result.setSourceRole("COPY_MEMBER"); return;
        } else return;
        result.setSourceRole("CODE");
    }
}
