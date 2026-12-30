package cn.fleet.app.rpglema.service.analysis;

import java.util.*;
import java.util.regex.*;

/** FILE-DECL-1: declaration capabilities, distinct from observed I/O operations. */
public final class RpglemaFileDeclarationAttributes {
    private RpglemaFileDeclarationAttributes() {}
    public static void enrich(List<RpglemaLightParseResult.FileDeclaration> declarations, String content) {
        String[] lines = content.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        int[] branches = new int[lines.length]; int depth = 0;
        for (int i = 0; i < lines.length; i++) {
            String directive = RpglemaSourceText.maskLiterals(RpglemaSourceText.uncomment(lines[i])).strip().toUpperCase(Locale.ROOT);
            if (directive.matches("^/ENDIF\\b.*")) depth = Math.max(0, depth - 1);
            branches[i] = depth;
            if (directive.matches("^/(IF|IFDEF|IFNDEF)\\b.*")) depth++;
        }
        for (var d : declarations) {
            if (d.getLine() < 1 || d.getLine() > lines.length) continue;
            String raw = lines[d.getLine() - 1];
            if (RpglemaSourceText.fixedPrefix(raw) && Character.toUpperCase(raw.charAt(5)) == 'F') {
                d.setDeclarationForm("F_SPEC"); d.setFileType(column(raw, 16)); d.setFileDesignation(column(raw, 17));
                d.setFileAddition("A".equals(column(raw, 19))); d.setKeyed("K".equals(column(raw, 33)));
                d.setDeclaredUsage(Set.of("I", "O", "U", "C").contains(d.getFileType()) ? List.of(d.getFileType()) : List.of());
                d.setUsageStatus(d.getDeclaredUsage().isEmpty() ? "UNKNOWN" : "EXPLICIT");
            } else {
                d.setDeclarationForm("DCL_F");
                StringBuilder statement = new StringBuilder(); boolean conditional = false, ended = false;
                for (int i = d.getLine() - 1; i < lines.length; i++) {
                    String body = RpglemaSourceText.body(lines[i], true).strip();
                    if (i > d.getLine() - 1 && body.matches("(?i)^DCL-F\\b.*")) break;
                    if (body.startsWith("/")) { conditional = true; continue; }
                    if (!statement.isEmpty()) statement.append(' ');
                    statement.append(RpglemaSourceText.maskLiterals(body));
                    int end = statement.indexOf(";");
                    if (end >= 0) { statement.setLength(end); ended = true; break; }
                    if (statement.length() > 100000) break;
                }
                String code = statement.toString().toUpperCase(Locale.ROOT);
                d.setKeyed(Pattern.compile("\\bKEYED\\b").matcher(code).find());
                Matcher usage = Pattern.compile("\\bUSAGE\\s*\\(([^)]*)\\)").matcher(code);
                if (usage.find()) {
                    var values = Arrays.stream(usage.group(1).split(":" )).map(String::strip).toList();
                    d.setDeclaredUsage(values); d.setUsageStatus(values.stream().allMatch(Set.of("*INPUT", "*OUTPUT", "*UPDATE", "*DELETE")::contains) ? "EXPLICIT" : "UNKNOWN");
                } else if (Pattern.compile("\\bLIKEFILE\\s*\\(").matcher(code).find()) {
                    d.setDeclaredUsage(List.of()); d.setUsageStatus("INHERITED_UNKNOWN");
                } else {
                    Matcher device = Pattern.compile("^\\s*DCL-F\\s+[^\\s;]+\\s+(DISK|PRINTER|WORKSTN|SEQ|SPECIAL)\\b").matcher(code);
                    String kind = device.find() ? device.group(1) : "DISK";
                    d.setDeclaredUsage("PRINTER".equals(kind) ? List.of("*OUTPUT") : "WORKSTN".equals(kind) ? List.of("*INPUT", "*OUTPUT") : List.of("*INPUT"));
                    d.setUsageStatus("DEFAULT");
                }
                if (conditional || !ended) d.setUsageStatus(conditional ? "CONDITIONAL" : "INCOMPLETE");
            }
            if (branches[d.getLine() - 1] > 0) d.setUsageStatus("CONDITIONAL");
        }
    }
    private static String column(String line, int index) { return index < line.length() ? line.substring(index, index + 1).strip().toUpperCase(Locale.ROOT) : ""; }
}
