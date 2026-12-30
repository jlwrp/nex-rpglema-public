package cn.fleet.app.rpglema.service.analysis;

import java.util.Locale;

/** One source-name/scope rule shared by COPY closure and relation projection. */
public final class RpglemaCopyResolver {
    private RpglemaCopyResolver() {}
    /** QRPGLESRC is this project's confirmed default COPY source; explicit qualifiers always win. */
    public static <T> java.util.List<T> select(RpglemaLightParseResult.Reference reference,
            java.util.List<T> candidates, java.util.function.Function<T, RpglemaLightParseResult> facts,
            String ownerVersion) {
        var matching = candidates.stream().filter(c -> matches(reference, facts.apply(c))).toList();
        String qualified = java.util.Objects.toString(reference.getQualifiedName(), reference.getName());
        if (!java.util.Set.of("LIGHT-11", "LIGHT-12").contains(java.util.Objects.toString(ownerVersion, "")) || qualified.contains("/") || qualified.contains(",")) return matching;
        var preferred = matching.stream().filter(c -> {
            var parsed = facts.apply(c);
            String path = java.util.Objects.toString(parsed.getSourceRelativePath(), "").replace('\\', '/').toUpperCase(Locale.ROOT);
            return path.matches("(?:.*/)?QRPGLESRC/[^/]+")
                    || "QRPGLESRC".equalsIgnoreCase(parsed.getSourceModule());
        }).toList();
        return preferred.isEmpty() ? matching : preferred;
    }
    public static boolean matches(RpglemaLightParseResult.Reference reference, RpglemaLightParseResult candidate) {
        if (!java.util.Set.of("RPGLE","SQLRPGLE","COPY").contains(candidate.getObjectType())) return false;
        if (!reference.getName().equals(candidate.getObjectName())) return false;
        String q = reference.getQualifiedName().replace(',', '/').toUpperCase(Locale.ROOT);
        if (q.contains("/")) {
            String path = candidate.getSourceRelativePath();
            String module = candidate.getSourceModule();
            boolean pathMatches = path != null && (path.replace('\\', '/').toUpperCase(Locale.ROOT)
                    .replaceFirst("\\.[^/]+$", "").endsWith("/" + q)
                    || path.replace('\\', '/').toUpperCase(Locale.ROOT).replaceFirst("\\.[^/]+$", "").equals(q));
            boolean moduleMatches = module != null && (module.replace('\\', '/').toUpperCase(Locale.ROOT)
                    + "/" + candidate.getObjectName()).equals(q);
            if (!pathMatches && !moduleMatches) return false;
        }
        if (reference.getIncludeSpec() == null || "FREE".equals(reference.getIncludeSpec()))
            return q.contains("/") || "COPY_MEMBER".equals(candidate.getSourceRole())
                    || "COPY".equals(candidate.getObjectType()) || "FRAGMENT".equals(candidate.getModelRole())
                    || candidate.getModelEvidence()!=null && candidate.getModelEvidence().startsWith("COPY_CLOSURE_");
        return switch (reference.getIncludeSpec()) {
            case "D" -> "DECLARATIONS".equals(candidate.getCopyContentKind()) || "HEADER".equals(candidate.getCopyContentKind());
            case "C" -> "CODE".equals(candidate.getCopyContentKind()) || "PROCEDURES".equals(candidate.getCopyContentKind())
                    || "HEADER".equals(candidate.getCopyContentKind());
            case "H" -> "HEADER".equals(candidate.getCopyContentKind());
            default -> false;
        };
    }
}
