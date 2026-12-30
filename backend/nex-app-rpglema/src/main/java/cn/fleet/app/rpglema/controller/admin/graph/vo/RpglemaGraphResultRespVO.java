package cn.fleet.app.rpglema.controller.admin.graph.vo;

import java.util.List;

public record RpglemaGraphResultRespVO(Long taskId, List<Node> nodes, List<Edge> edges,
                                       boolean truncated, int depth, int nodeLimit) {
    public record Node(String key, String type, Long objectId, String name, String subtype) {}
    public record Edge(String key, String source, String target, String type, String label, String resolutionStatus) {}
}
