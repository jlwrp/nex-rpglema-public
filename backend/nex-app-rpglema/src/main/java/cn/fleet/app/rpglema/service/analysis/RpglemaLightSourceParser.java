package cn.fleet.app.rpglema.service.analysis;

import org.springframework.stereotype.Component;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Business branches adapted from rpgle-ma@5a91d03 RaLightSourceParser, retaining bounded Nex snapshots. */
@Component
public class RpglemaLightSourceParser {
    public static final String VERSION = "LIGHT-12";
    private static final Set<String> SUPPORTED = Set.of("RPGLE", "SQLRPGLE", "COPY", "CL", "DDS_PF", "DDS_LF", "C", "C_HEADER", "DDS_DSPF", "DDS_PRTF", "BND");
    private static final Pattern COPY = Pattern.compile("(?i)^\\s*/(?:COPY|INCLUDE)\\s+([^\\s;]+)");
    private static final Pattern PROC = Pattern.compile("(?i)^\\s*dcl-proc\\s+([\\w#$@]+)");
    private static final Pattern FIXED_PROC = Pattern.compile("(?i)^\\s*([\\w#$@]+)\\s+B\\b");
    private static final Pattern PROC_END = Pattern.compile("(?i)^\\s*(?:[\\w#$@]+\\s+)?E\\b");
    private static final Pattern MAIN = Pattern.compile("(?i)\\bMAIN\\s*\\(\\s*([\\w#$@]+)\\s*\\)");
    private static final Pattern INLR = Pattern.compile("(?i)(?:\\*INLR\\s*=\\s*(?:\\*ON|'1')|\\bSETON\\b.*\\bLR\\b|\\bMOVE\\s+(?:\\*ON|'1')\\s+\\*INLR\\b)");
    private static final Pattern CALLP = Pattern.compile("(?i)(?<![\\w#$@])CALLP(?:\\(E\\))?\\s+([\\w#$@]+)");
    private static final Pattern CALL = Pattern.compile("(?i)(?<![\\w#$@])CALL\\s+(?:'([^']+)'|([\\w#$@]+))");
    private static final Pattern CL_CALL = Pattern.compile("(?i)\\bCALL\\s+(?:PGM\\s*\\(\\s*)?(?:[\\w#$@]+/)?(&?[\\w#$@]+)");
    private static final String OPS = "CHAIN|SETLL|SETGT|READE|READP|READPE|READ|WRITE|UPDATE|DELETE|EXFMT|OPEN|CLOSE";
    private static final Pattern IO = Pattern.compile("(?i)\\b(" + OPS + ")\\b(?:\\([A-Z]+\\))?\\s+([^;]+)");
    private static final Pattern FILE = Pattern.compile("(?i)^\\s*dcl-f\\s+([\\w#$@]+)");
    private static final Pattern RENAME = Pattern.compile("(?i)\\bRENAME\\s*\\(\\s*([\\w#$@]+)\\s*:\\s*([\\w#$@]+)\\s*\\)");
    private static final Pattern BEGSR = Pattern.compile("(?i)^\\s*(?:[\\w#$@]+\\s+)?BEGSR\\b");
    private static final Pattern SQL_TARGET = Pattern.compile("(?i)^(INSERT\\s+INTO|MERGE\\s+INTO|UPDATE|DELETE\\s+FROM)\\s+([\\w#$@./]+)");
    private static final Pattern SQL_READ = Pattern.compile("(?i)\\b(FROM|JOIN|USING)\\s+([\\w#$@./]+)");
    private static final Pattern DDS_FIELD = Pattern.compile("(?i)^\\s{8,}([\\w#$@]{1,10})\\s+(\\d+)(?:\\s+(\\d+))?\\s*([A-Z])?(?:\\s.*)?$");
    private static final Pattern RECORD = Pattern.compile("(?i)^\\s*R\\s+([\\w#$@]+)\\b");
    private static final Pattern KEY = Pattern.compile("(?i)^\\s*K\\s+([\\w#$@]+)\\b");
    private static final Pattern PFILE = Pattern.compile("(?i)\\bPFILE\\s*\\(\\s*([\\w#$@/]+)\\s*\\)");
    private static final Pattern TEXT = Pattern.compile("(?i)\\bTEXT\\s*\\(\\s*'((?:[^']|'')*)'\\s*\\)");

    public boolean supports(String fileType) { return SUPPORTED.contains(fileType); }

    public RpglemaLightParseResult parse(String fileType, String objectName, String content, int maxFacts) {
        if (!supports(fileType)) throw new IllegalArgumentException("unsupported source type");
        RpglemaLightParseResult r = new RpglemaLightParseResult();
        r.setParserVersion(VERSION); r.setObjectName(normalizeName(objectName)); r.setObjectType(fileType);
        r.setModelRole("OTHER"); r.setModelEvidence("NON_PROGRAM_SOURCE_TYPE"); r.setSourceRole("CODE");
        String[] lines = content.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        r.setLineCount(RpglemaSourceText.lineCount(lines));
        r.setAnalysisScope("STATIC_ANALYSIS");
        if (Set.of("DDS_DSPF", "DDS_PRTF", "BND").contains(fileType)) RpglemaStructureParser.parse(fileType, lines, r, maxFacts);
        else if ("C".equals(fileType)) RpglemaAssetFacts.identifyC(content,r);
        else if ("C_HEADER".equals(fileType)) { r.setModelRole("FRAGMENT"); r.setModelEvidence("C_HEADER_DECLARATIONS");r.setAnalysisScope("IDENTIFICATION_ONLY"); }
        else if (fileType.startsWith("DDS_")) { parseDds(lines,r,maxFacts); if ("DDS_LF".equals(fileType)) RpglemaAssetFacts.lf(lines,r); RpglemaDdsDescriptions.parse(lines, r); }
        else if ("CL".equals(fileType)) {
            for (int i = 0; i < lines.length; i++) {
                String code = RpglemaSourceText.uncomment(lines[i]);
                if (code.stripLeading().startsWith("/*")) continue;
                Matcher m = CL_CALL.matcher(RpglemaSourceText.maskLiterals(code));
                if (m.find()) r.getCalls().add(new RpglemaLightParseResult.Call(upper(m.group(1).replaceFirst("^&", "")),
                        m.group(1).startsWith("&") ? "DYNAMIC"
                                : code.toUpperCase(Locale.ROOT).contains("SBMJOB") ? "SBMJOB" : "CL_CALL", i + 1));
                checkLimit(r, maxFacts);
            }
            r.setModelRole("PROGRAM"); r.setModelEvidence("CL_SOURCE_TYPE");
        } else { parseRpg(lines,r,maxFacts,"SQLRPGLE".equals(fileType)); RpglemaAssetFacts.prototypes(content,r); RpglemaAssetFacts.bindCalls(content,r); }
        RpglemaFileDeclarationAttributes.enrich(r.getFileDeclarations(), content);
        r.setEntryParameters(RpglemaEntryParameterParser.parse(fileType, content, maxFacts));
        checkLimit(r, maxFacts);
        return r;
    }

    private void parseRpg(String[] lines, RpglemaLightParseResult r, int max, boolean sqlEnabled) {
        boolean fullyFree = lines.length > 0 && lines[0].trim().equalsIgnoreCase("**FREE");
        boolean free = fullyFree, noMain = false, inlr = false, returned = false, declarationsOnly = true;
        boolean unclosed = false, hasDeclarations = false; int open = -1, declarationDepth = 0;
        String main = null; StringBuilder sql = null; List<Integer> sqlLines = new ArrayList<>();
        RpglemaLightParseResult.FileDeclaration lastFile = null;
        boolean hasSubroutine = false, mainStatements = false; int subroutineDepth = 0;
        RpglemaLightParseResult.Subroutine activeSubroutine = null;
        for (int i = 0; i < lines.length; i++) {
            String raw = lines[i], directive = raw.trim(); int line = i + 1;
            if (directive.equalsIgnoreCase("**FREE")) continue;
            if (!fullyFree && directive.equalsIgnoreCase("/FREE")) { free = true; continue; }
            if (!fullyFree && directive.equalsIgnoreCase("/END-FREE")) { free = false; continue; }
            boolean fixed = !free && RpglemaSourceText.fixedPrefix(raw);
            char spec = fixed ? Character.toUpperCase(raw.charAt(5)) : ' ';
            String code = RpglemaSourceText.body(raw, free).trim();
            if (code.isEmpty()) continue;
            String mask = RpglemaSourceText.maskLiterals(code), up = upper(mask);
            if (sql != null || sqlEnabled && up.matches("^/?EXEC\\s+SQL\\b.*")) {
                if (open < 0 && subroutineDepth == 0) mainStatements = true;
                if (sql == null) { sql = new StringBuilder(); declarationsOnly = false; }
                String part = code.replaceFirst("(?i)^/?EXEC\\s+SQL\\s*", "").replaceFirst("^\\+", "");
                if (up.startsWith("/END-EXEC")) part = ";";
                if (!sql.isEmpty()) { sql.append(' '); sqlLines.add(line); }
                sql.append(part); for (int k = 0; k < part.length(); k++) sqlLines.add(line);
                if (RpglemaSourceText.maskLiterals(part).contains(";")) {
                    addSqlAccess(sql.toString(), sqlLines, r, max); sql = null; sqlLines = new ArrayList<>();
                }
                continue;
            }
            Matcher copy = COPY.matcher(mask);
            if (copy.find()) {
                String qualified = upper(copy.group(1).replace(',', '/'));
                if (qualified.length() > 255) r.diagnostic("QUALIFIED_NAME_LIMIT", line);
                else {
                    var reference = new RpglemaLightParseResult.Reference(simple(qualified), qualified, line);
                    reference.setIncludeSpec(fixed && "DCH".indexOf(spec) >= 0 ? String.valueOf(spec) : "FREE");
                    r.getCopyReferences().add(reference);
                }
                checkLimit(r, max); continue;
            }
            if (up.startsWith("CTL-OPT") || spec == 'H') {
                noMain |= up.matches(".*\\bNOMAIN\\b.*");
                Matcher m = MAIN.matcher(mask); if (m.find()) main = upper(m.group(1));
                continue;
            }
            Matcher proc = (spec == 'P' ? FIXED_PROC : PROC).matcher(mask);
            if (proc.find()) {
                if (open >= 0) unclosed = true;
                r.getProcedures().add(new RpglemaLightParseResult.Procedure(upper(proc.group(1)), line, line));
                open = r.getProcedures().size() - 1; declarationsOnly = false; checkLimit(r, max); continue;
            }
            if (up.startsWith("END-PROC") || spec == 'P' && PROC_END.matcher(mask).find()) {
                if (open >= 0) r.getProcedures().get(open).setEndLine(line); else unclosed = true;
                open = -1; continue;
            }
            Matcher file = FILE.matcher(mask);
            boolean fileFound = file.find();
            if (fileFound) {
                lastFile = new RpglemaLightParseResult.FileDeclaration(upper(file.group(1)), device(up), line);
                r.getFileDeclarations().add(lastFile);
            }
            else if (spec == 'F') {
                String name = raw.substring(6, Math.min(16, raw.length())).trim();
                if (name.matches("[\\w#$@]{1,10}")) {
                    lastFile = new RpglemaLightParseResult.FileDeclaration(upper(name), device(up), line);
                    r.getFileDeclarations().add(lastFile);
                }
            }
            if ((fileFound || spec == 'F') && lastFile != null) {
                Matcher rename = RENAME.matcher(mask);
                while (rename.find()) lastFile.getRecordRenames().add(new RpglemaLightParseResult.RecordRename(
                        upper(rename.group(1)), upper(rename.group(2)), line));
            }
            if (spec == 'D') hasDeclarations = true;
            if (fileFound || spec == 'F' || spec == 'D') { checkLimit(r, max); continue; }
            if (spec == 'D' || up.startsWith("DCL-")) hasDeclarations = true;
            if (up.matches("^DCL-(DS|PR|PI)\\b.*")) declarationDepth++;
            if (up.matches("^END-(DS|PR|PI)\\b.*")) declarationDepth = Math.max(0, declarationDepth - 1);
            if (declarationDepth > 0 || up.matches("^(?:DCL-|END-(?:DS|PR|PI)).*")) continue;
            if (BEGSR.matcher(mask).find()) {
                hasSubroutine = true; subroutineDepth++;
                String name = up.replaceFirst(";.*$", "").trim().replaceFirst("^BEGSR\\s+", "")
                        .replaceFirst("\\s+BEGSR.*$", "").trim();
                if (name.matches("[\\w#$@]+") && !"BEGSR".equals(name)) {
                    if (activeSubroutine != null) r.diagnostic("SUBROUTINE_END_MISSING", activeSubroutine.getStartLine());
                    activeSubroutine = new RpglemaLightParseResult.Subroutine(name, line, null);
                    r.getSubroutines().add(activeSubroutine); checkLimit(r, max);
                }
            }
            else if ((spec == 'C' && raw.length() > 25 && raw.substring(25, Math.min(35, raw.length())).trim().equalsIgnoreCase("ENDSR")) || (spec != 'C' && up.matches("^ENDSR\\b.*"))) {
                subroutineDepth = Math.max(0, subroutineDepth - 1);
                if (activeSubroutine != null) { activeSubroutine.setEndLine(line); activeSubroutine = null; }
            }
            else if (subroutineDepth == 0 && open < 0) mainStatements = true;
            declarationsOnly = false;
            if (open < 0) {
                inlr |= INLR.matcher(code).find() && (up.contains("*INLR") || up.contains("SETON"));
                returned |= up.matches("^RETURN\\b.*");
            }
            Matcher callp = CALLP.matcher(mask);
            while (callp.find()) r.getCalls().add(new RpglemaLightParseResult.Call(upper(callp.group(1)), "CALLP", line));
            Matcher call = CALL.matcher(code);
            while (call.find()) {
                if (!mask.substring(call.start()).toUpperCase(Locale.ROOT).startsWith("CALL")) continue;
                String name = call.group(1) == null ? call.group(2) : call.group(1);
                r.getCalls().add(new RpglemaLightParseResult.Call(upper(name), call.group(1) == null ? "DYNAMIC" : "CALL", line));
            }
            Matcher io = IO.matcher(mask);
            if (io.find()) {
                String operation = upper(io.group(1));
                String[] operands = io.group(2).trim().split("\\s+");
                String operand = spec == 'C' ? operands[0] : operands[operands.length - 1];
                operand = operand.replaceAll("[;()]$", "");
                if (operand.matches("[\\w#$@./]+")) access(r, upper(operand), mapAccess(operation), operation,
                        "RPG", false, line, line, max);
            }
            checkLimit(r, max);
        }
        if (activeSubroutine != null) r.diagnostic("SUBROUTINE_END_MISSING", activeSubroutine.getStartLine());
        if (sql != null) r.diagnostic("SQL_UNTERMINATED", lines.length);
        RpglemaSourceRoleClassifier.classify(r, noMain, main, inlr, returned,
                declarationsOnly && hasDeclarations && declarationDepth == 0, unclosed || open >= 0 || declarationDepth != 0);
        if (hasSubroutine && !mainStatements && main == null && !noMain && r.getProcedures().isEmpty()) {
            r.setModelRole(RpglemaLightParseResult.MODEL_ROLE_FRAGMENT);
            r.setModelEvidence("SUBROUTINE_ONLY");
            r.setSourceRole(subroutineDepth == 0 ? "COPY_MEMBER" : "UNKNOWN");
            if (subroutineDepth != 0) r.diagnostic("SUBROUTINE_UNCLOSED", r.getLineCount());
        }
        r.setMainFlowPresent(mainStatements);
        r.setCopyContentKind(!mainStatements && !r.getProcedures().isEmpty() && r.getFileDeclarations().isEmpty()
                && !unclosed && open < 0 ? "PROCEDURES"
                : "SUBROUTINE_ONLY".equals(r.getModelEvidence()) ? "CODE"
                : !mainStatements && !hasDeclarations && r.getFileDeclarations().isEmpty() && !r.getCopyReferences().isEmpty()
                    && r.getCopyReferences().stream().allMatch(ref -> "D".equals(ref.getIncludeSpec())) ? "DECLARATIONS"
                : declarationsOnly && hasDeclarations && r.getFileDeclarations().isEmpty()
                    && r.getCopyReferences().stream().noneMatch(ref -> "C".equals(ref.getIncludeSpec())) ? "DECLARATIONS"
                : mainStatements || !r.getFileDeclarations().isEmpty() || !r.getProcedures().isEmpty()
                    ? hasDeclarations || !r.getFileDeclarations().isEmpty() ? "MIXED_CODE" : "CODE"
                : r.getCopyReferences().isEmpty() ? "HEADER" : "UNKNOWN");
    }

    private void addSqlAccess(String sql, List<Integer> lines, RpglemaLightParseResult r, int max) {
        String mask = RpglemaSourceText.maskLiterals(sql).trim();
        int start = lines.isEmpty() ? 1 : lines.getFirst(), end = lines.isEmpty() ? start : lines.getLast();
        if (mask.toUpperCase(Locale.ROOT).matches("^(PREPARE\\b.*|EXECUTE\\s+IMMEDIATE\\b.*)")) {
            access(r, "DYNAMIC_SQL", "OTHER", "DYNAMIC_SQL", "SQL", true, start, end, max); return;
        }
        Matcher target = SQL_TARGET.matcher(mask); String primary = null;
        if (target.find()) {
            primary = upper(target.group(2)); String op = upper(target.group(1)).split("\\s+")[0];
            access(r, primary, "INSERT".equals(op) ? "WRITE" : op, op, "SQL", false, start, end, max);
        }
        Matcher reads = SQL_READ.matcher(mask); Set<String> seen = new HashSet<>();
        if (primary != null) seen.add(primary);
        while (reads.find()) {
            String object = upper(reads.group(2));
            if (seen.add(object)) {
                int offset = sql.length() - sql.stripLeading().length() + reads.start();
                int line = offset >= 0 && offset < lines.size() ? lines.get(offset) : start;
                access(r, object, "READ", "SELECT", "SQL", false, line, end, max);
            }
        }
    }

    private void parseDds(String[] lines, RpglemaLightParseResult r, int max) {
        Set<String> keys = new HashSet<>(); String format = null;
        for (int i = 0; i < lines.length; i++) {
            String code = RpglemaSourceText.body(lines[i], false);
            Matcher record = RECORD.matcher(RpglemaSourceText.maskLiterals(code));
            if (record.find()) format = upper(record.group(1));
            Matcher key = KEY.matcher(code); if (key.find()) keys.add(format + ":" + upper(key.group(1)));
        }
        format = null;
        for (int i = 0; i < lines.length; i++) {
            String code = RpglemaSourceText.body(lines[i], false), mask = RpglemaSourceText.maskLiterals(code);
            Matcher record = RECORD.matcher(mask);
            if (record.find()) { format = upper(record.group(1)); r.getRecordFormats().add(
                    new RpglemaLightParseResult.Reference(format, format, i + 1)); }
            Matcher ref = PFILE.matcher(mask);
            if (ref.find()) r.getBasedOnFiles().add(new RpglemaLightParseResult.Reference(simple(upper(ref.group(1))), upper(ref.group(1)), i + 1));
            Matcher f = DDS_FIELD.matcher(code);
            if (f.matches() && !Set.of("R", "K").contains(upper(f.group(1)))) {
                String name = upper(f.group(1));
                RpglemaLightParseResult.DdsField field = new RpglemaLightParseResult.DdsField(name,
                        Integer.valueOf(f.group(2)), f.group(3) == null ? null : Integer.valueOf(f.group(3)),
                        keys.contains(format + ":" + name), i + 1);
                field.setDataType(f.group(4) == null ? null : upper(f.group(4))); field.setRecordFormat(format);
                Matcher text = TEXT.matcher(code);
                if (text.find()) {
                    String value = text.group(1).replace("''", "'");
                    if (value.length() > 512) r.diagnostic("FIELD_TEXT_LIMIT", i + 1); else field.setFieldText(value);
                }
                r.getFields().add(field);
            }
            checkLimit(r, max);
        }
        if (r.getRecordFormats().isEmpty()) r.diagnostic("DDS_RECORD_FORMAT_MISSING", 1);
    }

    private void access(RpglemaLightParseResult r, String qualified, String type, String op, String dialect,
                        boolean dynamic, int line, int end, int max) {
        if (qualified.length() > 255) { r.diagnostic("QUALIFIED_NAME_LIMIT", line); return; }
        RpglemaLightParseResult.FileAccess fact = new RpglemaLightParseResult.FileAccess(simple(qualified), type, op, line);
        fact.setQualifiedName(qualified.replace('.', '/')); fact.setDynamicFlag(dynamic); fact.setDialect(dialect); fact.setEndLine(end);
        r.getFileAccesses().add(fact); checkLimit(r, max);
    }
    private void checkLimit(RpglemaLightParseResult r, int max) { if (r.factCount() > max) throw new FactLimitExceededException(); }
    private static String device(String line) { return line.contains("PRINTER") ? "PRTF" : line.contains("WORKSTN") ? "DSPF" : line.contains("DISK") ? "DISK" : "UNKNOWN"; }
    private static String mapAccess(String op) {
        return switch (op) { case "UPDATE", "DELETE", "WRITE" -> op; case "SETLL", "SETGT" -> "POSITION";
            case "OPEN", "CLOSE" -> "OPEN_CLOSE"; case "EXFMT" -> "DISPLAY"; default -> "READ"; };
    }
    private static String upper(String s) { return s.toUpperCase(Locale.ROOT); }
    private static String simple(String s) { return s.substring(Math.max(s.lastIndexOf('/'), s.lastIndexOf('.')) + 1); }
    private static String normalizeName(String value) {
        String name = value == null ? "UNKNOWN" : value.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1); int dot = name.indexOf('.');
        return upper(dot > 0 ? name.substring(0, dot) : name);
    }
    public static final class FactLimitExceededException extends RuntimeException {
        public FactLimitExceededException() { super("parser fact limit exceeded"); }
    }
}
