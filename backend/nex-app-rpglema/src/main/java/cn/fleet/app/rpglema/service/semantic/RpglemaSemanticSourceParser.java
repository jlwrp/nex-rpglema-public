package cn.fleet.app.rpglema.service.semantic;

import cn.fleet.app.rpglema.enums.source.RpglemaSourceFileType;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class RpglemaSemanticSourceParser {
    public static final String VERSION = "SEMANTIC-3";
    private static final Set<String> SUPPORTED = Set.of(
            RpglemaSourceFileType.RPGLE, RpglemaSourceFileType.SQLRPGLE);
    private static final Pattern ASSIGNMENT = Pattern.compile(
            "(?i)^(?:EVALR?\\s+)?(\\*INLR|[A-Z_$#@][\\w$#@]*(?:\\.[A-Z_$#@][\\w$#@]*)?)\\s*(=|\\+=|-=|\\*=|/=)\\s*(.+)$");
    private static final Pattern CONDITION = Pattern.compile(
            "(?i)^(IF|ELSEIF|WHEN|DOW|DOU|FOR)\\b\\s*(.*)$");
    private static final Pattern RETURN = Pattern.compile("(?i)^RETURN\\b\\s*(.*)$");
    private static final Pattern PARAMETER = Pattern.compile(
            "(?i)^(?:DCL-S\\s+)?([A-Z_$#@][\\w$#@]*)\\s+(.+)$");
    private static final Pattern PROCEDURE = Pattern.compile("(?i)^DCL-PROC\\s+([A-Z_$#@][\\w$#@]*)\\b.*$");
    private static final Pattern INTERFACE = Pattern.compile(
            "(?i)^DCL-P([IR])\\s+(\\*N|[A-Z_$#@][\\w$#@]*)\\b.*$");
    private static final Pattern CALL_ARGUMENTS = Pattern.compile(
            "(?i)([A-Z_$#@][\\w$#@]*)\\s*\\(([^()]*)\\)");
    private static final Pattern IDENTIFIER = Pattern.compile(
            "(?i)(?<![:\\w$#@])(?:\\*INLR|[A-Z_$#@][\\w$#@]*(?:\\.[A-Z_$#@][\\w$#@]*)?)(?![\\w$#@])");
    private static final Pattern RPG_WRITE = Pattern.compile(
            "(?i)^(WRITE|UPDATE|DELETE)\\b(?:\\(E\\))?\\s+([A-Z_$#@][\\w$#@]*)\\b.*$");
    private static final Pattern SQL_WRITE = Pattern.compile(
            "(?is)^(?:EXEC\\s+SQL\\s+)?(INSERT\\s+INTO|UPDATE|DELETE\\s+FROM|MERGE\\s+INTO)\\s+([A-Z_$#@][\\w$#@]*(?:[/.][A-Z_$#@][\\w$#@]*)?).*$");
    private static final Pattern QUALIFIED_FIELD = Pattern.compile(
            "(?i)(?<![:\\w$#@])([A-Z_$#@][\\w$#@]*)\\.([A-Z_$#@][\\w$#@]*)(?![\\w$#@])");
    private static final Pattern ARITHMETIC = Pattern.compile(
            "(?i)(?:[+*/]|(?<![<>=])-|%[A-Z][A-Z0-9_]*|[A-Z_$#@][\\w$#@]*\\s*\\()");
    private static final Pattern SQL_SELECT = Pattern.compile(
            "(?is)^(?:EXEC\\s+SQL\\s+)?SELECT\\s+(.+?)\\s+FROM\\s+([A-Z_$#@][\\w$#@]*(?:[/.][A-Z_$#@][\\w$#@]*)?)(.*)$");
    private static final Pattern SQL_TOKEN = Pattern.compile(
            "(?i)(?<![:\\w$#@])([A-Z_$#@][\\w$#@]*)(?![\\w$#@])");
    private static final Set<String> KEYWORDS = Set.of("AND", "OR", "NOT", "IF", "ELSEIF", "WHEN", "DOW",
            "DOU", "FOR", "BY", "TO", "DOWNTO", "RETURN", "CALLP", "EVAL", "EVALR", "EXEC", "SQL",
            "SELECT", "FROM", "WHERE", "JOIN", "ON", "AS", "INTO", "UPDATE", "SET", "INSERT", "DELETE",
            "MERGE", "VALUES", "ORDER", "GROUP", "HAVING", "FETCH", "DISTINCT", "NULL", "LIKE", "IN",
            "IS", "BETWEEN", "ASC", "DESC", "CURRENT", "DATE", "TIME", "TIMESTAMP");

    public boolean supports(String fileType) {
        return SUPPORTED.contains(fileType);
    }

    public RpglemaSemanticParseResult parse(String fileType, String objectName, String content, int maxFacts) {
        if (!supports(fileType)) throw new IllegalArgumentException("unsupported semantic source type");
        String[] lines = normalizeLines(content);
        RpglemaSemanticParseResult result = new RpglemaSemanticParseResult();
        result.setSemanticVersion(VERSION);
        result.setObjectName(normalizeObjectName(objectName));
        result.setObjectType(fileType);
        result.setLineCount(cn.fleet.app.rpglema.service.analysis.RpglemaSourceText.lineCount(lines));

        boolean parameterBlock = false;
        String parameterSource = null;
        String parameterOwner = null;
        String currentProcedure = result.getObjectName();
        for (Statement item : statements(lines)) {
            String statement = stripTerminator(item.text());
            String upper = statement.toUpperCase(Locale.ROOT);
            Matcher procedure = PROCEDURE.matcher(statement);
            if (procedure.matches()) {
                currentProcedure = normalizeName(procedure.group(1));
                continue;
            }
            if (upper.matches("^END-PROC\\b.*")) {
                currentProcedure = result.getObjectName();
                continue;
            }
            Matcher declaration = INTERFACE.matcher(statement);
            if (declaration.matches()) {
                parameterBlock = true;
                parameterSource = "I".equalsIgnoreCase(declaration.group(1)) ? "DCL_PI" : "DCL_PR";
                parameterOwner = "*N".equalsIgnoreCase(declaration.group(2))
                        ? currentProcedure : normalizeName(declaration.group(2));
                continue;
            }
            if (upper.matches("^END-P[IR]\\b.*")) {
                parameterBlock = false;
                parameterSource = null;
                parameterOwner = null;
                continue;
            }
            if (parameterBlock) addParameter(result, item, statement, parameterSource, parameterOwner, maxFacts);
            // Reused fixed-format PARM and MOVE/MOVEL branches from RaLightSourceParser@5a91d03.
            Matcher parm = Pattern.compile("(?i)^PARM\\s+([\\w#$@.]+)\\s+([\\w#$@.]+)\\s*$").matcher(statement);
            if (parm.matches()) {
                add(result, fact("PARAM", "VARIABLE", normalizeName(parm.group(1)), "PARAMETER",
                        normalizeName(parm.group(2)), parm.group(1), item, statement, "FIXED_PARM", "EXPLICIT"), maxFacts);
                continue;
            }
            Matcher move = Pattern.compile("(?i)^(?:MOVE|MOVEL)\\s+(.+?)\\s+([\\w#$@.]+)\\s*$").matcher(statement);
            if (move.matches()) {
                addExpressionFacts(result, "ASSIGN", move.group(1), "VARIABLE", normalizeName(move.group(2)),
                        item, statement, "FIXED_MOVE", maxFacts);
                continue;
            }
            addCondition(result, item, statement, maxFacts);
            addAssignment(result, item, statement, maxFacts);
            addCallArguments(result, item, statement, maxFacts);
            addOutput(result, item, statement, currentProcedure, maxFacts);
            addQualifiedFields(result, item, statement, maxFacts);
            addStaticSqlFields(result, item, statement, maxFacts);
            addDataWrite(result, item, statement, maxFacts);
        }
        result.getFacts().sort(Comparator.comparingInt(RpglemaSemanticParseResult.Fact::getStartLine)
                .thenComparingInt(RpglemaSemanticParseResult.Fact::getEndLine)
                .thenComparing(RpglemaSemanticParseResult.Fact::getFactType)
                .thenComparing(fact -> value(fact.getSourceName()))
                .thenComparing(fact -> value(fact.getTargetName()))
                .thenComparing(fact -> value(fact.getExpression())));
        for (int index = 0; index < result.getFacts().size(); index++) {
            result.getFacts().get(index).setOrdinal(index + 1);
        }
        return result;
    }

    public String digest(RpglemaSemanticParseResult result) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update((atom(result.getSemanticVersion()) + atom(result.getObjectName())
                    + atom(result.getObjectType()) + atom(result.getLineCount()) + "\n")
                    .getBytes(StandardCharsets.UTF_8));
            for (RpglemaSemanticParseResult.Fact fact : result.getFacts()) {
                String row = atom(fact.getOrdinal()) + atom(fact.getFactType()) + atom(fact.getSourceKind())
                        + atom(fact.getSourceName()) + atom(fact.getTargetKind()) + atom(fact.getTargetName())
                        + atom(fact.getExpression()) + atom(fact.getStartLine()) + atom(fact.getEndLine())
                        + atom(fact.getStatement()) + atom(fact.getEvidenceSource()) + atom(fact.getCertainty());
                digest.update((row + "\n").getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private void addParameter(RpglemaSemanticParseResult result, Statement item, String statement,
                              String evidenceSource, String parameterOwner, int maxFacts) {
        Matcher matcher = PARAMETER.matcher(statement);
        if (!matcher.matches() || matcher.group(1).startsWith("*")) return;
        String name = normalizeName(matcher.group(1));
        add(result, fact("PARAM", "VARIABLE", name, "PARAMETER", parameterOwner + ".PARAM." + name,
                normalizeSpace(matcher.group(2)), item, statement, evidenceSource, "EXPLICIT"), maxFacts);
    }

    private void addCondition(RpglemaSemanticParseResult result, Statement item, String statement, int maxFacts) {
        Matcher matcher = CONDITION.matcher(statement);
        if (!matcher.matches() || matcher.group(2).isBlank()) return;
        addExpressionFacts(result, "CONDITION", matcher.group(2), "CONDITION",
                "CONDITION@" + item.startLine(), item, statement, "RPG_STATEMENT", maxFacts);
    }

    private void addAssignment(RpglemaSemanticParseResult result, Statement item, String statement, int maxFacts) {
        Matcher matcher = ASSIGNMENT.matcher(statement);
        if (!matcher.matches()) return;
        String expression = normalizeSpace(matcher.group(3));
        String operator = matcher.group(2);
        String type = "=".equals(operator) && !isComputation(expression) ? "ASSIGN" : "COMPUTE";
        addExpressionFacts(result, type, expression, "VARIABLE", normalizeName(matcher.group(1)), item, statement,
                "RPG_STATEMENT", maxFacts);
    }

    private void addOutput(RpglemaSemanticParseResult result, Statement item, String statement,
                           String currentProcedure, int maxFacts) {
        Matcher matcher = RETURN.matcher(statement);
        if (!matcher.matches() || matcher.group(1).isBlank()) return;
        addExpressionFacts(result, "OUTPUT", matcher.group(1), "OUTPUT", currentProcedure + ".RETURN",
                item, statement, "RETURN", maxFacts);
    }

    private void addCallArguments(RpglemaSemanticParseResult result, Statement item, String statement,
                                  int maxFacts) {
        // Declaration options such as MAIN(entry) and LIKE(field) are not calls.
        if (statement.matches("(?is)^(?:CTL-OPT|DCL-[A-Z]+|END-[A-Z]+)\\b.*")) return;
        Matcher call = CALL_ARGUMENTS.matcher(statement);
        while (call.find()) {
            String callee = normalizeName(call.group(1));
            if (KEYWORDS.contains(callee)
                    || (call.start(1) > 0 && statement.charAt(call.start(1) - 1) == '%')) continue;
            String[] arguments = call.group(2).split(":", -1);
            for (int index = 0; index < arguments.length; index++) {
                String expression = normalizeSpace(arguments[index]);
                for (String source : identifiers(expression)) {
                    add(result, fact("PARAM", sourceKind(source), source, "CALL_ARGUMENT",
                            callee + ".ARG." + (index + 1), expression, item, statement,
                            "CALL_ARGUMENT", "EXPLICIT"), maxFacts);
                }
            }
        }
    }

    private void addExpressionFacts(RpglemaSemanticParseResult result, String type, String expression,
                                    String targetKind, String targetName, Statement item, String statement,
                                    String evidence, int maxFacts) {
        String normalized = normalizeSpace(expression);
        List<String> sources = identifiers(normalized);
        if (sources.isEmpty()) {
            add(result, fact(type, "LITERAL", "<LITERAL>", targetKind, targetName, normalized,
                    item, statement, evidence, "EXPLICIT"), maxFacts);
            return;
        }
        for (String source : sources) {
            add(result, fact(type, sourceKind(source), source, targetKind, targetName, normalized,
                    item, statement, evidence, "EXPLICIT"), maxFacts);
        }
    }

    private void addQualifiedFields(RpglemaSemanticParseResult result, Statement item, String statement,
                                    int maxFacts) {
        Matcher matcher = QUALIFIED_FIELD.matcher(statement);
        while (matcher.find()) {
            if (matcher.start() > 0 && statement.charAt(matcher.start() - 1) == ':') continue;
            add(result, fact("FILE_FIELD_USE", "QUALIFIER", normalizeName(matcher.group(1)), "FIELD",
                    normalizeName(matcher.group(2)), null, item, statement, "QUALIFIED_REFERENCE", "EXPLICIT"),
                    maxFacts);
        }
    }

    private void addStaticSqlFields(RpglemaSemanticParseResult result, Statement item, String statement,
                                    int maxFacts) {
        Matcher select = SQL_SELECT.matcher(statement);
        if (!select.matches() || select.group(3).toUpperCase(Locale.ROOT).contains(" JOIN ")) return;
        String tail = select.group(3).trim();
        if (!tail.isEmpty() && !tail.toUpperCase(Locale.ROOT).matches("^(WHERE|ORDER|GROUP|HAVING|FETCH)\\b.*")) {
            return;
        }
        String table = normalizeQualified(select.group(2));
        String evidence = select.group(1) + " " + tail;
        evidence = QUALIFIED_FIELD.matcher(evidence).replaceAll(" ");
        LinkedHashSet<String> fields = new LinkedHashSet<>();
        Matcher token = SQL_TOKEN.matcher(evidence.replaceAll("'([^']|'')*'", " "));
        while (token.find()) {
            String name = normalizeName(token.group(1));
            int next = token.end();
            while (next < evidence.length() && Character.isWhitespace(evidence.charAt(next))) next++;
            if (KEYWORDS.contains(name) || name.equals(table) || next < evidence.length()
                    && evidence.charAt(next) == '(') continue;
            fields.add(name);
        }
        for (String field : fields) {
            add(result, fact("FILE_FIELD_USE", "STATIC_OBJECT", table, "FIELD", field, null,
                    item, statement, "STATIC_SINGLE_TABLE_SQL", "EXPLICIT"), maxFacts);
        }
    }

    private void addDataWrite(RpglemaSemanticParseResult result, Statement item, String statement, int maxFacts) {
        Matcher sql = SQL_WRITE.matcher(statement);
        if (sql.matches() && !sql.group(2).startsWith(":")) {
            add(result, fact("DATA_WRITE", null, null, "STATIC_OBJECT", normalizeQualified(sql.group(2)),
                    null, item, statement, "STATIC_SQL", "EXPLICIT"), maxFacts);
            return;
        }
        Matcher rpg = RPG_WRITE.matcher(statement);
        if (rpg.matches()) {
            add(result, fact("DATA_WRITE", null, null, "STATIC_OBJECT", normalizeName(rpg.group(2)),
                    null, item, statement, "RPG_IO_OPERATION", "EXPLICIT"), maxFacts);
        }
    }

    private List<String> identifiers(String expression) {
        String withoutStrings = expression.replaceAll("'([^']|'')*'", " ");
        LinkedHashSet<String> result = new LinkedHashSet<>();
        Matcher matcher = IDENTIFIER.matcher(withoutStrings);
        while (matcher.find()) {
            String name = normalizeName(matcher.group());
            int next = matcher.end();
            while (next < withoutStrings.length() && Character.isWhitespace(withoutStrings.charAt(next))) next++;
            if (KEYWORDS.contains(name) || matcher.start() > 0 && withoutStrings.charAt(matcher.start() - 1) == '%'
                    || matcher.start() > 0 && withoutStrings.charAt(matcher.start() - 1) == '*'
                    && (matcher.start() < 2
                    || !Character.toString(withoutStrings.charAt(matcher.start() - 2)).matches("[\\w$#@]"))
                    || next < withoutStrings.length() && withoutStrings.charAt(next) == '(') continue;
            result.add(name);
        }
        return new ArrayList<>(result);
    }

    private String sourceKind(String source) {
        return source.indexOf('.') >= 0 ? "QUALIFIED_REFERENCE" : "VARIABLE";
    }

    private boolean isComputation(String expression) {
        String withoutLiterals = expression.replaceAll("'([^']|'')*'", " ")
                .replaceAll("(?i)(?<![\\w$#@])\\*[A-Z][A-Z0-9_]*", " ");
        return ARITHMETIC.matcher(withoutLiterals).find();
    }

    private RpglemaSemanticParseResult.Fact fact(String type, String sourceKind, String sourceName,
                                                  String targetKind, String targetName, String expression,
                                                  Statement item, String statement, String evidence, String certainty) {
        return new RpglemaSemanticParseResult.Fact(0, type, sourceKind, sourceName, targetKind, targetName,
                expression, item.startLine(), item.endLine(), normalizeSpace(statement), evidence, certainty);
    }

    private void add(RpglemaSemanticParseResult result, RpglemaSemanticParseResult.Fact fact, int maxFacts) {
        result.getFacts().add(fact);
        if (result.getFacts().size() > maxFacts) throw new FactLimitExceededException();
    }

    private List<Statement> statements(String[] lines) {
        List<Statement> result = new ArrayList<>();
        boolean terminatedSyntax = Arrays.stream(lines).anyMatch(line -> line.indexOf(';') >= 0);
        StringBuilder pending = new StringBuilder();
        int startLine = 0;
        boolean fullyFree = lines.length > 0 && lines[0].trim().equalsIgnoreCase("**FREE");
        boolean freeForm = fullyFree;
        for (int index = 0; index < lines.length; index++) {
            String directive = lines[index].trim();
            if (!fullyFree && directive.equalsIgnoreCase("/FREE")) {
                freeForm = true;
                continue;
            }
            if (!fullyFree && directive.equalsIgnoreCase("/END-FREE")) {
                freeForm = false;
                continue;
            }
            String line = semanticBody(lines[index], freeForm);
            if (line.isBlank() || isComment(line, freeForm)) continue;
            if (!terminatedSyntax || !freeForm && hasFixedPrefix(lines[index])) {
                result.add(new Statement(normalizeSpace(line), index + 1, index + 1));
                continue;
            }
            if (pending.isEmpty()) startLine = index + 1;
            if (!pending.isEmpty()) pending.append(' ');
            pending.append(line.trim());
            int terminator;
            while ((terminator = cn.fleet.app.rpglema.service.analysis.RpglemaSourceText.maskLiterals(pending.toString()).indexOf(";")) >= 0) {
                String statement = pending.substring(0, terminator + 1);
                if (!statement.isBlank()) result.add(new Statement(normalizeSpace(statement), startLine, index + 1));
                pending.delete(0, terminator + 1);
                startLine = pending.toString().isBlank() ? 0 : index + 1;
            }
        }
        if (!pending.toString().isBlank()) result.add(new Statement(normalizeSpace(pending.toString()),
                startLine == 0 ? lines.length : startLine, lines.length));
        return result;
    }

    private String semanticBody(String line, boolean freeForm) {
        if (!freeForm && hasFixedPrefix(line) && (line.charAt(5) == '*' || line.length() > 6 && line.charAt(6) == '*')) return "";
        line = cn.fleet.app.rpglema.service.analysis.RpglemaSourceText.uncomment(line);
        if (!freeForm && hasFixedPrefix(line) && Character.toUpperCase(line.charAt(5)) == 'C') {
            // Use the same fixed-C column boundary as the structural parser. Export/revision
            // annotations after column 80 are not operands, even without a // delimiter.
            return cn.fleet.app.rpglema.service.analysis.RpglemaSourceText.body(line, false);
        }
        return line.trim().startsWith("/") || line.trim().equalsIgnoreCase("**FREE")
                ? "" : line;
    }

    private boolean isComment(String line, boolean freeForm) {
        String trimmed = line.trim();
        return trimmed.startsWith("//") || !freeForm && hasFixedPrefix(line) && line.charAt(5) == '*';
    }

    private boolean hasFixedPrefix(String line) {
        return line.length() > 5 && line.substring(0, 5).matches("[ 0-9]{5}");
    }

    private String[] normalizeLines(String content) {
        return (content == null ? "" : content).replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
    }

    private String stripTerminator(String value) {
        String text = normalizeSpace(value);
        return text.endsWith(";") ? text.substring(0, text.length() - 1).trim() : text;
    }

    private String normalizeObjectName(String value) {
        String name = value == null ? "UNKNOWN" : value.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        int extension = name.indexOf('.');
        return normalizeName(extension > 0 ? name.substring(0, extension) : name);
    }

    private String normalizeName(String value) {
        return value == null ? null : value.toUpperCase(Locale.ROOT);
    }

    private String normalizeQualified(String value) {
        return normalizeName(value).replace('/', '.');
    }

    private String normalizeSpace(String value) {
        return value == null ? null : value.trim().replaceAll("\\s+", " ");
    }

    private String atom(Object value) {
        String text = value == null ? "" : String.valueOf(value);
        return text.length() + ":" + text;
    }

    private static String value(String value) {
        return value == null ? "" : value;
    }

    private record Statement(String text, int startLine, int endLine) {}

    public static final class FactLimitExceededException extends RuntimeException {
        public FactLimitExceededException() { super("semantic fact limit exceeded"); }
    }
}
