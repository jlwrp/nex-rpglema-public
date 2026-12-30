package cn.fleet.app.rpglema.service.analysis;

/** Column-aware source text. Literal masks preserve offsets; comments cannot supply facts. */
public final class RpglemaSourceText {
    private RpglemaSourceText() {}

    public static String uncomment(String text) {
        char quote = 0;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                out.append(c);
                if (c == quote) {
                    if (i + 1 < text.length() && text.charAt(i + 1) == quote) out.append(text.charAt(++i));
                    else quote = 0;
                }
            } else if (c == '\'' || c == '"') { quote = c; out.append(c); }
            else if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '/') break;
            else out.append(c);
        }
        return out.toString();
    }

    public static String maskLiterals(String text) {
        char quote = 0;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                out.append(' ');
                if (c == quote) {
                    if (i + 1 < text.length() && text.charAt(i + 1) == quote) { out.append(' '); i++; }
                    else quote = 0;
                }
            } else if (c == '\'' || c == '"') { quote = c; out.append(' '); }
            else out.append(c);
        }
        return out.toString();
    }

    public static boolean fixedPrefix(String line) {
        if (line.length() <= 5) return false;
        String prefix = line.substring(0, 5);
        boolean standard = prefix.matches("(?:[ 0-9]{5}|[ A-Za-z0-9.]{4}[+-])");
        boolean fixedFile = line.length() >= 39 && Character.toUpperCase(line.charAt(5)) == 'F'
                && line.substring(6, 16).trim().matches("[\\w#$@]{1,10}")
                && "IUOC".indexOf(Character.toUpperCase(line.charAt(16))) >= 0
                && line.substring(35).toUpperCase(java.util.Locale.ROOT)
                        .matches("(?:DISK|WORKSTN|PRINTER|SPECIAL)(?:\\s.*|$)");
        boolean annotated = prefix.matches("[ A-Za-z0-9]{5}") && line.length() > 6
                && (line.charAt(6) == ' ' || prefix.matches(".*[0-9].*") || fixedFile);
        return (standard || annotated) && ("CHPDFAIO*".indexOf(Character.toUpperCase(line.charAt(5))) >= 0
                || line.length() > 6 && line.charAt(6) == '*');
    }

    public static int lineCount(String[] lines) {
        return lines.length - (lines.length > 0 && lines[lines.length - 1].isEmpty() ? 1 : 0);
    }

    public static String body(String line, boolean free) {
        if (!free && fixedPrefix(line)) {
            if (line.charAt(5) == '*' || line.length() > 6 && line.charAt(6) == '*') return "";
            char spec = Character.toUpperCase(line.charAt(5));
            if ("CHPDFAIO".indexOf(spec) >= 0) {
                // Fixed C code ends at column 80; later export/revision annotations are not operands.
                int end = spec == 'C' ? Math.min(80, line.length()) : line.length();
                return uncomment(line.substring(6, end));
            }
        }
        String trim = line.trim();
        if (trim.startsWith("*") && !trim.toUpperCase(java.util.Locale.ROOT).startsWith("*INLR")) return "";
        return uncomment(line);
    }
}
