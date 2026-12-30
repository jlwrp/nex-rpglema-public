package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.dal.dataobject.source.RpglemaSourceFileDO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.framework.common.util.json.JsonUtils;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Function;

/** Task-local, bounded text closure. Only role evidence is enriched; root facts retain root lines. */
public final class RpglemaCopyContext {
    public record Source(RpglemaSourceFileDO file, String content, RpglemaLightParseResult parsed) {}
    private final Map<String,List<RpglemaSourceFileDO>> filesByName = new HashMap<>();
    private final Function<RpglemaSourceFileDO, Source> reader;
    private final RpglemaLightSourceParser parser;
    private final int maxFacts;
    private final long maxBytes;
    private final Map<Long, Source> cache = new HashMap<>();
    private final Set<Long> invalid = new HashSet<>();
    private long cachedBytes;
    public RpglemaCopyContext(List<RpglemaSourceFileDO> files, Function<RpglemaSourceFileDO, Source> reader,
                              RpglemaLightSourceParser parser, int maxFacts, long maxBytes) {
        for (var file:files) {
            String name=file.getMemberName()==null ? file.getFileName() : file.getMemberName();
            if (name!=null) filesByName.computeIfAbsent(name.replaceFirst("\\.[^.]+$", "").toUpperCase(Locale.ROOT),k->new ArrayList<>()).add(file);
        }
        this.reader = reader; this.parser = parser;
        this.maxFacts = maxFacts; this.maxBytes = maxBytes;
    }
    private Source load(RpglemaSourceFileDO file) {
        if (invalid.contains(file.getId())) return null;
        if (cache.containsKey(file.getId())) return cache.get(file.getId());
        try {
            Source source = reader.apply(file);
            if (source == null || source.parsed().getDiagnosticCount() != 0
                    || cache.size() >= 2048 || cachedBytes + source.content().getBytes(StandardCharsets.UTF_8).length > 64L * 1024 * 1024) {
                invalid.add(file.getId()); return null;
            }
            cachedBytes += source.content().getBytes(StandardCharsets.UTF_8).length;
            cache.put(file.getId(), source); return source;
        } catch (RuntimeException error) { invalid.add(file.getId()); return null; }
    }
    public void enhance(RpglemaSourceFileDO root, RpglemaLightParseResult result, String originalContent) {
        if (result.getCopyReferences().isEmpty()) return;
        try {
            Source source = load(root);
            if (source == null || !source.content().equals(originalContent)) throw new ClosureFailure("COPY_SOURCE_INVALID");
            var state = new Expansion();
            expand(source, state, new LinkedHashSet<>(), 0);
            var evidence = state.evidence;
            evidence.setExpandedDigest(hash(state.text.toString().getBytes(StandardCharsets.UTF_8)));
            evidence.setExpandedLineCount(state.lines);
            result.setCopyClosure(evidence);
            if (Set.of("LIGHT-4", "LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(result.getParserVersion())) {
                for (var member:evidence.getMembers()) {
                    var included=cache.get(member.getSourceId());
                    if(included!=null) for(var p:included.parsed().getPrototypes()) {
                        var imported=new RpglemaLightParseResult.Prototype(p.getName(),p.getBinding(),p.getExternalName(),p.getLine(),included.file().getRelativePath());
                        boolean present=result.getPrototypes().stream().anyMatch(x -> x.equals(imported));
                        if(!present)result.getPrototypes().add(imported);
                    }
                }
                RpglemaAssetFacts.bindCalls(originalContent,result);
                if(result.factCount()>maxFacts)throw new RpglemaLightSourceParser.FactLimitExceededException();
            }
            if (!result.isProgramModelEligible() && Boolean.TRUE.equals(result.getMainFlowPresent())
                    && "FRAGMENT".equals(result.getModelRole())) {
                var expanded = parser.parse(result.getObjectType(), result.getObjectName(), state.text.toString(), maxFacts);
                if (expanded.getDiagnosticCount() == 0 && expanded.isProgramModelEligible()) {
                    result.setModelRole(expanded.getModelRole()); result.setSourceRole("CODE");
                    result.setModelEvidence("COPY_CLOSURE_" + expanded.getModelEvidence());
                }
            }
        } catch (ClosureFailure error) {
            int line = error.line > 0 ? error.line : result.getCopyReferences().getFirst().getLine();
            result.diagnostic(error.code, line);
            if (java.util.Set.of("LIGHT-11", "LIGHT-12").contains(java.util.Objects.toString(result.getParserVersion(), "")) && !result.getDiagnostics().isEmpty()) {
                result.getDiagnostics().getLast().setMessage(error.code + " | "
                        + (error.path == null ? root.getRelativePath() : error.path) + ":" + line
                        + (error.reference == null ? "" : " | COPY " + error.reference));
            }
        }
        catch (RpglemaLightSourceParser.FactLimitExceededException error) {
            result.diagnostic("COPY_CLOSURE_LIMIT", result.getCopyReferences().getFirst().getLine());
        }
    }
    private void expand(Source source, Expansion state, Set<Long> ancestors, int depth) {
        if (depth > 16 || state.evidence.getMembers().size() > 256) throw new ClosureFailure("COPY_CLOSURE_LIMIT");
        Long id = source.file().getId();
        if (!ancestors.add(id)) throw new ClosureFailure("COPY_CYCLE");
        var refs = new HashMap<Integer, RpglemaLightParseResult.Reference>();
        source.parsed().getCopyReferences().forEach(r -> refs.put(r.getLine(), r));
        String[] lines = source.content().replace("\r\n", "\n").replace('\r','\n').split("\n", -1);
        for (int i = 0; i < RpglemaSourceText.lineCount(lines); i++) {
            String code = RpglemaSourceText.body(lines[i], false).stripLeading().toUpperCase(Locale.ROOT);
            if (code.matches("^/(?:IF|ELSE|ELSEIF|ENDIF|DEFINE|UNDEFINE)\\b.*")) {
                int emptyEnd = "LIGHT-12".equals(source.parsed().getParserVersion()) ? emptyConditionalEnd(lines, i) : -1;
                if (emptyEnd >= 0) {
                    for (int j = i; j <= emptyEnd; j++) append(source, j + 1, lines[j], state);
                    i = emptyEnd;
                    continue;
                }
                throw new ClosureFailure("COPY_CONDITIONAL_UNKNOWN", source.file().getRelativePath(), i + 1, null);
            }
            var ref = refs.get(i + 1);
            if (ref != null) {
                List<Source> candidates = new ArrayList<>();
                for (var file : filesByName.getOrDefault(ref.getName(),List.of())) {
                    if (!Objects.equals(file.getProjectId(), source.file().getProjectId())) continue;
                    Source candidate = load(file);
                    if (candidate != null && RpglemaCopyResolver.matches(ref, candidate.parsed())) candidates.add(candidate);
                }
                candidates = RpglemaCopyResolver.select(ref, candidates, Source::parsed, source.parsed().getParserVersion());
                if (candidates.size() != 1) throw new ClosureFailure(candidates.isEmpty() ? "COPY_TARGET_MISSING" : "COPY_TARGET_AMBIGUOUS",
                        source.file().getRelativePath(), i + 1, ref.getName());
                Source target = candidates.getFirst();
                if (state.evidence.getMembers().size() >= 256) throw new ClosureFailure("COPY_CLOSURE_LIMIT");
                state.evidence.getMembers().add(new RpglemaLightParseResult.CopyMember(id, i + 1,
                        ref.getIncludeSpec(), target.file().getId(), target.file().getRelativePath(), target.file().getChecksum()));
                expand(target, state, ancestors, depth + 1);
            } else append(source, i + 1, lines[i], state);
        }
        ancestors.remove(id);
    }
    /** An empty, syntactically recognized guard has no effect under either branch value. */
    private static int emptyConditionalEnd(String[] lines, int start) {
        String condition = RpglemaSourceText.body(lines[start], false).strip().toUpperCase(Locale.ROOT);
        if (!condition.matches("^/IF\\s+(?:NOT\\s+)?DEFINED\\s*\\([\\w#$@*]+\\)\\s*$")) return -1;
        for (int i = start + 1; i < lines.length; i++) {
            String code = RpglemaSourceText.body(lines[i], false).strip();
            if (code.isEmpty()) continue;
            return code.equalsIgnoreCase("/ENDIF") ? i : -1;
        }
        return -1;
    }
    private void append(Source source, int line, String text, Expansion state) {
        state.bytes += text.getBytes(StandardCharsets.UTF_8).length + 1;
        if (state.bytes > maxBytes || state.lines >= 100_000) throw new ClosureFailure("COPY_CLOSURE_LIMIT");
        var segments = state.evidence.getSegments();
        var last = segments.isEmpty() ? null : segments.getLast();
        if (last != null && Objects.equals(last.getSourceId(), source.file().getId())
                && last.getSourceStartLine() + last.getLineCount() == line
                && last.getExpandedStartLine() + last.getLineCount() == state.lines + 1) last.setLineCount(last.getLineCount() + 1);
        else segments.add(new RpglemaLightParseResult.SourceSegment(source.file().getId(), source.file().getChecksum(), line, state.lines + 1, 1));
        state.text.append(text).append('\n'); state.lines++;
    }
    public static String hash(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (Exception error) { throw new IllegalStateException(error); }
    }
    public static final class ProofValidator {
        private final Map<Long,RpglemaSourceParseResultDO> rows = new HashMap<>();
        private final Map<Long,RpglemaLightParseResult> facts = new HashMap<>();
        private final Set<Long> invalid = new HashSet<>();
        private final Map<String,List<Long>> names = new HashMap<>();
        public ProofValidator(List<RpglemaSourceParseResultDO> snapshots) {
            for (var row:snapshots) if ("SUCCESS".equals(row.getParseStatus())) {
                if (rows.put(row.getSourceFileId(),row)!=null) invalid.add(row.getSourceFileId());
                names.computeIfAbsent(row.getObjectName(),k->new ArrayList<>()).add(row.getSourceFileId());
            }
        }
        private RpglemaLightParseResult get(RpglemaSourceParseResultDO root, Long id) {
            var row=rows.get(id);
            if (row==null || invalid.contains(id) || !Objects.equals(root.getTaskId(),row.getTaskId())
                    || !Objects.equals(root.getProjectId(),row.getProjectId())) return null;
            if (facts.containsKey(id)) return facts.get(id);
            if (!RpglemaParserSnapshots.valid(row)) { invalid.add(id); return null; }
            var value=JsonUtils.parseObject(row.getResultJson(),RpglemaLightParseResult.class);
            facts.put(id,value); return value;
        }
        public boolean valid(RpglemaSourceParseResultDO root) {
        try {
            var parsed = JsonUtils.parseObject(root.getResultJson(), RpglemaLightParseResult.class);
            var proof = parsed.getCopyClosure();
            if (proof == null) return parsed.getModelEvidence()==null || !parsed.getModelEvidence().startsWith("COPY_CLOSURE_");
            if (parsed.getModelEvidence()!=null && parsed.getModelEvidence().startsWith("COPY_CLOSURE_")
                    && (!Boolean.TRUE.equals(parsed.getMainFlowPresent()) || !parsed.isProgramModelEligible())) return false;
            if (!"COPY-CONTEXT-1".equals(proof.getVersion()) || proof.getExpandedDigest() == null
                    || !proof.getExpandedDigest().matches("[a-f0-9]{64}") || proof.getExpandedLineCount() > 100_000
                    || proof.getExpandedLineCount() < 0 || proof.getMembers() == null || proof.getSegments() == null
                    || proof.getMembers().size() > 256 || proof.getSegments().size() > 513) return false;
            for (var member : proof.getMembers()) {
                var owner = rows.get(member.getOwnerSourceId()); var target = rows.get(member.getSourceId());
                if (owner == null || target == null || !Objects.equals(member.getSourceChecksum(), target.getSourceChecksum())) return false;
                var ownerFacts = get(root,member.getOwnerSourceId()); var targetFacts = get(root,member.getSourceId());
                if (ownerFacts==null || targetFacts==null) return false;
                if (!Objects.equals(member.getSourcePath(),targetFacts.getSourceRelativePath())) return false;
                var matching=ownerFacts.getCopyReferences().stream().filter(ref -> ref.getLine() == member.getIncludeLine()
                        && Objects.equals(ref.getIncludeSpec(),member.getIncludeSpec()) && RpglemaCopyResolver.matches(ref,targetFacts)).toList();
                if (matching.size()!=1) return false;
                var candidates = names.getOrDefault(matching.getFirst().getName(),List.of()).stream()
                        .map(id->get(root,id)).filter(Objects::nonNull).toList();
                var selected = RpglemaCopyResolver.select(matching.getFirst(), candidates, f -> f, owner.getParserVersion());
                if (selected.size()!=1 || selected.getFirst()!=targetFacts) return false;
            }
            for (var ref : parsed.getCopyReferences()) if (proof.getMembers().stream().noneMatch(m ->
                    Objects.equals(root.getSourceFileId(),m.getOwnerSourceId()) && m.getIncludeLine()==ref.getLine())) return false;
            var reachable=new HashSet<Long>();
            if (!graphValid(root,root.getSourceFileId(),proof,new HashSet<>(),reachable,0)) return false;
            if (proof.getMembers().stream().anyMatch(m->!reachable.contains(m.getOwnerSourceId()) || !reachable.contains(m.getSourceId()))) return false;
            int next = 1;
            for (var segment : proof.getSegments()) {
                var target = rows.get(segment.getSourceId());
                if (target == null || !Objects.equals(segment.getSourceChecksum(),target.getSourceChecksum())) return false;
                var sourceFacts = get(root,segment.getSourceId());
                if (sourceFacts==null || !reachable.contains(segment.getSourceId()) || segment.getExpandedStartLine()!=next || segment.getLineCount()<=0 || segment.getSourceStartLine()<1
                        || (long)segment.getSourceStartLine()+segment.getLineCount()-1>sourceFacts.getLineCount()) return false;
                next += segment.getLineCount();
            }
            return next-1 == proof.getExpandedLineCount();
        } catch (Exception error) { return false; }
        }
        private boolean graphValid(RpglemaSourceParseResultDO root,Long id,RpglemaLightParseResult.CopyClosure proof,
                                   Set<Long> ancestors,Set<Long> reachable,int depth) {
            if (depth>16 || !ancestors.add(id)) return false;
            reachable.add(id);var value=get(root,id);
            if (value==null) return false;
            for (var ref:value.getCopyReferences()) {
                var edges=proof.getMembers().stream().filter(m->Objects.equals(id,m.getOwnerSourceId()) && m.getIncludeLine()==ref.getLine())
                        .map(RpglemaLightParseResult.CopyMember::getSourceId).distinct().toList();
                if (edges.size()!=1 || !graphValid(root,edges.getFirst(),proof,ancestors,reachable,depth+1)) return false;
            }
            ancestors.remove(id);return true;
        }
    }
    private static final class Expansion {
        final StringBuilder text = new StringBuilder();
        final RpglemaLightParseResult.CopyClosure evidence = new RpglemaLightParseResult.CopyClosure();
        int lines; long bytes;
    }
    private static final class ClosureFailure extends RuntimeException {
        final String code; final String path; final int line; final String reference;
        ClosureFailure(String code) { this(code, null, 0, null); }
        ClosureFailure(String code, String path, int line, String reference) {
            this.code = code; this.path = path; this.line = line; this.reference = reference;
        }
    }
}
