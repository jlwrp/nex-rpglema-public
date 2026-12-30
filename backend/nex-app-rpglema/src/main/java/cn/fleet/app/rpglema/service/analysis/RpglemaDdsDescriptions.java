package cn.fleet.app.rpglema.service.analysis;

import java.util.*;
import java.util.regex.*;

/** DDS statement-scoped documentation. Comments supply editable notes, never executable facts. */
public final class RpglemaDdsDescriptions {
    private static final Pattern RECORD = Pattern.compile("(?i)^\\s*R\\s+([\\w#$@]+)");
    private static final Pattern BOUNDARY = Pattern.compile("(?i)^\\s*[KSOJH](?:\\s|$)");
    private static final Pattern FIELD = Pattern.compile("(?i)^\\s{8,}([\\w#$@]{1,10})(?:\\s|$)");
    private static final Pattern KEYWORD = Pattern.compile("(?i)\\b(TEXT|COLHDG)\\s*\\(");
    private RpglemaDdsDescriptions() {}

    public static void parse(String[] lines, RpglemaLightParseResult result) {
        String format = null, fieldName = null;
        Block block = null;
        List<Block> blocks = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            String raw = lines[i];
            String stripped = raw.stripLeading();
            if (stripped.startsWith("A*") || (raw.length() > 6 && Character.toUpperCase(raw.charAt(5)) == 'A' && raw.charAt(6) == '*')) {
                if (block != null && block.field != null && block.comments.size() < 128)
                    block.comments.add(new Comment((stripped.startsWith("A*") ? stripped.substring(2) : raw.substring(7)).strip(), raw, i + 1));
                else if (block != null && block.field != null) result.diagnostic("FIELD_COMMENT_LIMIT", i + 1);
                continue;
            }
            String body = RpglemaSourceText.body(raw, false);
            Matcher record = RECORD.matcher(RpglemaSourceText.maskLiterals(body));
            Matcher field = FIELD.matcher(body);
            boolean boundary = BOUNDARY.matcher(body).find();
            boolean newRecord = record.find();
            boolean newField = !newRecord && !boundary && field.find();
            if (newRecord || newField || boundary) {
                if (block != null) blocks.add(block);
                if (newRecord) { format = record.group(1).toUpperCase(Locale.ROOT); fieldName = null; }
                else if (newField) fieldName = field.group(1).toUpperCase(Locale.ROOT);
                else fieldName = null;
                block = boundary ? null : new Block(format, fieldName, i + 1);
            }
            if (block != null) block.add(raw, body, i + 1);
        }
        if (block != null) blocks.add(block);
        blocks.forEach(item -> finish(item, result));
        if ("DDS_LF".equals(result.getObjectType())) origins(blocks, result);
    }

    private static void origins(List<Block> blocks, RpglemaLightParseResult result) {
        for (var field : result.getFields()) {
            var records = blocks.stream().filter(b -> b.field == null && Objects.equals(field.getRecordFormat(), b.format)).toList();
            var declarations = blocks.stream().filter(b -> Objects.equals(field.getRecordFormat(), b.format) && Objects.equals(field.getName(), b.field)).toList();
            var origin = new RpglemaLightParseResult.LfFieldOrigin(false, false, "UNSUPPORTED", field.getName(), new ArrayList<>(), new ArrayList<>(), "", field.getLine());
            field.setOrigin(origin);
            if (records.size() != 1 || declarations.size() > 1 || records.getFirst().overflow) continue;
            var record = records.getFirst(); var declaration = declarations.isEmpty() ? null : declarations.getFirst();
            if (declaration != null && declaration.overflow) continue;
            String recordText = RpglemaSourceText.maskLiterals(record.text.toString());
            Matcher bases = Pattern.compile("(?i)\\b(PFILE|JFILE)\\s*\\(([^)]*)\\)").matcher(recordText);
            if (!bases.find()) continue;
            String baseKind = bases.group(1).toUpperCase(Locale.ROOT);
            var names = Arrays.stream(bases.group(2).trim().toUpperCase(Locale.ROOT).split("\\s+")).toList();
            int baseLine = record.lineAt(bases.start());
            if (bases.find() || names.isEmpty() || names.stream().anyMatch(n -> !n.matches("[\\w#$@]+(?:/[\\w#$@]+)?"))) continue;
            String declarationText = declaration == null ? "" : RpglemaSourceText.maskLiterals(declaration.text.toString());
            origin.setColumnHeadingDeclared(Pattern.compile("(?i)\\bCOLHDG\\b").matcher(declarationText).find());
            origin.setTextDeclared(Pattern.compile("(?i)\\bTEXT\\b").matcher(declarationText).find());
            origin.setRaw(record.raw + (declaration == null ? "" : declaration.raw.toString()));
            origin.setStartLine(declaration == null ? record.start : declaration.start);
            if (Pattern.compile("(?i)\\b(CONCAT|SST|TRANSLATE|DIGIT|ZONE)\\s*\\(").matcher(declarationText).find()) { origin.setKind("DERIVED"); continue; }
            var rename = argument(declarationText, "RENAME"); var jref = argument(declarationText, "JREF");
            if ("!INVALID".equals(rename) || "!INVALID".equals(jref)) continue;
            if (rename != null) {
                if (!rename.matches("[\\w#$@]{1,10}")) continue;
                origin.setPhysicalFieldName(rename.toUpperCase(Locale.ROOT));
            }
            List<Integer> selected = new ArrayList<>();
            if (jref != null) {
                if (!"JFILE".equals(baseKind)) continue;
                if (jref.matches("[0-9]{1,3}")) {
                    int index = Integer.parseInt(jref) - 1;
                    if (index < 0 || index >= names.size()) continue;
                    selected.add(index);
                } else for (int i = 0; i < names.size(); i++) if (names.get(i).equalsIgnoreCase(jref)) selected.add(i);
                if (selected.size() != 1) continue;
            } else {
                if ("JFILE".equals(baseKind) && declaration == null) continue;
                // A simple LF with no explicit fields uses the first PFILE's format.
                int count = "PFILE".equals(baseKind) && blocks.stream().noneMatch(b -> Objects.equals(b.format, field.getRecordFormat()) && b.field != null) ? 1 : names.size();
                for (int i = 0; i < count; i++) selected.add(i);
            }
            for (int index : selected) {
                String name = names.get(index);
                List<Integer> ordinals = new ArrayList<>();
                for (int i = 0; i < result.getBasedOnFiles().size(); i++) {
                    var ref = result.getBasedOnFiles().get(i);
                    if (ref.getLine() == baseLine && name.equalsIgnoreCase(ref.getQualifiedName())) ordinals.add(i + 1);
                }
                // A repeated self-join references the same PF; selecting one occurrence is sufficient for documentation.
                if (ordinals.isEmpty()) { selected = List.of(); break; }
                origin.getBaseOrdinals().add(ordinals.getFirst()); origin.getBaseFiles().add(name);
            }
            if (!selected.isEmpty()) origin.setKind(rename == null ? "DIRECT" : "RENAME");
        }
    }
    private static String argument(String text, String keyword) {
        Matcher start = Pattern.compile("(?i)\\b" + keyword + "\\b").matcher(text);
        if (!start.find()) return null;
        Matcher value = Pattern.compile("(?i)\\b" + keyword + "\\s*\\(\\s*([^()]+?)\\s*\\)").matcher(text);
        if (!value.find() || start.find() || value.find()) return "!INVALID";
        value.reset(); value.find(); return value.group(1).trim().toUpperCase(Locale.ROOT);
    }

    private static void finish(Block block, RpglemaLightParseResult result) {
        if (block == null) return;
        if (block.overflow) { result.diagnostic("DDS_DESCRIPTION_LIMIT", block.start); return; }
        List<RpglemaLightParseResult.DdsField> fields = result.getFields().stream()
                .filter(f -> Objects.equals(block.format, f.getRecordFormat()) && Objects.equals(block.field, f.getName())).toList();
        // File/record/key/selection comments never become field notes.
        if (block.field != null && fields.isEmpty()) return;
        List<RpglemaLightParseResult.DescriptionEvidence> evidence = new ArrayList<>();
        Matcher matcher = KEYWORD.matcher(RpglemaSourceText.maskLiterals(block.text.toString()));
        while (matcher.find()) {
            Values parsed = strings(block.text.toString(), matcher.end());
            if (parsed == null) { result.diagnostic("DDS_DESCRIPTION_SYNTAX", block.lineAt(matcher.start())); continue; }
            String kind = matcher.group(1).toUpperCase(Locale.ROOT);
            int limit = "TEXT".equals(kind) ? 512 : 1024;
            if (("TEXT".equals(kind) && parsed.values.size() != 1)
                    || ("COLHDG".equals(kind) && (parsed.values.isEmpty() || parsed.values.size() > 3))) {
                result.diagnostic("DDS_DESCRIPTION_SYNTAX", block.lineAt(matcher.start())); continue;
            }
            if (String.join(" ", parsed.values).length() > limit) {
                result.diagnostic("TEXT".equals(kind) ? "FIELD_TEXT_LIMIT" : "COLUMN_HEADING_LIMIT", block.lineAt(matcher.start())); continue;
            }
            evidence.add(new RpglemaLightParseResult.DescriptionEvidence(kind, block.format, parsed.values,
                    block.raw.toString(), block.lineAt(matcher.start()), block.lineAt(parsed.end - 1)));
        }
        if (block.field == null) {
            evidence.stream().filter(e -> "TEXT".equals(e.getKind())).forEach(result.getRecordDescriptions()::add);
            return;
        }
        for (var comment : block.comments) evidence.add(new RpglemaLightParseResult.DescriptionEvidence(
                "TRAILING_COMMENT", block.format, List.of(comment.text), comment.raw, comment.line, comment.line));
        for (var field : fields) {
            // The legacy parser reads only same-line TEXT; replace it with the statement result.
            field.setFieldText(null);
            field.setDescriptionEvidence(new ArrayList<>(evidence));
            var texts = evidence.stream().filter(e -> "TEXT".equals(e.getKind())).toList();
            var headings = evidence.stream().filter(e -> "COLHDG".equals(e.getKind())).toList();
            if (texts.size() == 1) field.setFieldText(texts.getFirst().getValues().getFirst());
            else if (texts.size() > 1) result.diagnostic("DDS_TEXT_CONFLICT", block.start);
            if (headings.size() == 1) field.setColumnHeadings(headings.getFirst().getValues());
            else if (headings.size() > 1) result.diagnostic("DDS_COLHDG_CONFLICT", block.start);
            String note = String.join("\n", block.comments.stream().map(Comment::text).toList());
            if (note.length() > 2048) result.diagnostic("FIELD_COMMENT_LIMIT", block.start);
            else field.setSourceComment(note.isEmpty() ? null : note);
        }
    }

    /** Reads only quoted DDS character parameters, with doubled quote escaping. */
    private static Values strings(String text, int offset) {
        List<String> values = new ArrayList<>(); int i = offset;
        while (i < text.length()) {
            while (i < text.length() && Character.isWhitespace(text.charAt(i))) i++;
            if (i >= text.length()) return null;
            if (text.charAt(i) == ')') return new Values(values, i + 1);
            if (text.charAt(i++) != '\'') return null;
            StringBuilder value = new StringBuilder(); boolean closed = false;
            while (i < text.length()) {
                char c = text.charAt(i++);
                if (c != '\'') { value.append(c); continue; }
                if (i < text.length() && text.charAt(i) == '\'') { value.append('\''); i++; }
                else { closed = true; break; }
            }
            if (!closed) return null;
            values.add(value.toString());
        }
        return null;
    }
    private record Values(List<String> values, int end) {}
    private record Comment(String text, String raw, int line) {}
    private static final class Block {
        final String format, field; final int start;
        final StringBuilder text = new StringBuilder(), raw = new StringBuilder();
        final List<Integer> origins = new ArrayList<>(); final List<Comment> comments = new ArrayList<>();
        char continuation; boolean overflow;
        Block(String format, String field, int start) { this.format = format; this.field = field; this.start = start; }
        void add(String line, String body, int number) {
            if (body.isBlank()) return;
            // With '-' DDS resumes at column 45; '+' skips leading blanks there.
            String fragment = continuation == 0 ? body : line.length() > 44 ? line.substring(44) : body;
            if (continuation == '+') fragment = fragment.stripLeading();
            if (continuation == 0 && !text.isEmpty()) append(" ", number);
            String rightTrimmed = fragment.stripTrailing();
            char next = !rightTrimmed.isEmpty() ? rightTrimmed.charAt(rightTrimmed.length() - 1) : 0;
            boolean continued = next == '+' || next == '-';
            if (continued) fragment = rightTrimmed.substring(0, rightTrimmed.length() - 1);
            if (text.length() + fragment.length() <= 5000) append(fragment, number);
            else overflow = true;
            continuation = continued ? next : 0;
            raw.append(line).append('\n');
        }
        void append(String value, int number) { text.append(value); for (int i = 0; i < value.length(); i++) origins.add(number); }
        int lineAt(int offset) { return origins.isEmpty() ? start : origins.get(Math.min(offset, origins.size() - 1)); }
    }
}
