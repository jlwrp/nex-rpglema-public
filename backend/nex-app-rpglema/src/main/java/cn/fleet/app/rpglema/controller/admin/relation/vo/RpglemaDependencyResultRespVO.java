package cn.fleet.app.rpglema.controller.admin.relation.vo;

import java.util.List;

public record RpglemaDependencyResultRespVO(Long taskId, String direction, List<Node> nodes,
        List<Edge> edges, List<Reach> reaches, boolean depthLimited, boolean nodeLimited,
        boolean edgeLimited, boolean cycleDetected, List<String> warnings) {
    public record Node(String key, String type, Long objectId, Long sourceFileId,
                       String name, String sourcePath, String status) {}
    public record Edge(String key, String source, String target, String type, String operation,
                       String status, Long sourceFileId, String sourcePath, Integer sourceLine) {}
    // One shortest evidence path per object. Other edges remain in the relation table.
    public record Reach(String nodeKey, int distance, List<String> path) {}
}
