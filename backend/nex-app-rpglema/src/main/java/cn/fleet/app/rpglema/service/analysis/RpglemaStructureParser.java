package cn.fleet.app.rpglema.service.analysis;

import java.util.*;
import java.util.regex.*;

/** Bounded source structure extraction. Does not execute directives, resolve bindings or infer device behavior. */
public final class RpglemaStructureParser {
    private RpglemaStructureParser() {}
    private static final Pattern NAME = Pattern.compile("[\\w#$@]{1,10}");
    private static final Pattern KEYWORD = Pattern.compile("\\b([A-Z][A-Z0-9]*)\\s*\\(");
    private static final Pattern DESCRIPTION = Pattern.compile("(?i)\\b(TEXT|COLHDG)\\s*\\(\\s*'((?:[^']|'')*)'");
    private static final Pattern REFERENCE = Pattern.compile("(?i)\\bREFFLD\\s*\\(([^)]{1,255})\\)");
    private static final Pattern COMMAND = Pattern.compile("(?is)^\\s*(STRPGMEXP|EXPORT|ENDPGMEXP)\\b(.*)$");

    public static void parse(String type, String[] lines, RpglemaLightParseResult out, int max) {
        var facts = new RpglemaStructureFacts();
        out.setStructureFacts(facts); out.setAnalysisScope("STRUCTURE_ONLY");
        out.setModelRole("OTHER"); out.setModelEvidence("BND".equals(type) ? "BINDER_DECLARATIONS" : "DEVICE_FILE_DECLARATIONS");
        if ("BND".equals(type)) binder(lines, out, max); else device(lines, out, max);
    }

    private static void device(String[] lines, RpglemaLightParseResult out, int max) {
        var facts = out.getStructureFacts();
        RpglemaStructureFacts.RecordFormat record = null;
        RpglemaStructureFacts.DeviceField field = null;
        StringBuilder block = new StringBuilder();
        Set<String> identities = new HashSet<>();
        for (int i = 0; i < lines.length; i++) {
            String raw = lines[i];
            if (raw.isBlank() || raw.length() > 6 && (raw.charAt(5) == '*' || raw.charAt(6) == '*')) continue;
            if (raw.length() < 6 || Character.toUpperCase(raw.charAt(5)) != 'A') {
                out.diagnostic("DEVICE_SOURCE_FORM_UNSUPPORTED", i + 1); continue;
            }
            String fixed = String.format("%-80s", raw);
            char kind = Character.toUpperCase(fixed.charAt(16));
            String name = fixed.substring(18, 28).trim().toUpperCase(Locale.ROOT);
            boolean newRecord = kind == 'R' && NAME.matcher(name).matches();
            boolean newField = kind == ' ' && NAME.matcher(name).matches();
            if (newRecord || newField) {
                finishDevice(block.toString(), record, field, out, i);
                block.setLength(0);
                if (newRecord) {
                    field = null;
                    record = new RpglemaStructureFacts.RecordFormat();
                    record.setName(name); record.setLine(i + 1);
                    facts.getRecords().add(record);
                    if (!identities.add("R:" + name)) out.diagnostic("DEVICE_RECORD_DUPLICATE", i + 1);
                } else {
                    if (record == null) { out.diagnostic("DEVICE_FIELD_WITHOUT_RECORD", i + 1); continue; }
                    field = new RpglemaStructureFacts.DeviceField();
                    field.setName(name); field.setRecordFormat(record.getName()); field.setLine(i + 1);
                    field.setLength(number(fixed.substring(29, 34), out, i + 1));
                    field.setScale(number(fixed.substring(35, 37), out, i + 1));
                    String dataType = fixed.substring(34, 35).trim().toUpperCase(Locale.ROOT);
                    field.setDataType(dataType.isEmpty() ? null : dataType);
                    String usage = fixed.substring(37, 38).trim().toUpperCase(Locale.ROOT);
                    field.setUsage(usage.isEmpty() ? null : usage);
                    field.setConditional(!fixed.substring(6, 16).isBlank());
                    facts.getFields().add(field);
                    if (!identities.add("F:" + record.getName() + ":" + name)) out.diagnostic("DEVICE_FIELD_DUPLICATE", i + 1);
                }
                limit(out, max);
            } else if (!name.isEmpty() && kind != 'K') {
                out.diagnostic("DEVICE_DECLARATION_UNSUPPORTED", i + 1);
            }
            if (block.length() + Math.max(0, raw.length() - 44) > 4096) {
                out.diagnostic("DEVICE_KEYWORD_LIMIT", i + 1);
                continue;
            }
            if (raw.length() > 44) block.append(' ').append(raw.substring(44));
        }
        finishDevice(block.toString(), record, field, out, lines.length);
        if (facts.getRecords().isEmpty()) out.diagnostic("DEVICE_RECORD_FORMAT_MISSING", 1);
        limit(out, max);
    }
    private static Integer number(String text, RpglemaLightParseResult out, int line) {
        text = text.trim();
        if (text.isEmpty()) return null;
        if (!text.matches("\\d{1,5}")) { out.diagnostic("DEVICE_NUMERIC_ATTRIBUTE_UNSUPPORTED", line); return null; }
        return Integer.valueOf(text);
    }
    private static void finishDevice(String text, RpglemaStructureFacts.RecordFormat record,
                                     RpglemaStructureFacts.DeviceField field, RpglemaLightParseResult out, int line) {
        if (record == null) return;
        List<String> keywords = field == null ? record.getKeywords() : field.getKeywords();
        Matcher keyword = KEYWORD.matcher(RpglemaSourceText.maskLiterals(text).toUpperCase(Locale.ROOT));
        while (keyword.find()) if (!keywords.contains(keyword.group(1))) keywords.add(keyword.group(1));
        Matcher description = DESCRIPTION.matcher(text);
        if (description.find()) {
            String value = description.group(2).replace("''", "'");
            if (value.length() > 512) out.diagnostic("DEVICE_DESCRIPTION_LIMIT", line);
            else if (field == null) record.setDescription(value); else field.setDescription(value);
        }
        if (field != null) {
            Matcher reference = REFERENCE.matcher(text);
            if (reference.find()) field.setReference(reference.group(1).trim());
        }
    }

    private static void binder(String[] lines, RpglemaLightParseResult out, int max) {
        StringBuilder command = new StringBuilder();
        boolean inComment = false, open = false;
        int start = 0, blocks = 0;
        String level = null;
        for (int i = 0; i < lines.length; i++) {
            StringBuilder code = new StringBuilder(); char quote = 0;
            String raw = lines[i];
            for (int j = 0; j < raw.length(); j++) {
                char c = raw.charAt(j);
                if (inComment) {
                    if (c == '*' && j + 1 < raw.length() && raw.charAt(j + 1) == '/') { inComment = false; j++; }
                } else if (quote != 0) {
                    code.append(c);
                    if (c == quote) {
                        if (j + 1 < raw.length() && raw.charAt(j + 1) == quote) code.append(raw.charAt(++j));
                        else quote = 0;
                    }
                } else if (c == '\'' || c == '"') { quote = c; code.append(c); }
                else if (c == '/' && j + 1 < raw.length() && raw.charAt(j + 1) == '*') { inComment = true; j++; }
                else code.append(c);
            }
            String part = code.toString().strip();
            if (part.isEmpty()) continue;
            if (command.isEmpty()) start = i + 1;
            if (command.length() + part.length() > 4096) {
                out.diagnostic("BINDER_COMMAND_LIMIT", start); command.setLength(0); continue;
            }
            command.append(' ').append(part);
            if (part.endsWith("+") || part.endsWith("-")) { command.setLength(command.length() - 1); continue; }
            String text = command.toString(); command.setLength(0);
            Matcher match = COMMAND.matcher(text);
            if (!match.matches()) { out.diagnostic("BINDER_COMMAND_UNSUPPORTED", start); continue; }
            String op = match.group(1).toUpperCase(Locale.ROOT), args = match.group(2);
            var arguments = arguments(args, out, start, "STRPGMEXP".equals(op)
                    ? Set.of("PGMLVL", "SIGNATURE", "LVLCHK") : "EXPORT".equals(op) ? Set.of("SYMBOL") : Set.of());
            if ("STRPGMEXP".equals(op)) {
                if (open) { out.diagnostic("BINDER_NESTED_BLOCK", start); continue; }
                open = true; blocks++;
                level = arguments.get("PGMLVL");
                if (level != null && !Set.of("*CURRENT", "*PRV").contains(level.toUpperCase(Locale.ROOT))) out.diagnostic("BINDER_LEVEL_UNSUPPORTED", start);
                binding(out, "STRPGMEXP", null, level, start, i + 1, max);
                String check = arguments.get("LVLCHK");
                if (check != null) {
                    if (!Set.of("*YES", "*NO").contains(check.toUpperCase(Locale.ROOT))) out.diagnostic("BINDER_LEVEL_CHECK_UNSUPPORTED", start);
                    binding(out, "LVLCHK", check, level, start, i + 1, max);
                }
                String signature = arguments.get("SIGNATURE");
                if (signature != null) binding(out, "SIGNATURE", signature, level, start, i + 1, max);
            } else if ("EXPORT".equals(op)) {
                String symbol = arguments.get("SYMBOL");
                if (!open || symbol == null || symbol.isBlank()) { out.diagnostic("BINDER_EXPORT_UNBOUND", start); continue; }
                binding(out, "EXPORT", symbol, level, start, i + 1, max);
            } else {
                if (!open) out.diagnostic("BINDER_END_WITHOUT_BLOCK", start);
                else binding(out, "ENDPGMEXP", null, level, start, i + 1, max);
                open = false; level = null;
            }
        }
        if (open || !command.isEmpty() || inComment) out.diagnostic("BINDER_UNTERMINATED", Math.max(1, lines.length));
        if (blocks == 0) out.diagnostic("BINDER_BLOCK_MISSING", 1);
    }
    private static Map<String, String> arguments(String text, RpglemaLightParseResult out, int line, Set<String> allowed) {
        Map<String, String> values = new LinkedHashMap<>();
        Matcher matcher = Pattern.compile("(?is)\\G\\s*([A-Z][A-Z0-9]*)\\s*\\(\\s*('(?:[^']|'')*'|\"(?:[^\"]|\"\")*\"|[^\\s()]+)\\s*\\)").matcher(text);
        int end = 0;
        while (matcher.find()) {
            end = matcher.end();
            String name = matcher.group(1).toUpperCase(Locale.ROOT), value = matcher.group(2);
            if (value.startsWith("'") || value.startsWith("\"")) {
                String q = value.substring(0, 1); value = value.substring(1, value.length() - 1).replace(q + q, q);
            }
            if (!allowed.contains(name) || values.putIfAbsent(name, value) != null) out.diagnostic("BINDER_ARGUMENT_UNSUPPORTED", line);
        }
        if (!text.substring(end).isBlank()) out.diagnostic("BINDER_ARGUMENT_UNSUPPORTED", line);
        return values;
    }
    private static void binding(RpglemaLightParseResult out, String kind, String value, String level, int line, int end, int max) {
        var item = new RpglemaStructureFacts.Binding();
        item.setKind(kind); item.setValue(value); item.setLevel(level); item.setLine(line); item.setEndLine(end);
        out.getStructureFacts().getBindings().add(item); limit(out, max);
    }
    private static void limit(RpglemaLightParseResult out, int max) {
        if (out.factCount() > max) throw new RpglemaLightSourceParser.FactLimitExceededException();
    }
}
