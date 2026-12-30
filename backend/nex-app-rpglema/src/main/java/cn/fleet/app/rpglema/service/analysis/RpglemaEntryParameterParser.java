package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.service.analysis.RpglemaEntryParameterFacts.*;
import java.util.*;
import java.util.regex.*;

/** ENTRY-1: declarations only. Does not infer parameter direction or execute compiler directives. */
public final class RpglemaEntryParameterParser {
    private static final String NAME = "[A-Za-z_#$@][\\w#$@]*";
    private static final Pattern TYPE = Pattern.compile("(?i)\\b(CHAR|VARCHAR|UCS2|VARUCS2|GRAPH|VARGRAPH|PACKED|ZONED|INT|UNS|FLOAT|IND|POINTER|DATE|TIME|TIMESTAMP)\\b(?:\\s*\\(([^)]*)\\))?");
    private RpglemaEntryParameterParser() {}
    public static RpglemaEntryParameterFacts parse(String type, String text, int max) {
        Parser p = new Parser(max);
        if (Set.of("RPGLE", "SQLRPGLE", "COPY").contains(type)) p.rpg(text);
        else if ("CL".equals(type)) p.cl(text);
        else p.out.setStatus("UNSUPPORTED");
        if (p.out.factCount() > max) throw new RpglemaLightSourceParser.FactLimitExceededException();
        return p.out;
    }
    private static final class Parser {
        final RpglemaEntryParameterFacts out = new RpglemaEntryParameterFacts();
        final Deque<Definition> structures = new ArrayDeque<>();
        final int max;
        int count, entries, conditional;
        String scope = "GLOBAL", main, mode;
        boolean noMain, entryPlist;
        Definition last;
        Parser(int max) { this.max = max; }
        void budget() { if (++count > max) throw new RpglemaLightSourceParser.FactLimitExceededException(); }
        void rpg(String text) {
            String[] lines = text.replace("\r\n", "\n").replace('\r','\n').split("\n", -1);
            for (String raw : lines) {
                String code = RpglemaSourceText.maskLiterals(RpglemaSourceText.body(raw, false)).strip();
                if (code.matches("(?i)^CTL-OPT\\b.*") || RpglemaSourceText.fixedPrefix(raw) && Character.toUpperCase(raw.charAt(5)) == 'H') {
                    Matcher m = Pattern.compile("(?i)\\bMAIN\\s*\\(\\s*(" + NAME + ")\\s*\\)").matcher(code);
                    if (m.find()) main = upper(m.group(1));
                    noMain |= code.matches("(?is).*\\bNOMAIN\\b.*");
                }
            }
            boolean fullyFree = lines.length > 0 && lines[0].strip().equalsIgnoreCase("**FREE"), free = fullyFree;
            StringBuilder statement = new StringBuilder(); int start = 0;
            for (int i = 0; i < lines.length; i++) {
                String raw = lines[i]; int line = i + 1;
                String body = RpglemaSourceText.body(raw, free).strip(), mask = RpglemaSourceText.maskLiterals(body);
                if (mask.matches("(?i)^/(IF|IFDEF|IFNDEF)\\b.*")) { conditional++; continue; }
                if (mask.matches("(?i)^/ENDIF\\b.*")) { conditional = Math.max(0, conditional - 1); continue; }
                if (body.equalsIgnoreCase("/FREE")) { free = true; continue; }
                if (body.equalsIgnoreCase("/END-FREE")) { free = false; continue; }
                if (body.isBlank() || body.startsWith("/") || body.equalsIgnoreCase("**FREE")) continue;
                if (!free && RpglemaSourceText.fixedPrefix(raw)) { fixed(raw, line); continue; }
                if (statement.isEmpty()) start = line;
                if (!statement.isEmpty()) statement.append(' ');
                statement.append(body);
                String combinedMask = RpglemaSourceText.maskLiterals(statement.toString());
                int end;
                while ((end = combinedMask.indexOf(';')) >= 0) {
                    free(statement.substring(0, end).strip(), start, line);
                    statement.delete(0, end + 1); start = line;
                    combinedMask = RpglemaSourceText.maskLiterals(statement.toString());
                }
            }
            // An incomplete declaration is not a complete entry contract.
            if ("ENTRY_PI".equals(mode) && "DCL_PI".equals(out.getForm()) && "FOUND".equals(out.getStatus())) out.setStatus("INCOMPLETE");
        }
        boolean entryScope() { return !noMain && (main == null ? "GLOBAL".equals(scope) : main.equals(scope)); }
        void entry(String form) {
            if (!entryScope()) return;
            entries++; out.setForm(form); out.setOwner(scope);
            out.setStatus(entries > 1 ? "AMBIGUOUS" : conditional > 0 ? "CONDITIONAL" : "FOUND");
        }
        void parameter(String name, int line, Definition definition) {
            budget(); if (conditional > 0 && !"AMBIGUOUS".equals(out.getStatus())) out.setStatus("CONDITIONAL"); Parameter p = new Parameter(); p.setName(upper(name)); p.setOrdinal(out.getParameters().size() + 1);
            p.setLine(line); p.setScope(scope); p.setDeclaration(definition); out.getParameters().add(p);
        }
        void add(Definition definition) {
            budget();
            if (structures.isEmpty()) out.getDefinitions().add(definition);
            else { structures.peek().getFields().add(definition); structures.peek().setEndLine(definition.getEndLine()); }
            last = definition;
        }
        Definition definition(String name, int start, int end) {
            Definition d = new Definition(); d.setName(upper(name)); d.setScope(scope); d.setStartLine(start); d.setEndLine(end); d.setConditional(conditional > 0); return d;
        }
        void fixed(String raw, int line) {
            if (RpglemaSourceText.body(raw, false).isBlank()) return;
            char spec = Character.toUpperCase(raw.charAt(5));
            if (spec == 'P') {
                structures.clear(); mode = null;
                String name = slice(raw, 6, 21), boundary = slice(raw, 23, 24);
                if (boundary.isEmpty()) { String tail = slice(raw, 21, 80); boundary = tail.matches("(?i).*\\bB\\b.*") ? "B" : "E"; }
                scope = "B".equalsIgnoreCase(boundary) ? upper(name) : "GLOBAL"; return;
            }
            if (spec == 'D') {
                String name = slice(raw, 6, 21), kind = upper(slice(raw, 23, 25));
                if (Set.of("PR", "PI").contains(kind)) {
                    structures.clear(); mode = "PI".equals(kind) && entryScope() ? "ENTRY_PI" : "OTHER_PI";
                    if ("ENTRY_PI".equals(mode)) entry("FIXED_PI");
                    return;
                }
                if (!kind.isEmpty()) { mode = null; structures.clear(); }
                if (name.isEmpty()) { if (last != null) attributes(last, slice(raw, 43, 80)); return; }
                if (!name.matches(NAME)) { if (!structures.isEmpty()) structures.peek().setStatus("PARTIAL"); return; }
                if ("OTHER_PI".equals(mode)) return;
                Definition d = definition(name, line, line); fixedAttributes(d, raw);
                if ("ENTRY_PI".equals(mode)) { parameter(name, line, d); return; }
                if ("DS".equals(kind)) { d.setKind("DS"); add(d); structures.push(d); }
                else if ("S".equals(kind) || !structures.isEmpty() && kind.isEmpty()) add(d);
                return;
            }
            if (spec != 'C') return;
            structures.clear(); if (mode != null) mode = null;
            String opcode = upper(slice(raw, 25, 35));
            if ("PLIST".equals(opcode) && "*ENTRY".equalsIgnoreCase(slice(raw, 11, 25)) && entryScope()) {
                entry("ENTRY_PLIST"); entryPlist = true; return;
            }
            if (entryPlist && "PARM".equals(opcode)) {
                String name = slice(raw, 49, 63);
                if (name.matches(NAME + "(?:\\." + NAME + ")*")) {
                    Definition d = definition(name, line, line);
                    Integer length = number(slice(raw, 63, 68)), scale = number(slice(raw, 68, 70));
                    if (length != null) { d.setLength(length); d.setScale(scale); d.setDataType(scale == null ? "CHAR" : "PACKED"); d.setLengthUnit(scale == null ? "characters" : "digits"); }
                    parameter(name, line, length == null ? null : d);
                }
            } else entryPlist = false;
        }
        void fixedAttributes(Definition d, String raw) {
            String type = slice(raw, 39, 40), decimals = slice(raw, 40, 42);
            Integer from = number(slice(raw, 25, 32)), length = number(slice(raw, 32, 39));
            d.setScale(number(decimals));
            if (from != null) { d.setFromPosition(from); d.setToPosition(length); }
            else d.setLength(length);
            d.setDataType(switch (type.toUpperCase(Locale.ROOT)) {
                case "A" -> "CHAR"; case "P" -> "PACKED"; case "S" -> "ZONED"; case "I" -> "INT"; case "U" -> "UNS";
                case "*" -> "POINTER"; case "N" -> "IND"; case "D" -> "DATE"; case "T" -> "TIME"; case "Z" -> "TIMESTAMP";
                case "F" -> "FLOAT"; case "B" -> "BINARY"; case "G" -> "GRAPH"; case "C" -> "UCS2";
                case "" -> length == null ? null : decimals.isEmpty() ? "CHAR" : "PACKED"; default -> "UNKNOWN:" + type;
            });
            if (d.getDataType() != null) d.setLengthUnit(Set.of("PACKED", "ZONED", "INT", "UNS", "BINARY").contains(d.getDataType()) ? "digits" : "characters");
            attributes(d, slice(raw, 43, 80));
        }
        void free(String body, int start, int end) {
            String mask = upper(RpglemaSourceText.maskLiterals(body));
            if (mask.matches("^DCL-PROC\\b.*")) { scope = upper(body.replaceFirst("(?i)^DCL-PROC\\s+", "").split("\\s+")[0]); structures.clear(); mode = null; return; }
            if (mask.matches("^END-PROC\\b.*")) { scope = "GLOBAL"; structures.clear(); mode = null; return; }
            if (mask.matches("^DCL-P[IR]\\b.*")) { structures.clear(); mode = mask.startsWith("DCL-PI") && entryScope() ? "ENTRY_PI" : "OTHER_PI"; if ("ENTRY_PI".equals(mode)) entry("DCL_PI"); return; }
            if (mask.matches("^END-P[IR]\\b.*")) { mode = null; return; }
            if (mask.matches("^END-DS\\b.*")) { if (!structures.isEmpty()) { var closed = structures.pop(); closed.setEndLine(end); closed.setStatus(null); } return; }
            if ("OTHER_PI".equals(mode)) return;
            boolean ds = mask.matches("^DCL-DS\\b.*"), scalar = mask.matches("^DCL-S\\b.*");
            if (!ds && !scalar && structures.isEmpty() && !"ENTRY_PI".equals(mode)) return;
            String declaration = body.replaceFirst("(?i)^DCL-(?:DS|S|SUBF)\\s+", "");
            Matcher match = Pattern.compile("^(" + NAME + ")\\s*(.*)$", Pattern.DOTALL).matcher(declaration);
            if (!match.matches()) return;
            Definition d = definition(match.group(1), start, end); String tail = match.group(2);
            if (ds) { d.setKind("DS"); d.setStatus("INCOMPLETE"); }
            Matcher type = TYPE.matcher(RpglemaSourceText.maskLiterals(tail).strip());
            if (type.lookingAt()) {
                d.setDataType(upper(type.group(1))); String[] args = Objects.toString(type.group(2), "").split(":");
                d.setLength(number(args[0].strip())); if (args.length > 1) d.setScale(number(args[1].strip()));
                d.setLengthUnit(Set.of("PACKED", "ZONED", "INT", "UNS").contains(d.getDataType()) ? "digits" : "characters");
                d.setVarying(d.getDataType().startsWith("VAR"));
            }
            attributes(d, tail);
            if ("ENTRY_PI".equals(mode) && structures.isEmpty()) { budget(); parameter(d.getName(), start, d); }
            else add(d);
            if (ds && (d.getLikeDs() != null || d.getExternalFile() != null)) d.setStatus(null);
            if (ds && d.getLikeDs() == null && d.getExternalFile() == null) { if (structures.size() >= 16) throw new RpglemaLightSourceParser.FactLimitExceededException(); structures.push(d); }
        }
        void attributes(Definition d, String tail) {
            String mask = upper(RpglemaSourceText.maskLiterals(tail));
            String like = argument(tail, "LIKE"), likeDs = argument(tail, "LIKEDS"), external = argument(tail, "EXTNAME"), based = argument(tail, "BASED");
            if (like != null) d.setLikeName(upper(like));
            if (likeDs != null) { d.setLikeDs(upper(likeDs)); d.setKind("DS"); }
            if (external != null) { d.setExternalFile(upper(external)); d.setKind("DS"); }
            if (based != null) d.setBasedOn(upper(based));
            if (Pattern.compile("\\b(PREFIX|RENAME|OVERLAY|POS)\\s*\\(").matcher(mask).find()) { d.setStatus("PARTIAL"); d.setMessage("包含布局或重命名关键字，当前属性未完整解析"); }
            String dim = argument(tail, "DIM"); if (dim != null) { d.setDimension(number(dim)); d.setDimensionExpression(dim); }
            if (mask.matches("(?s).*\\bVARYING\\b.*")) d.setVarying(true);
            for (String option : List.of("CONST", "VALUE", "QUALIFIED", "TEMPLATE", "OPTIONS"))
                if (Pattern.compile("\\b" + option + "\\b").matcher(mask).find() && !d.getOptions().contains(option))
                    d.getOptions().add(option.equals("OPTIONS") ? "OPTIONS(" + Objects.toString(argument(tail, "OPTIONS"), "") + ")" : option);
        }
        void cl(String text) {
            String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
            StringBuilder statement = new StringBuilder(); int start = 1; boolean comment = false;
            for (int i = 0; i < lines.length; i++) {
                String raw = lines[i]; StringBuilder line = new StringBuilder(); char quote = 0;
                for (int j = 0; j < raw.length(); j++) {
                    if (!comment && quote != 0) {
                        char ch = raw.charAt(j); line.append(ch);
                        if (ch == quote) { if (j + 1 < raw.length() && raw.charAt(j + 1) == quote) line.append(raw.charAt(++j)); else quote = 0; }
                    }
                    else if (!comment && (raw.charAt(j) == '\'' || raw.charAt(j) == '"')) { quote = raw.charAt(j); line.append(raw.charAt(j)); }
                    else if (!comment && j + 1 < raw.length() && raw.startsWith("/*", j)) { comment = true; j++; }
                    else if (comment && j + 1 < raw.length() && raw.startsWith("*/", j)) { comment = false; j++; }
                    else if (!comment) line.append(raw.charAt(j));
                }
                String body = line.toString().strip(); if (body.isEmpty()) continue;
                if (statement.isEmpty()) start = i + 1;
                String masked = RpglemaSourceText.maskLiterals(body);
                boolean continuation = masked.endsWith("+") || masked.endsWith("-");
                statement.append(body, 0, body.length() - (continuation ? 1 : 0)).append(' ');
                if (continuation) continue;
                String code = statement.toString().strip(); statement.setLength(0);
                if (code.matches("(?is)^PGM(?:\\s.*)?")) {
                    entry("CL_PGM"); String parms = argument(code, "PARM");
                    if (parms == null && code.substring(3).stripLeading().startsWith("(")) parms = argument("PARM" + code.substring(3), "PARM");
                    if (parms == null && !code.substring(3).isBlank()) out.setStatus("INCOMPLETE");
                    if (parms != null) for (String name : parms.strip().split("\\s+")) if (name.matches("&" + NAME)) parameter(name, start, null);
                } else if (code.matches("(?is)^DCL\\b.*")) {
                    String name = argument(code, "VAR"), type = argument(code, "TYPE"), length = argument(code, "LEN");
                    if (name == null || !name.matches("&" + NAME)) continue;
                    Definition d = definition(name, start, i + 1); d.setDataType(type == null ? null : upper(type.replace("*", "")));
                    if (length != null) { String[] args = length.strip().split("\\s+"); d.setLength(number(args[0])); if (args.length > 1) d.setScale(number(args[1])); }
                    d.setLengthUnit("DEC".equals(d.getDataType()) ? "digits" : "characters"); add(d);
                }
            }
        }
    }
    private static String argument(String text, String keyword) {
        String mask = RpglemaSourceText.maskLiterals(text);
        Matcher m = Pattern.compile("(?i)\\b" + keyword + "\\s*\\(").matcher(mask);
        if (!m.find()) return null;
        int depth = 1, start = m.end(), end = start;
        for (; end < mask.length(); end++) { if (mask.charAt(end) == '(') depth++; if (mask.charAt(end) == ')' && --depth == 0) break; }
        return depth == 0 ? text.substring(start, end).strip().replaceFirst("^'([^']*)'$", "$1") : null;
    }
    private static String slice(String raw, int start, int end) { return raw.length() <= start ? "" : raw.substring(start, Math.min(end, raw.length())).strip(); }
    private static String upper(String text) { return text.toUpperCase(Locale.ROOT); }
    private static Integer number(String value) { try { return value.matches("[0-9]{1,9}") ? Integer.valueOf(value) : null; } catch (NumberFormatException e) { return null; } }
}
