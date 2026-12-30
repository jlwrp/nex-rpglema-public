package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.controller.admin.model.vo.*;
import cn.fleet.app.rpglema.controller.admin.model.vo.RpglemaProgramWorkbenchRespVO.Row;
import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceContentRespVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.*;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaSourceParseResultMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.service.analysis.*;
import cn.fleet.app.rpglema.service.source.RpglemaSourceService;
import cn.fleet.framework.common.util.json.JsonUtils;
import cn.fleet.framework.mybatis.core.query.LambdaQueryWrapperX;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.*;
import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.MODEL_RESULT_NOT_EXISTS;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

/** Read-only program navigation over immutable task evidence. No source parsing at query time. */
@Service
public class RpglemaProgramWorkbenchService {
    @Resource private RpglemaModelQueryService models;
    @Resource private RpglemaSourceParseResultMapper snapshots;
    @Resource private RpglemaCopyRelationMapper copies;
    @Resource private RpglemaCallRelationMapper calls;
    @Resource private RpglemaFileAccessRelationMapper accesses;
    @Resource private RpglemaRelationProjectionManifestMapper manifests;
    @Resource private RpglemaSourceService sources;
    @Resource private RpglemaDbFileModelMapper dbFiles;
    private static final int LIMIT = 200_000;

    public RpglemaProgramWorkbenchRespVO page(Long project, Long program, RpglemaProgramWorkbenchReqVO req, Long user) {
        var model = models.getProgram(project, program, req.getTaskId(), user);
        var context = new Context(project, req.getTaskId());
        var root = context.snapshot(model.getSourceFileId());
        if (root == null || !Objects.equals(root.getId(), model.getParseResultId())
                || !Objects.equals(root.getSourceChecksum(), model.getSourceChecksum())) throw exception(MODEL_RESULT_NOT_EXISTS);
        var factsRoot = context.factsOf(root);
        var out = new RpglemaProgramWorkbenchRespVO();
        var rows = new ArrayList<Row>();
        if ("PARAMETERS".equals(req.getKind())) return parameters(context, root, req);
        if ("FILES".equals(req.getKind())) return files(context, root, req);
        if ("STRUCTURE".equals(req.getKind())) {
            addStructure(rows, root, false);
            var parsed = factsRoot;
            out.getCounts().put("procedures", (long) parsed.getProcedures().size());
            if (Set.of("LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(root.getParserVersion()) && !"IDENTIFICATION_ONLY".equals(parsed.getAnalysisScope())
                    && Set.of("RPGLE", "SQLRPGLE").contains(root.getObjectType())) out.getCounts().put("subroutines", (long) parsed.getSubroutines().size());
            else if (!Set.of("LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(root.getParserVersion())) out.setMessage("旧版本未记录子例程，请创建新分析任务；现有过程仍可查看。");
            else out.setMessage("当前源码类型不适用RPG子例程分析。");
            // Closure members carry original member coordinates, never expanded root coordinates.
            if (parsed.getCopyClosure() != null) {
                var visited = new HashSet<Long>();
                for (var member : parsed.getCopyClosure().getMembers()) {
                    if (visited.size() >= 256) { out.setMessage("COPY成员超过展示上限，后续成员未展示"); break; }
                    var snapshot = context.snapshot(member.getSourceId());
                    if (snapshot != null && Objects.equals(snapshot.getSourceChecksum(), member.getSourceChecksum())
                            && visited.add(snapshot.getSourceFileId())) addStructure(rows, snapshot, true);
                }
            }
            out.getCounts().put("imported", rows.stream().filter(Row::isImported).count());
            if ("IDENTIFICATION_ONLY".equals(parsed.getAnalysisScope())) out.setMessage("此资产仅识别符号，不开展调用或读写语义分析。");
        } else {
            if ("IDENTIFICATION_ONLY".equals(factsRoot.getAnalysisScope()) && Set.of("FILES", "CALLS").contains(req.getKind())) {
                out.setAvailable(false); out.setMessage("此资产仅识别符号，未开展调用及文件读写分析。"); return out;
            }
            var manifest = manifests.selectByTaskId(req.getTaskId());
            if (manifest == null || !project.equals(manifest.getProjectId()) || !"COMPLETED".equals(manifest.getProjectionStatus())) {
                out.setAvailable(false); out.setMessage("本任务尚未发布关系结果"); return out;
            }
            if ("CALLS".equals(req.getKind())) {
                var evidence = calls.selectList(new LambdaQueryWrapperX<RpglemaCallRelationDO>()
                        .eq(RpglemaCallRelationDO::getProjectId, project).eq(RpglemaCallRelationDO::getTaskId, req.getTaskId())
                        .eq(RpglemaCallRelationDO::getSourceFileId, root.getSourceFileId()).orderByAsc(RpglemaCallRelationDO::getSourceLine).last("LIMIT 200001"));
                checkSize(evidence);
                for (var e : evidence) {
                    Row row = origin(root, factsRoot.getSourceRelativePath(), e.getSourceLine()); row.setName(e.getExternalName() == null ? e.getCallName() : e.getCallName() + " → " + e.getExternalName());
                    row.setKind("SYSTEM".equals(e.getCallCategory()) ? e.getTargetKind() : e.getTargetProgramId() != null && e.getTargetProgramId().equals(program) ? "LOCAL_PROCEDURE" : e.getCallCategory() == null ? e.getCallType() : e.getCallCategory()); row.setStatus(e.getResolutionStatus());
                    row.setTargetProgramId(e.getTargetProgramId()); row.setTargetSourceFileId(e.getTargetSourceFileId()); row.setTargetChecksum(e.getTargetSourceChecksum());
                    row.setKey(e.getTargetProgramId() != null ? "P:" + e.getTargetProgramId() + ":" + e.getTargetProcedureId() : "SYSTEM".equals(e.getCallCategory()) ? "S:" + e.getTargetKind() + ":" + row.getName() : "U:" + e.getId());
                    row.getOperations().add(e.getCallType()); row.setOpcode(e.getCallType()); context.target(row);
                    if (e.getTargetProcedureId() != null && row.getTargetSourceFileId() != null) {
                        var target = context.snapshot(row.getTargetSourceFileId());
                        String symbol = e.getExternalName() == null ? e.getCallName() : e.getExternalName();
                        if (target != null) context.factsOf(target).getProcedures().stream().filter(p -> "C".equals(target.getObjectType()) ? p.getName().equals(symbol) : p.getName().equalsIgnoreCase(symbol))
                                .findFirst().ifPresent(p -> row.setTargetLine(p.getStartLine()));
                    }
                    rows.add(row);
                }
            } else if ("COPIES".equals(req.getKind())) {
                Long owner = req.getSourceFileId() == null ? root.getSourceFileId() : req.getSourceFileId();
                // A caller may expand only members reachable from this program, not an arbitrary source ID.
                if (!owner.equals(root.getSourceFileId()) && !reachable(context, root.getSourceFileId(), owner)) throw exception(MODEL_RESULT_NOT_EXISTS);
                var current = context.snapshot(owner);
                if (current == null) throw exception(MODEL_RESULT_NOT_EXISTS);
                var diagnostics = context.factsOf(current).getDiagnostics().stream().map(RpglemaLightParseResult.Diagnostic::getCode).filter(code -> code.startsWith("COPY_")).distinct().toList();
                if (!diagnostics.isEmpty()) out.setMessage("COPY依赖未完全确认：" + String.join("、", diagnostics.stream().map(code -> switch (code) {
                    case "COPY_CYCLE" -> "存在循环引用"; case "COPY_CONDITIONAL_UNKNOWN" -> "条件编译结果不确定";
                    case "COPY_TARGET_MISSING" -> "引用成员未提供或不符合引用上下文"; case "COPY_TARGET_AMBIGUOUS" -> "存在同名成员歧义";
                    case "COPY_CLOSURE_LIMIT" -> "依赖展开超过分析上限"; case "COPY_SOURCE_INVALID" -> "依赖源证据不可用";
                    default -> code;
                }).toList()));
                for (var e : context.copyRows(owner)) {
                    Row row = origin(current, context.factsOf(current).getSourceRelativePath(), e.getSourceLine()); row.setName(e.getQualifiedName() == null ? e.getReferenceName() : e.getQualifiedName());
                    row.setKind("COPY"); row.setStatus(e.getResolutionStatus()); row.setKey(e.getTargetSourceFileId() == null ? "U:" + e.getId() : "C:" + e.getTargetSourceFileId());
                    context.factsOf(current).getCopyReferences().stream().filter(ref -> Objects.equals(ref.getLine(), e.getSourceLine())).findFirst()
                            .ifPresent(ref -> row.getOperations().add("FREE".equals(ref.getIncludeSpec()) ? "自由格式" : ref.getIncludeSpec() == null ? "上下文未记录" : ref.getIncludeSpec() + "规格"));
                    row.setTargetSourceFileId(e.getTargetSourceFileId()); row.setTargetChecksum(e.getTargetSourceChecksum()); context.target(row); rows.add(row);
                }
            }
            out.getCounts().put("positions", (long) rows.size());
            if ("CALLS".equals(req.getKind())) {
                out.getCounts().put("externalTargets", rows.stream().filter(r -> !"LOCAL_PROCEDURE".equals(r.getKind()) && (r.getTargetProgramId() != null || "EXTERNAL".equals(r.getStatus())))
                        .map(Row::getKey).distinct().count());
            }
            out.getCounts().put("resolvedTargets", rows.stream().filter(r -> "RESOLVED".equals(r.getStatus())).map(r -> r.getTargetSourceFileId()).filter(Objects::nonNull).distinct().count());
            out.getCounts().put("unresolved", rows.stream().filter(r -> !Set.of("RESOLVED", "EXTERNAL", "DECLARED_ONLY").contains(Objects.toString(r.getStatus(), ""))).count());
        }
        checkSize(rows);
        if ("STRUCTURE".equals(req.getKind())) rows.sort(Comparator.comparing(Row::isImported)
                .thenComparing(Row::getSourcePath, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Row::getStartLine, Comparator.nullsLast(Comparator.naturalOrder())));
        boolean evidence = req.getGroupKey() != null && !req.getGroupKey().isBlank();
        List<Row> view = "STRUCTURE".equals(req.getKind()) || evidence ? rows : group(rows);
        if (evidence) view = view.stream().filter(r -> req.getGroupKey().equals(r.getKey())).toList();
        out.setUnfilteredTotal(view.size());
        String keyword = Objects.toString(req.getKeyword(), "").strip().toUpperCase(Locale.ROOT);
        var filtered = view.stream().filter(r -> keyword.isEmpty() || (r.getName() + " " + r.getSourcePath() + " " + r.getTargetPath()).toUpperCase(Locale.ROOT).contains(keyword))
                .filter(r -> req.getFilter() == null || req.getFilter().isBlank() || req.getFilter().equals(r.getKind()) || req.getFilter().equals(r.getStatus()) || r.getOperations().contains(req.getFilter())).toList();
        out.setTotal(filtered.size());
        int start = (int) Math.min(filtered.size(), ((long) req.getPageNo() - 1) * req.getPageSize());
        out.setList(filtered.subList(start, Math.min(filtered.size(), start + req.getPageSize()))); return out;
    }

    private RpglemaProgramWorkbenchRespVO files(Context c, RpglemaSourceParseResultDO root, RpglemaProgramWorkbenchReqVO req) {
        var out = new RpglemaProgramWorkbenchRespVO();
        var parsed = c.factsOf(root);
        if ("IDENTIFICATION_ONLY".equals(parsed.getAnalysisScope())) { out.setAvailable(false); out.setMessage("此资产未开展文件声明及读写分析。"); return out; }
        var manifest = manifests.selectByTaskId(c.task);
        boolean published = manifest != null && c.project.equals(manifest.getProjectId()) && "COMPLETED".equals(manifest.getProjectionStatus());
        var declarations = new ArrayList<Row>();
        Map<String, List<Row>> usage = new LinkedHashMap<>();
        for (var declaration : parsed.getFileDeclarations()) {
            Row row = origin(root, parsed.getSourceRelativePath(), declaration.getLine());
            row.setName(declaration.getName()); row.setKind("FILE"); row.setKey("FD:" + root.getSourceFileId() + ":" + declaration.getLine());
            row.setOccurrences(0); row.setStatus("UNRESOLVED"); row.setDeclarationForm(declaration.getDeclarationForm());
            row.setFileType(declaration.getFileType()); row.setFileDesignation(declaration.getFileDesignation()); row.setFileAddition(declaration.getFileAddition());
            row.setKeyed(declaration.getKeyed()); row.setDeclaredUsage(declaration.getDeclaredUsage()); row.setUsageStatus(declaration.getUsageStatus()); row.setFileDevice(declaration.getObjectType());
            var definitions = dbFiles.selectList(new LambdaQueryWrapperX<RpglemaDbFileModelDO>()
                    .eq(RpglemaDbFileModelDO::getProjectId, c.project).eq(RpglemaDbFileModelDO::getTaskId, c.task)
                    .eq(RpglemaDbFileModelDO::getObjectName, declaration.getName()).last("LIMIT 2"));
            if (definitions.size() > 1) row.setStatus("AMBIGUOUS");
            else if (definitions.size() == 1) {
                var definition = definitions.getFirst(); var target = c.snapshot(definition.getSourceFileId());
                if (target != null && Objects.equals(target.getId(), definition.getParseResultId()) && Objects.equals(target.getSourceChecksum(), definition.getSourceChecksum())) {
                    row.setTargetDbFileId(definition.getId()); row.setTargetSourceFileId(definition.getSourceFileId()); row.setTargetChecksum(definition.getSourceChecksum());
                    row.setTargetPath(c.factsOf(target).getSourceRelativePath()); row.setStatus("RESOLVED");
                } else row.setStatus("TARGET_UNAVAILABLE");
            }
            declarations.add(row); usage.put(row.getKey(), new ArrayList<>());
        }
        var unmatched = new ArrayList<Row>();
        if (published) {
            var evidence = accesses.selectList(new LambdaQueryWrapperX<RpglemaFileAccessRelationDO>()
                    .eq(RpglemaFileAccessRelationDO::getProjectId, c.project).eq(RpglemaFileAccessRelationDO::getTaskId, c.task)
                    .eq(RpglemaFileAccessRelationDO::getSourceFileId, root.getSourceFileId()).orderByAsc(RpglemaFileAccessRelationDO::getSourceLine).last("LIMIT 200001"));
            checkSize(evidence);
            for (var e : evidence) {
                Row row = origin(root, parsed.getSourceRelativePath(), e.getSourceLine()); row.setName(e.getObjectName()); row.setKind("FILE_USAGE");
                row.setStatus(e.getResolutionStatus()); row.setTargetDbFileId(e.getTargetDbFileId()); row.setTargetSourceFileId(e.getTargetSourceFileId()); row.setTargetChecksum(e.getTargetSourceChecksum());
                row.setOpcode(e.getOperation()); row.setRecordFormat(e.getRecordFormat()); row.getOperations().add(Objects.toString(e.getOperation(), "UNKNOWN")); c.target(row);
                // SQL accesses the database independently of RPG file handles. Keep it visible outside F declarations.
                List<Row> owners = List.of();
                if (!Boolean.TRUE.equals(e.getDynamicFlag()) && !"SQL".equals(e.getAccessDialect())) {
                    owners = declarations.stream().filter(d -> d.getName().equalsIgnoreCase(Objects.toString(e.getObjectName(), ""))).toList();
                    if (owners.isEmpty()) {
                        var renamed = parsed.getFileDeclarations().stream().filter(d -> d.getRecordRenames().stream().anyMatch(n -> n.getRenamedName().equalsIgnoreCase(Objects.toString(e.getObjectName(), "")))).map(RpglemaLightParseResult.FileDeclaration::getLine).toList();
                        owners = declarations.stream().filter(d -> renamed.contains(d.getStartLine())).toList();
                    }
                    if (owners.isEmpty() && row.getTargetDbFileId() != null)
                        owners = declarations.stream().filter(d -> Objects.equals(d.getTargetDbFileId(), row.getTargetDbFileId())).toList();
                }
                if (owners.size() == 1) {
                    var owner = owners.getFirst(); row.setKey(owner.getKey()); usage.get(owner.getKey()).add(row);
                    owner.setOccurrences(owner.getOccurrences() + 1); owner.getOperationCounts().merge(row.getOpcode() == null ? "UNKNOWN" : row.getOpcode(), 1L, Long::sum);
                } else { row.setKey("UNDECLARED"); unmatched.add(row); }
            }
            out.getCounts().put("positions", (long) evidence.size()); out.getCounts().put("unmatched", (long) unmatched.size());
        }
        for (var declaration : declarations) declaration.setOperations(new ArrayList<>(declaration.getOperationCounts().keySet()));
        out.getCounts().put("declarations", (long) declarations.size());
        out.getCounts().put("unresolved", declarations.stream().filter(r -> !"RESOLVED".equals(r.getStatus())).count());
        out.setMessage("按F规格 / DCL-F声明展示；声明能力与实际操作分别列出。" + (!published ? " 本任务尚未发布使用记录。" : "")
                + (!Set.of("LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(root.getParserVersion()) ? " 旧任务未记录I/O/U及A等声明属性，请创建新分析任务。" : ""));
        boolean detail = req.getGroupKey() != null && !req.getGroupKey().isBlank();
        List<Row> rows = detail ? "UNDECLARED".equals(req.getGroupKey()) ? unmatched : usage.getOrDefault(req.getGroupKey(), List.of()) : declarations;
        out.setUnfilteredTotal(rows.size());
        String keyword = Objects.toString(req.getKeyword(), "").strip().toUpperCase(Locale.ROOT);
        var filtered = rows.stream().filter(r -> keyword.isEmpty() || (r.getName() + " " + r.getSourcePath() + " " + r.getTargetPath()).toUpperCase(Locale.ROOT).contains(keyword))
                .filter(r -> req.getFilter() == null || req.getFilter().isBlank() || req.getFilter().equals(r.getStatus()) || r.getOperations().contains(req.getFilter())
                        || Objects.equals(req.getFilter(), r.getFileType()) || "A".equals(req.getFilter()) && Boolean.TRUE.equals(r.getFileAddition())
                        || r.getDeclaredUsage() != null && r.getDeclaredUsage().contains(req.getFilter())).toList();
        out.setTotal(filtered.size()); int start = (int) Math.min(filtered.size(), ((long) req.getPageNo() - 1) * req.getPageSize());
        out.setList(filtered.subList(start, Math.min(filtered.size(), start + req.getPageSize()))); return out;
    }

    private RpglemaProgramWorkbenchRespVO parameters(Context c, RpglemaSourceParseResultDO root, RpglemaProgramWorkbenchReqVO req) {
        var out = new RpglemaProgramWorkbenchRespVO();
        if (!Set.of("LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(root.getParserVersion())) {
            out.setAvailable(false); out.setMessage("旧分析版本未记录入口参数，请创建新分析任务。"); return out;
        }
        var entry = c.factsOf(root).getEntryParameters();
        if (entry == null || "UNSUPPORTED".equals(entry.getStatus())) {
            out.setAvailable(false); out.setMessage("此源码类型暂未分析入口参数。"); return out;
        }
        // Only immutable, checksum-verified COPY members reachable from this root enter the symbol scope.
        var definitions = new ArrayList<RpglemaEntryParameterFacts.Definition>();
        var visited = new HashSet<Long>();
        boolean[] complete = {true};
        var manifest = manifests.selectByTaskId(c.task);
        boolean published = manifest != null && c.project.equals(manifest.getProjectId()) && "COMPLETED".equals(manifest.getProjectionStatus());
        collectParameterDefinitions(c, root, definitions, visited, new HashSet<>(), 0, complete, published);
        if ("NONE".equals(entry.getStatus())) {
            out.setMessage("本源未记录显式入口声明；不据此推断程序一定没有参数。"); return out;
        }
        if (!"FOUND".equals(entry.getStatus())) {
            out.setAvailable(false); out.setMessage("入口声明未唯一确认（" + entry.getStatus() + "），请核对条件编译或声明边界。"); return out;
        }
        out.getCounts().put("parameters", (long) entry.getParameters().size());
        out.setMessage("入口形式：" + entry.getForm() + " · 按声明顺序展示。" + (complete[0] ? "" : " COPY依赖不完整，已找到的属性仅供核对。"));
        var resolver = new RpglemaEntryParameterResolver(definitions, name -> externalParameterDefinitions(c, name), complete[0]);
        var rows = new ArrayList<Row>();
        for (var parameter : entry.getParameters()) {
            var inline = parameter.getDeclaration();
            if (inline != null) annotate(inline, root, c.factsOf(root).getSourceRelativePath());
            var resolved = resolver.parameter(parameter.getName(), parameter.getScope(), inline);
            String key = "PARAM:" + parameter.getOrdinal();
            if (req.getGroupKey() != null && !req.getGroupKey().isBlank()) {
                if (key.equals(req.getGroupKey())) {
                    out.setParameterDefinition(shallow(resolved));
                    flattenParameterFields(rows, resolved.getFields(), "", 0);
                    break;
                }
            } else {
                Row row = origin(root, c.factsOf(root).getSourceRelativePath(), parameter.getLine());
                row.setKey(key); row.setName(parameter.getName()); row.setOrdinal(parameter.getOrdinal());
                row.setKind(resolved.getKind()); row.setStatus(resolved.getStatus()); row.setParameterDefinition(shallow(resolved)); rows.add(row);
            }
        }
        out.setUnfilteredTotal(rows.size());
        String keyword = Objects.toString(req.getKeyword(), "").strip().toUpperCase(Locale.ROOT);
        var filtered = rows.stream().filter(r -> keyword.isEmpty() || (r.getName() + " " + r.getParameterDefinition().getSourcePath()).toUpperCase(Locale.ROOT).contains(keyword))
                .filter(r -> req.getFilter() == null || req.getFilter().isBlank() || req.getFilter().equals(r.getKind()) || req.getFilter().equals(r.getStatus())).toList();
        out.setTotal(filtered.size());
        int start = (int) Math.min(filtered.size(), ((long) req.getPageNo() - 1) * req.getPageSize());
        out.setList(filtered.subList(start, Math.min(filtered.size(), start + req.getPageSize()))); return out;
    }
    private void collectParameterDefinitions(Context c, RpglemaSourceParseResultDO snapshot,
            List<RpglemaEntryParameterFacts.Definition> definitions, Set<Long> visited, Set<Long> path, int depth, boolean[] complete, boolean published) {
        if (depth > 16 || path.contains(snapshot.getSourceFileId()) || visited.size() >= 256) { complete[0] = false; return; }
        if (!visited.add(snapshot.getSourceFileId())) return;
        path.add(snapshot.getSourceFileId());
        var parsed = c.factsOf(snapshot);
        if (!Set.of("LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(snapshot.getParserVersion()) || parsed.getEntryParameters() == null) complete[0] = false;
        else for (var d : parsed.getEntryParameters().getDefinitions()) {
            int used = RpglemaEntryParameterResolver.count(definitions);
            if (used + 1 + RpglemaEntryParameterResolver.count(d.getFields()) > 10000) { complete[0] = false; break; }
            annotate(d, snapshot, parsed.getSourceRelativePath()); definitions.add(d);
        }
        if (parsed.getDiagnostics().stream().anyMatch(d -> d.getCode().startsWith("COPY_"))) complete[0] = false;
        if (!parsed.getCopyReferences().isEmpty()) {
            if (!published) complete[0] = false;
            else {
                var relations = c.copyRows(snapshot.getSourceFileId());
                if (relations.size() != parsed.getCopyReferences().size()) complete[0] = false;
                for (var e : relations) {
                    var target = c.snapshot(e.getTargetSourceFileId());
                    if (!"RESOLVED".equals(e.getResolutionStatus()) || target == null || !Objects.equals(target.getSourceChecksum(), e.getTargetSourceChecksum())) { complete[0] = false; continue; }
                    collectParameterDefinitions(c, target, definitions, visited, path, depth + 1, complete, published);
                }
            }
        }
        path.remove(snapshot.getSourceFileId());
    }
    private List<RpglemaEntryParameterFacts.Definition> externalParameterDefinitions(Context c, String name) {
        // Qualified/format-specific expressions require compiler semantics; never pick a similarly named file.
        if (!name.matches("[A-Z_#$@][A-Z0-9_#$@]*")) return List.of();
        var candidates = dbFiles.selectList(new LambdaQueryWrapperX<RpglemaDbFileModelDO>()
                .eq(RpglemaDbFileModelDO::getProjectId, c.project).eq(RpglemaDbFileModelDO::getTaskId, c.task)
                .eq(RpglemaDbFileModelDO::getObjectName, name).last("LIMIT 2"));
        var result = new ArrayList<RpglemaEntryParameterFacts.Definition>();
        for (var candidate : candidates) {
            var snapshot = c.snapshot(candidate.getSourceFileId());
            if (snapshot == null || !Objects.equals(snapshot.getId(), candidate.getParseResultId()) || !Objects.equals(snapshot.getSourceChecksum(), candidate.getSourceChecksum())) continue;
            var facts = c.factsOf(snapshot);
            if (!"DDS_PF".equals(snapshot.getObjectType()) || facts.getFields().stream().map(RpglemaLightParseResult.DdsField::getRecordFormat).distinct().count() != 1) continue;
            var ds = new RpglemaEntryParameterFacts.Definition(); ds.setName(name); ds.setKind("DS");
            for (var field : facts.getFields()) {
                var d = new RpglemaEntryParameterFacts.Definition(); d.setName(field.getName()); d.setDataType(field.getDataType()); d.setLength(field.getLength());
                d.setScale(field.getDecimalPlaces()); d.setStartLine(field.getLine()); d.setEndLine(field.getLine());
                d.setStatus(field.getDataType() == null ? "UNRESOLVED" : "RESOLVED"); ds.getFields().add(d);
            }
            annotate(ds, snapshot, facts.getSourceRelativePath()); result.add(ds);
        }
        return result;
    }
    private static void annotate(RpglemaEntryParameterFacts.Definition d, RpglemaSourceParseResultDO snapshot, String path) {
        d.setSourceFileId(snapshot.getSourceFileId()); d.setSourceChecksum(snapshot.getSourceChecksum()); d.setSourcePath(path);
        for (var child : d.getFields()) annotate(child, snapshot, path);
    }
    private static RpglemaEntryParameterFacts.Definition shallow(RpglemaEntryParameterFacts.Definition d) {
        return RpglemaEntryParameterResolver.shallow(d);
    }
    private static void flattenParameterFields(List<Row> rows, List<RpglemaEntryParameterFacts.Definition> fields, String prefix, int level) {
        for (var field : fields) {
            Row row = new Row(); row.setName(prefix + field.getName()); row.setKey(row.getName() + ":" + rows.size()); row.setKind(field.getKind()); row.setLevel(level);
            row.setStatus(field.getStatus()); row.setParameterDefinition(shallow(field)); row.setSourceFileId(field.getSourceFileId()); row.setSourcePath(field.getSourcePath()); row.setStartLine(field.getStartLine()); rows.add(row);
            flattenParameterFields(rows, field.getFields(), row.getName() + ".", level + 1);
        }
    }

    public RpglemaSourceContentRespVO content(Long project, Long program, Long task, Long source, Integer start, Integer end, Long user) {
        models.getProgram(project, program, task, user);
        var snapshot = new Context(project, task).snapshot(source);
        if (snapshot == null) throw exception(MODEL_RESULT_NOT_EXISTS);
        return sources.getVerifiedSourceContent(project, source, snapshot.getSourceChecksum(), start, end, user);
    }

    private static void checkSize(List<?> rows) { if (rows.size() > LIMIT) throw exception(MODEL_RESULT_NOT_EXISTS); }
    private static RpglemaLightParseResult facts(RpglemaSourceParseResultDO snapshot) { return JsonUtils.parseObject(snapshot.getResultJson(), RpglemaLightParseResult.class); }
    private static Row origin(RpglemaSourceParseResultDO snapshot, String path, Integer line) {
        Row row = new Row(); row.setSourceFileId(snapshot.getSourceFileId()); row.setSourceChecksum(snapshot.getSourceChecksum());
        row.setSourcePath(path); row.setStartLine(line); row.setOccurrences(1); return row;
    }
    private static void addStructure(List<Row> rows, RpglemaSourceParseResultDO snapshot, boolean imported) {
        var parsed = facts(snapshot);
        for (var p : parsed.getProcedures()) {
            Row row = origin(snapshot, parsed.getSourceRelativePath(), p.getStartLine()); row.setName(p.getName()); row.setKind("IDENTIFICATION_ONLY".equals(parsed.getAnalysisScope()) ? "SYMBOL" : "PROCEDURE");
            row.setEndLine(p.getEndLine()); row.setImported(imported); row.setStatus(p.getEndLine() > p.getStartLine() ? "COMPLETE" : "BOUNDARY_UNKNOWN");
            row.setKey(snapshot.getSourceFileId() + ":P:" + p.getStartLine()); rows.add(row);
        }
        if (Set.of("LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(snapshot.getParserVersion())) for (var p : parsed.getSubroutines()) {
            Row row = origin(snapshot, parsed.getSourceRelativePath(), p.getStartLine()); row.setName(p.getName()); row.setKind("SUBROUTINE"); row.setEndLine(p.getEndLine()); row.setImported(imported);
            row.setStatus(p.getEndLine() == null ? "BOUNDARY_UNKNOWN" : "COMPLETE"); row.setKey(snapshot.getSourceFileId() + ":S:" + p.getStartLine()); rows.add(row);
        }
    }
    static List<Row> group(List<Row> rows) {
        Map<String, Row> groups = new LinkedHashMap<>();
        for (Row row : rows) {
            for (String op : row.getOperations()) row.getOperationCounts().put(op, 1L);
            Row existing = groups.get(row.getKey());
            if (existing == null) { groups.put(row.getKey(), row); continue; }
            existing.setOccurrences(existing.getOccurrences() + 1);
            for (String op : row.getOperations()) if (!existing.getOperations().contains(op)) existing.getOperations().add(op);
            row.getOperationCounts().forEach((op, count) -> existing.getOperationCounts().merge(op, count, Long::sum));
        }
        return new ArrayList<>(groups.values());
    }
    static String operation(String opcode, String type) {
        return switch (Objects.toString(opcode, "").toUpperCase(Locale.ROOT)) {
            case "SETLL", "SETGT" -> "定位";
            case "EXFMT" -> "交互读写";
            case "CHAIN", "READ", "READE", "READP", "READPE", "SELECT", "FETCH" -> "读";
            case "WRITE", "INSERT" -> "写入";
            case "UPDATE" -> "更新";
            case "DELETE" -> "删除";
            case "OPEN" -> "打开";
            case "CLOSE" -> "关闭";
            default -> switch (Objects.toString(type, "")) { case "READ" -> "读"; case "WRITE" -> "写入"; case "UPDATE" -> "更新"; case "DELETE" -> "删除"; default -> "其他/未知"; };
        };
    }
    private boolean reachable(Context c, Long root, Long target) {
        Set<Long> visited = new HashSet<>(); List<Long> level = List.of(root);
        for (int depth = 0; depth <= 16 && !level.isEmpty(); depth++) {
            List<Long> next = new ArrayList<>();
            for (Long source : level) {
                if (!visited.add(source)) continue;
                if (visited.size() > 256) return false;
                if (source.equals(target)) return true;
                for (var e : c.copyRows(source)) if ("RESOLVED".equals(e.getResolutionStatus()) && e.getTargetSourceFileId() != null) next.add(e.getTargetSourceFileId());
            }
            level = next;
        }
        return false;
    }
    private class Context {
        private final Long project, task;
        private final Map<Long, RpglemaSourceParseResultDO> cache = new HashMap<>();
        private final Map<Long, RpglemaLightParseResult> parsed = new HashMap<>();
        RpglemaLightParseResult factsOf(RpglemaSourceParseResultDO snapshot) { return parsed.computeIfAbsent(snapshot.getSourceFileId(), id -> facts(snapshot)); }
        Context(Long project, Long task) { this.project = project; this.task = task; }
        RpglemaSourceParseResultDO snapshot(Long source) {
            if (source == null) return null;
            if (cache.containsKey(source)) return cache.get(source);
            var rows = snapshots.selectList(new LambdaQueryWrapperX<RpglemaSourceParseResultDO>()
                    .eq(RpglemaSourceParseResultDO::getProjectId, project).eq(RpglemaSourceParseResultDO::getTaskId, task)
                    .eq(RpglemaSourceParseResultDO::getSourceFileId, source).last("LIMIT 2"));
            var result = rows.size() == 1 && project.equals(rows.getFirst().getProjectId()) && task.equals(rows.getFirst().getTaskId()) && source.equals(rows.getFirst().getSourceFileId()) && "SUCCESS".equals(rows.getFirst().getParseStatus()) && RpglemaParserSnapshots.valid(rows.getFirst()) ? rows.getFirst() : null;
            cache.put(source, result); return result;
        }
        List<RpglemaCopyRelationDO> copyRows(Long source) {
            var rows = copies.selectList(new LambdaQueryWrapperX<RpglemaCopyRelationDO>()
                    .eq(RpglemaCopyRelationDO::getProjectId, project).eq(RpglemaCopyRelationDO::getTaskId, task)
                    .eq(RpglemaCopyRelationDO::getSourceFileId, source).orderByAsc(RpglemaCopyRelationDO::getSourceLine).last("LIMIT 200001"));
            checkSize(rows); return rows;
        }
        void target(Row row) {
            var snapshot = snapshot(row.getTargetSourceFileId());
            if (snapshot != null && Objects.equals(snapshot.getSourceChecksum(), row.getTargetChecksum()) && "RESOLVED".equals(row.getStatus())) {
                row.setTargetPath(factsOf(snapshot).getSourceRelativePath());
            } else {
                if ("RESOLVED".equals(row.getStatus())) row.setStatus("TARGET_UNAVAILABLE");
                row.setTargetSourceFileId(null); row.setTargetChecksum(null); row.setTargetProgramId(null); row.setTargetDbFileId(null);
            }
        }
    }
}
