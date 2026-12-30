package cn.fleet.app.rpglema.service.relation;

import cn.fleet.app.rpglema.controller.admin.relation.vo.*;
import cn.fleet.app.rpglema.controller.admin.relation.vo.RpglemaDependencyResultRespVO.*;
import cn.fleet.app.rpglema.controller.admin.source.vo.RpglemaSourceContentRespVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.*;
import cn.fleet.app.rpglema.dal.mysql.model.*;
import cn.fleet.app.rpglema.dal.mysql.relation.*;
import cn.fleet.app.rpglema.service.analysis.RpglemaLightParseResult;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import cn.fleet.app.rpglema.service.source.RpglemaSourceService;
import cn.fleet.framework.common.pojo.PageResult;
import cn.fleet.framework.common.util.json.JsonUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import java.util.*;
import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.RELATION_RESULT_NOT_EXISTS;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

/** Read-only, task-scoped object dependency analysis. Never resolves targets by name. */
@Service
public class RpglemaDependencyService {
    @Resource private RpglemaProjectService projectService;
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaRelationProjectionManifestMapper manifestMapper;
    @Resource private RpglemaSourceParseResultMapper parseMapper;
    @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper;
    @Resource private RpglemaCopyRelationMapper copyMapper;
    @Resource private RpglemaCallRelationMapper callMapper;
    @Resource private RpglemaFileAccessRelationMapper accessMapper;
    @Resource private RpglemaDbFileRelationMapper dbRelationMapper;
    @Resource private RpglemaSourceService sourceService;
    private static final int EDGE_LIMIT = 5000;

    private static class Graph {
        final Map<String, Node> nodes = new LinkedHashMap<>();
        final Map<Long, RpglemaSourceParseResultDO> snapshots = new LinkedHashMap<>();
        final Map<Long, RpglemaLightParseResult> facts = new LinkedHashMap<>();
        final Map<Long, String> sourceKeys = new HashMap<>();
        final Set<Long> copySources = new HashSet<>();
        final List<Edge> edges = new ArrayList<>();
        final Set<String> warnings = new LinkedHashSet<>();
    }

    public PageResult<Node> objects(Long project, Long task, String type, String keyword, int page, Long user) {
        Graph graph = load(project, task, user);
        String search = keyword.trim().toLowerCase(Locale.ROOT);
        List<Node> nodes = graph.nodes.values().stream()
                .filter(n -> type.equals(n.type()) || "COPY".equals(type) && graph.copySources.contains(n.sourceFileId()))
                .filter(n -> (n.name() + " " + n.sourcePath()).toLowerCase(Locale.ROOT).contains(search))
                .sorted(Comparator.comparing(Node::name).thenComparing(Node::key)).toList();
        return new PageResult<>(nodes.stream().skip((long) (page - 1) * 50).limit(50).toList(), (long) nodes.size());
    }

    public RpglemaDependencyResultRespVO query(Long project, RpglemaDependencyReqVO request, Long user) {
        Graph graph = load(project, request.getTaskId(), user);
        String root = request.getRootKey();
        if (!graph.nodes.containsKey(root)) throw exception(RELATION_RESULT_NOT_EXISTS);
        boolean reverse = "REVERSE".equals(request.getDirection());
        Map<String, List<Edge>> adjacency = new HashMap<>();
        for (Edge edge : graph.edges)
            adjacency.computeIfAbsent(reverse ? edge.target() : edge.source(), k -> new ArrayList<>()).add(edge);
        Map<String, Reach> reached = new LinkedHashMap<>();
        reached.put(root, new Reach(root, 0, List.of()));
        ArrayDeque<String> queue = new ArrayDeque<>(); queue.add(root);
        Map<String, Edge> edges = new LinkedHashMap<>();
        boolean depthLimited = false, nodeLimited = false, edgeLimited = false;
        while (!queue.isEmpty()) {
            String current = queue.remove(); Reach previous = reached.get(current);
            for (Edge edge : adjacency.getOrDefault(current, List.of())) {
                String next = reverse ? edge.source() : edge.target();
                if (previous.distance() >= request.getDepth()) {
                    if (!reached.containsKey(next)) depthLimited = true;
                    else if (edges.size() < EDGE_LIMIT) edges.putIfAbsent(edge.key(), edge);
                    else edgeLimited = true;
                    continue;
                }
                if (!edges.containsKey(edge.key()) && edges.size() >= EDGE_LIMIT) { edgeLimited = true; continue; }
                if (!reached.containsKey(next)) {
                    if (reached.size() >= request.getNodeLimit()) { nodeLimited = true; continue; }
                    List<String> path = new ArrayList<>(previous.path()); path.add(edge.key());
                    reached.put(next, new Reach(next, previous.distance() + 1, List.copyOf(path))); queue.add(next);
                }
                edges.put(edge.key(), edge);
            }
        }
        List<Node> nodes = reached.keySet().stream().map(graph.nodes::get).toList();
        return new RpglemaDependencyResultRespVO(request.getTaskId(), request.getDirection(), nodes,
                List.copyOf(edges.values()), List.copyOf(reached.values()), depthLimited, nodeLimited,
                edgeLimited, hasCycle(reached.keySet(), edges.values()), List.copyOf(graph.warnings));
    }

    public RpglemaSourceContentRespVO source(Long project, Long task, Long source, int line, Long user) {
        requireTask(project, task, user);
        var snapshot = parseMapper.selectListByTaskId(task).stream()
                .filter(s -> scoped(project, task, s.getProjectId(), s.getTaskId()) && source.equals(s.getSourceFileId()))
                .findFirst().orElseThrow(() -> exception(RELATION_RESULT_NOT_EXISTS));
        int start = Math.max(1, line - 5);
        return sourceService.getVerifiedSourceContent(project, source, snapshot.getSourceChecksum(),
                start, (int) Math.min(Integer.MAX_VALUE, (long) line + 15), user);
    }

    private Graph load(Long project, Long task, Long user) {
        String status = requireTask(project, task, user);
        Graph graph = new Graph();
        if ("PARTIAL".equals(status)) graph.warnings.add("当前任务部分完成，依赖与影响范围可能不完整。");
        for (var s : parseMapper.selectListByTaskId(task)) {
            if (!scoped(project, task, s.getProjectId(), s.getTaskId())) continue;
            graph.snapshots.put(s.getSourceFileId(), s);
            String path = "", role = "SOURCE";
            try {
                var facts = JsonUtils.parseObject(s.getResultJson(), RpglemaLightParseResult.class);
                if (facts != null) {
                    graph.facts.put(s.getSourceFileId(), facts);
                    path = Objects.toString(facts.getSourceRelativePath(), "");
                    if ("COPY_MEMBER".equals(facts.getSourceRole()) || "COPY".equals(s.getObjectType())) role = "COPY";
                }
            } catch (RuntimeException invalid) { graph.warnings.add("部分历史快照信息不可读，路径或对象分类可能缺失。"); }
            if ("COPY".equals(role)) graph.copySources.add(s.getSourceFileId());
            String key = "SOURCE:" + s.getSourceFileId();
            graph.sourceKeys.put(s.getSourceFileId(), key);
            graph.nodes.put(key, new Node(key, role, s.getSourceFileId(), s.getSourceFileId(),
                    Objects.toString(s.getObjectName(), "名称未记录"), path, s.getParseStatus()));
        }
        for (var p : programMapper.selectListByTaskId(task)) {
            if (!scoped(project, task, p.getProjectId(), p.getTaskId()) || !graph.snapshots.containsKey(p.getSourceFileId())) continue;
            replaceNode(graph, "PROGRAM:" + p.getId(), "PROGRAM", p.getId(), p.getSourceFileId(), p.getProgramName());
        }
        var files = dbFileMapper.selectListByTaskId(task).stream()
                .filter(f -> scoped(project, task, f.getProjectId(), f.getTaskId()) && graph.snapshots.containsKey(f.getSourceFileId())).toList();
        for (var f : files) {
            if (!scoped(project, task, f.getProjectId(), f.getTaskId()) || !graph.snapshots.containsKey(f.getSourceFileId())) continue;
            replaceNode(graph, "DB_FILE:" + f.getId(), "DB_FILE", f.getId(), f.getSourceFileId(), f.getObjectName());
        }
        // Match the program workbench's declaration view: only a unique same-task
        // definition with matching snapshot provenance can be a declared dependency.
        for (var entry : graph.facts.entrySet()) {
            var facts = entry.getValue();
            if ("IDENTIFICATION_ONLY".equals(facts.getAnalysisScope()) || facts.getFileDeclarations() == null) continue;
            int ordinal = 0;
            for (var declaration : facts.getFileDeclarations()) {
                ordinal++;
                var definitions = files.stream().filter(f -> !Set.of("PRTF", "DSPF").contains(Objects.toString(declaration.getObjectType(), ""))
                        && Objects.equals(f.getObjectName(), declaration.getName())).toList();
                String target = null, resolution = definitions.size() > 1 ? "AMBIGUOUS" : "UNRESOLVED";
                if (definitions.size() == 1) {
                    var f = definitions.getFirst();
                    if (evidence(graph, f.getSourceFileId(), f.getParseResultId(), f.getSourceChecksum())) {
                        target = known(graph, "DB_FILE:" + f.getId()); resolution = "RESOLVED";
                    } else resolution = "EVIDENCE_MISSING";
                }
                add(graph, "DECLARATION:" + entry.getKey() + ":" + ordinal,
                        graph.sourceKeys.get(entry.getKey()), target, "FILE_DECLARATION", declaration.getDeclarationForm(),
                        resolution, entry.getKey(), declaration.getLine(), declaration.getName());
            }
        }
        for (var r : copyMapper.selectListByTaskId(task)) {
            if (!scoped(project, task, r.getProjectId(), r.getTaskId())
                    || !evidence(graph, r.getSourceFileId(), r.getParseResultId(), r.getSourceChecksum())) continue;
            String target = null;
            if ("RESOLVED".equals(r.getResolutionStatus())
                    && evidence(graph, r.getTargetSourceFileId(), r.getTargetParseResultId(), r.getTargetSourceChecksum())) {
                target = graph.sourceKeys.get(r.getTargetSourceFileId()); graph.copySources.add(r.getTargetSourceFileId());
            }
            add(graph, "COPY:" + r.getId(), graph.sourceKeys.get(r.getSourceFileId()), target,
                    "COPY", r.getQualifiedName() == null ? r.getReferenceName() : r.getQualifiedName(),
                    r.getResolutionStatus(), r.getSourceFileId(), r.getSourceLine(), r.getReferenceName());
        }
        for (var r : callMapper.selectListByTaskId(task)) {
            if (!scoped(project, task, r.getProjectId(), r.getTaskId())
                    || !evidence(graph, r.getSourceFileId(), r.getParseResultId(), r.getSourceChecksum())) continue;
            String target = null;
            if ("RESOLVED".equals(r.getResolutionStatus()) && !"DYNAMIC".equals(r.getCallType())
                    && evidence(graph, r.getTargetSourceFileId(), r.getTargetParseResultId(), r.getTargetSourceChecksum())) {
                target = target(graph, "PROGRAM:" + r.getTargetProgramId(), r.getTargetSourceFileId());
                if (target == null && r.getTargetProcedureId() != null) target = graph.sourceKeys.get(r.getTargetSourceFileId());
            }
            String resolution = "DYNAMIC".equals(r.getCallType()) ? "DYNAMIC" : r.getResolutionStatus();
            if ("SYSTEM".equals(r.getCallCategory()) && "EXTERNAL".equals(r.getResolutionStatus())) resolution = "EXTERNAL";
            add(graph, "CALL:" + r.getId(), graph.sourceKeys.get(r.getSourceFileId()), target,
                    "CALL", r.getCallType(), resolution, r.getSourceFileId(), r.getSourceLine(),
                    r.getExternalName() == null ? r.getCallName() : r.getExternalName());
        }
        for (var r : accessMapper.selectListByTaskId(task)) {
            if (!scoped(project, task, r.getProjectId(), r.getTaskId())
                    || !evidence(graph, r.getSourceFileId(), r.getParseResultId(), r.getSourceChecksum())) continue;
            String target = "RESOLVED".equals(r.getResolutionStatus()) && !Boolean.TRUE.equals(r.getDynamicFlag())
                    && evidence(graph, r.getTargetSourceFileId(), r.getTargetParseResultId(), r.getTargetSourceChecksum())
                    ? target(graph, "DB_FILE:" + r.getTargetDbFileId(), r.getTargetSourceFileId()) : null;
            add(graph, "ACCESS:" + r.getId(), graph.sourceKeys.get(r.getSourceFileId()), target,
                    "DATA_ACCESS", r.getOperation() == null ? r.getAccessType() : r.getOperation(), r.getResolutionStatus(),
                    r.getSourceFileId(), r.getSourceLine(), r.getObjectName());
        }
        for (var r : dbRelationMapper.selectListByTaskId(task)) {
            if (!scoped(project, task, r.getProjectId(), r.getTaskId())
                    || !evidence(graph, r.getSourceFileId(), r.getParseResultId(), r.getSourceChecksum())) continue;
            String target = "RESOLVED".equals(r.getResolutionStatus())
                    && evidence(graph, r.getTargetSourceFileId(), r.getTargetParseResultId(), r.getTargetSourceChecksum())
                    ? target(graph, "DB_FILE:" + r.getTargetDbFileId(), r.getTargetSourceFileId()) : null;
            add(graph, "DB:" + r.getId(), graph.sourceKeys.get(r.getSourceFileId()), target,
                    "DB_FILE_RELATION", r.getRelationType(), r.getResolutionStatus(), r.getSourceFileId(), r.getSourceLine(), r.getReferenceName());
        }
        for (Long source : graph.copySources) {
            String key = graph.sourceKeys.get(source); Node n = graph.nodes.get(key);
            if (n != null && "SOURCE".equals(n.type())) graph.nodes.put(key,
                    new Node(key, "COPY", n.objectId(), n.sourceFileId(), n.name(), n.sourcePath(), n.status()));
        }
        graph.edges.sort(Comparator.comparing(Edge::key));
        return graph;
    }

    private String requireTask(Long project, Long task, Long user) {
        projectService.getProject(project, user);
        var value = taskMapper.selectById(task); var manifest = manifestMapper.selectByTaskId(task);
        if (value == null || !project.equals(value.getProjectId())
                || !("SUCCESS".equals(value.getTaskStatus()) || "PARTIAL".equals(value.getTaskStatus()))
                || manifest == null || !project.equals(manifest.getProjectId()) || !"COMPLETED".equals(manifest.getProjectionStatus()))
            throw exception(RELATION_RESULT_NOT_EXISTS);
        return value.getTaskStatus();
    }
    private static boolean scoped(Long project, Long task, Long actualProject, Long actualTask) {
        return project.equals(actualProject) && task.equals(actualTask);
    }
    private static boolean evidence(Graph g, Long source, Long parseId, String checksum) {
        var s = g.snapshots.get(source);
        boolean valid = s != null && parseId != null && checksum != null
                && parseId.equals(s.getId()) && checksum.equals(s.getSourceChecksum());
        if (!valid) g.warnings.add("存在缺失或不匹配的快照证据，相关关系未继续关联；结果可能不完整。");
        return valid;
    }
    private static void replaceNode(Graph g, String key, String type, Long id, Long source, String name) {
        Node old = g.nodes.remove(g.sourceKeys.get(source));
        g.sourceKeys.put(source, key);
        g.nodes.put(key, new Node(key, type, id, source, name, old.sourcePath(), old.status()));
    }
    private static String known(Graph g, String key) { return g.nodes.containsKey(key) ? key : null; }
    private static String target(Graph g, String key, Long source) {
        Node value = g.nodes.get(key);
        return value != null && Objects.equals(source, value.sourceFileId()) ? key : null;
    }
    private static void add(Graph g, String key, String source, String target, String type, String operation,
            String status, Long sourceId, Integer line, String reference) {
        if (source == null) { g.warnings.add("部分关系缺少来源对象，结果可能不完整。"); return; }
        if (target == null) {
            target = "UNKNOWN:" + key;
            if ("RESOLVED".equals(status)) { status = "EVIDENCE_MISSING"; g.warnings.add("部分已解析关系缺少同任务目标，未继续追踪。"); }
            g.nodes.put(target, new Node(target, "EXTERNAL".equals(status) ? "EXTERNAL" : "UNKNOWN", null,
                    null, Objects.toString(reference, "目标未记录"), "", status));
        }
        Node owner = g.nodes.get(source);
        g.edges.add(new Edge(key, source, target, type, operation, status, sourceId, owner.sourcePath(), line));
    }
    private static boolean hasCycle(Set<String> nodes, Collection<Edge> edges) {
        Map<String, Integer> incoming = new HashMap<>(); Map<String, List<String>> next = new HashMap<>();
        nodes.forEach(k -> incoming.put(k, 0));
        for (Edge e : edges) { incoming.merge(e.target(), 1, Integer::sum); next.computeIfAbsent(e.source(), k -> new ArrayList<>()).add(e.target()); }
        ArrayDeque<String> queue = new ArrayDeque<>(); incoming.forEach((k, v) -> { if (v == 0) queue.add(k); });
        int removed = 0;
        while (!queue.isEmpty()) { String k = queue.remove(); removed++;
            for (String target : next.getOrDefault(k, List.of())) if (incoming.merge(target, -1, Integer::sum) == 0) queue.add(target);
        }
        return removed < nodes.size();
    }
}
