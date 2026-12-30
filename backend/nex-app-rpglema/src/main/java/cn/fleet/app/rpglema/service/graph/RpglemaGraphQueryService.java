package cn.fleet.app.rpglema.service.graph;

import cn.fleet.app.rpglema.controller.admin.graph.vo.RpglemaGraphReqVO;
import cn.fleet.app.rpglema.controller.admin.graph.vo.RpglemaGraphResultRespVO;
import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaAnalysisTaskDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFileModelDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaDbFieldModelDO;
import cn.fleet.app.rpglema.dal.dataobject.model.RpglemaProgramModelDO;
import cn.fleet.app.rpglema.dal.dataobject.lineage.RpglemaLineageEvidenceDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaCallRelationDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaDbFileRelationDO;
import cn.fleet.app.rpglema.dal.dataobject.relation.RpglemaFileAccessRelationDO;
import cn.fleet.app.rpglema.dal.mysql.analysis.RpglemaAnalysisTaskMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFileModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaDbFieldModelMapper;
import cn.fleet.app.rpglema.dal.mysql.model.RpglemaProgramModelMapper;
import cn.fleet.app.rpglema.dal.mysql.lineage.RpglemaLineageEvidenceMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.RpglemaCallRelationMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.RpglemaDbFileRelationMapper;
import cn.fleet.app.rpglema.dal.mysql.relation.RpglemaFileAccessRelationMapper;
import cn.fleet.app.rpglema.service.project.RpglemaProjectService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

import static cn.fleet.app.rpglema.enums.ErrorCodeConstants.ANALYSIS_TASK_NOT_EXISTS;
import static cn.fleet.framework.common.exception.util.ServiceExceptionUtil.exception;

@Service
public class RpglemaGraphQueryService {
    @Resource private RpglemaProjectService projectService;
    @Resource private RpglemaAnalysisTaskMapper taskMapper;
    @Resource private RpglemaProgramModelMapper programMapper;
    @Resource private RpglemaDbFileModelMapper dbFileMapper;
    @Resource private RpglemaDbFieldModelMapper dbFieldMapper;
    @Resource private RpglemaCallRelationMapper callMapper;
    @Resource private RpglemaFileAccessRelationMapper accessMapper;
    @Resource private RpglemaDbFileRelationMapper dbRelationMapper;
    @Resource private RpglemaLineageEvidenceMapper lineageMapper;

    public RpglemaGraphResultRespVO query(Long projectId, RpglemaGraphReqVO request, Long userId) {
        requireTask(projectId, request.getTaskId(), userId);
        LinkedHashMap<String, RpglemaGraphResultRespVO.Node> allNodes = new LinkedHashMap<>();
        programMapper.selectListByTaskId(request.getTaskId()).stream().filter(i -> projectId.equals(i.getProjectId()))
                .forEach(i -> allNodes.put(key("PROGRAM", i.getId()), node(i)));
        dbFileMapper.selectListByTaskId(request.getTaskId()).stream().filter(i -> projectId.equals(i.getProjectId()))
                .forEach(i -> allNodes.put(key("DB_FILE", i.getId()), node(i)));
        dbFieldMapper.selectListByTaskId(request.getTaskId()).stream().filter(i -> projectId.equals(i.getProjectId()))
                .forEach(i -> allNodes.put(key("FIELD", i.getId()), node(i)));
        List<RpglemaGraphResultRespVO.Edge> allEdges = new ArrayList<>();
        for (RpglemaCallRelationDO relation : callMapper.selectListByTaskId(request.getTaskId())) {
            if (!projectId.equals(relation.getProjectId()) || relation.getCallerProgramId() == null) continue;
            String target = resolvedTarget(allNodes, "PROGRAM", relation.getTargetProgramId());
            if (target == null && "RESOLVED".equals(relation.getResolutionStatus()) && relation.getTargetProcedureId() != null) {
                var owner = programMapper.selectListByTaskId(request.getTaskId()).stream()
                    .filter(p -> projectId.equals(p.getProjectId()) && Objects.equals(p.getSourceFileId(), relation.getTargetSourceFileId())).findFirst();
                if (owner.isPresent()) target = resolvedTarget(allNodes, "PROGRAM", owner.get().getId());
            }
            if (target == null && "SYSTEM".equals(relation.getCallCategory()) && "EXTERNAL".equals(relation.getResolutionStatus())) {
                String symbol = relation.getExternalName() == null ? relation.getCallName() : relation.getExternalName();
                target = relation.getTargetKind() + ":" + symbol;
                allNodes.putIfAbsent(target, new RpglemaGraphResultRespVO.Node(target, relation.getTargetKind(), null, symbol, "已识别外部依赖，无需本地源码"));
            }
            if (target == null) target = addUnknownNode(allNodes, "CALL", relation.getId(), relation.getCallName(), relation.getResolutionStatus());
            allEdges.add(new RpglemaGraphResultRespVO.Edge("CALL:" + relation.getId(),
                    key("PROGRAM", relation.getCallerProgramId()), target,
                    "CALL", relation.getCallName(), relation.getResolutionStatus()));
        }
        for (RpglemaFileAccessRelationDO relation : accessMapper.selectListByTaskId(request.getTaskId())) {
            if (!projectId.equals(relation.getProjectId()) || relation.getCallerProgramId() == null) continue;
            String target = resolvedTarget(allNodes, "DB_FILE", relation.getTargetDbFileId());
            if (target == null) target = addUnknownNode(allNodes, "DATA_ACCESS", relation.getId(), relation.getObjectName(), relation.getResolutionStatus());
            allEdges.add(new RpglemaGraphResultRespVO.Edge("ACCESS:" + relation.getId(),
                    key("PROGRAM", relation.getCallerProgramId()), target,
                    "DATA_ACCESS", relation.getOperation(), relation.getResolutionStatus()));
        }
        for (RpglemaDbFileRelationDO relation : dbRelationMapper.selectListByTaskId(request.getTaskId())) {
            if (!projectId.equals(relation.getProjectId()) || relation.getSourceDbFileId() == null) continue;
            String target = resolvedTarget(allNodes, "DB_FILE", relation.getTargetDbFileId());
            if (target == null) target = addUnknownNode(allNodes, "DB_FILE_RELATION", relation.getId(), relation.getReferenceName(), relation.getResolutionStatus());
            allEdges.add(new RpglemaGraphResultRespVO.Edge("DB_RELATION:" + relation.getId(),
                    key("DB_FILE", relation.getSourceDbFileId()), target,
                    "DB_FILE_RELATION", relation.getRelationType(), relation.getResolutionStatus()));
        }
        for (RpglemaLineageEvidenceDO evidence : lineageMapper.selectListByTaskId(request.getTaskId())) {
            if (!projectId.equals(evidence.getProjectId())) continue;
            String source = evidence.getOwnerProgramId() == null ? null : resolvedTarget(allNodes, "PROGRAM", evidence.getOwnerProgramId());
            if (source == null) source = addUnknownNode(allNodes, "LINEAGE_SOURCE", evidence.getId(), evidence.getSourceName(), evidence.getResolutionStatus());
            String target = resolvedTarget(allNodes, "FIELD", evidence.getResolvedDbFieldId());
            if (target == null) target = addUnknownNode(allNodes, "FIELD_LINEAGE", evidence.getId(), evidence.getTargetName(), evidence.getResolutionStatus());
            allEdges.add(new RpglemaGraphResultRespVO.Edge("LINEAGE:" + evidence.getId(), source, target,
                    "FIELD_LINEAGE", evidence.getRelationType(), evidence.getResolutionStatus()));
        }

        allEdges = filterEdges(allEdges, request.getGraphType());
        LinkedHashSet<String> relevantKeys = allEdges.stream()
                .flatMap(edge -> java.util.stream.Stream.of(edge.source(), edge.target()))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!"SYSTEM".equals(request.getGraphType())) allNodes.keySet().retainAll(relevantKeys);

        String root = request.getRootType() == null || request.getRootId() == null
                ? null : key(request.getRootType(), request.getRootId());
        LinkedHashSet<String> selected = root == null
                ? firstKeys(allNodes.keySet(), request.getNodeLimit())
                : traverse(root, allNodes, allEdges, request.getDirection(), request.getDepth(), request.getNodeLimit());
        List<RpglemaGraphResultRespVO.Node> nodes = selected.stream().map(allNodes::get).filter(Objects::nonNull).toList();
        List<RpglemaGraphResultRespVO.Edge> edges = allEdges.stream()
                .filter(i -> selected.contains(i.source()) && selected.contains(i.target())).toList();
        return new RpglemaGraphResultRespVO(request.getTaskId(), nodes, edges,
                selected.size() >= request.getNodeLimit() && selected.size() < allNodes.size(),
                request.getDepth(), request.getNodeLimit());
    }

    private LinkedHashSet<String> traverse(String root, Map<String, RpglemaGraphResultRespVO.Node> nodes,
                                           List<RpglemaGraphResultRespVO.Edge> edges, String direction, int depth, int limit) {
        LinkedHashSet<String> selected = new LinkedHashSet<>();
        if (!nodes.containsKey(root)) return selected;
        selected.add(root); Set<String> frontier = Set.of(root);
        for (int level = 0; level < depth && !frontier.isEmpty() && selected.size() < limit; level++) {
            LinkedHashSet<String> next = new LinkedHashSet<>();
            for (RpglemaGraphResultRespVO.Edge edge : edges) {
                if (!"REVERSE".equals(direction) && frontier.contains(edge.source()) && nodes.containsKey(edge.target())) next.add(edge.target());
                if (!"FORWARD".equals(direction) && frontier.contains(edge.target()) && nodes.containsKey(edge.source())) next.add(edge.source());
            }
            next.removeAll(selected);
            for (String value : next) { if (selected.size() >= limit) break; selected.add(value); }
            frontier = next;
        }
        return selected;
    }

    private void requireTask(Long projectId, Long taskId, Long userId) {
        projectService.getProject(projectId, userId);
        RpglemaAnalysisTaskDO task = taskMapper.selectById(taskId);
        if (task == null || !projectId.equals(task.getProjectId())) throw exception(ANALYSIS_TASK_NOT_EXISTS);
    }
    private static LinkedHashSet<String> firstKeys(Collection<String> keys, int limit) {
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (String key : keys) { if (result.size() >= limit) break; result.add(key); }
        return result;
    }
    private static String key(String type, Long id) { return type + ":" + id; }
    private static List<RpglemaGraphResultRespVO.Edge> filterEdges(List<RpglemaGraphResultRespVO.Edge> edges, String graphType) {
        if (graphType == null || "SYSTEM".equals(graphType)) return edges;
        String edgeType = switch (graphType) {
            case "CALL" -> "CALL";
            case "DATA_ACCESS" -> "DATA_ACCESS";
            case "DB_FILE" -> "DB_FILE_RELATION";
            case "FIELD_LINEAGE" -> "FIELD_LINEAGE";
            default -> throw new IllegalArgumentException("Unsupported graph type: " + graphType);
        };
        return edges.stream().filter(edge -> edgeType.equals(edge.type())).toList();
    }
    private static String resolvedTarget(Map<String, RpglemaGraphResultRespVO.Node> nodes, String type, Long id) {
        if (id == null) return null;
        String target = key(type, id);
        return nodes.containsKey(target) ? target : null;
    }
    private static String addUnknownNode(Map<String, RpglemaGraphResultRespVO.Node> nodes, String relationType,
                                         Long relationId, String referenceName, String resolutionStatus) {
        String target = "UNKNOWN:" + relationType + ":" + relationId;
        String name = referenceName == null || referenceName.isBlank() ? "UNKNOWN" : referenceName;
        String subtype = resolutionStatus == null || resolutionStatus.isBlank() ? "UNRESOLVED" : resolutionStatus;
        nodes.putIfAbsent(target, new RpglemaGraphResultRespVO.Node(target, "UNKNOWN", null, name, subtype));
        return target;
    }
    private static RpglemaGraphResultRespVO.Node node(RpglemaProgramModelDO value) {
        return new RpglemaGraphResultRespVO.Node(key("PROGRAM", value.getId()), "PROGRAM", value.getId(), value.getProgramName(), value.getProgramType());
    }
    private static RpglemaGraphResultRespVO.Node node(RpglemaDbFileModelDO value) {
        return new RpglemaGraphResultRespVO.Node(key("DB_FILE", value.getId()), "DB_FILE", value.getId(), value.getObjectName(), value.getObjectType());
    }
    private static RpglemaGraphResultRespVO.Node node(RpglemaDbFieldModelDO value) {
        String subtype = "length=" + value.getFieldLength() + ",scale=" + value.getFieldScale();
        return new RpglemaGraphResultRespVO.Node(key("FIELD", value.getId()), "FIELD", value.getId(), value.getFieldName(), subtype);
    }
}
