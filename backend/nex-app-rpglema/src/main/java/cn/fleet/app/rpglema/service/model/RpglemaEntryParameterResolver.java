package cn.fleet.app.rpglema.service.model;

import cn.fleet.app.rpglema.service.analysis.RpglemaEntryParameterFacts.Definition;
import cn.fleet.framework.common.util.json.JsonUtils;
import java.util.*;
import java.util.function.Function;

/** Resolves only declarations from the selected program's verified dependency scope. */
final class RpglemaEntryParameterResolver {
    private final List<Definition> definitions;
    private final Function<String, List<Definition>> external;
    private final boolean complete;
    private int remaining = 10000;
    RpglemaEntryParameterResolver(List<Definition> definitions, Function<String, List<Definition>> external, boolean complete) {
        this.definitions = definitions; this.external = external; this.complete = complete;
    }
    Definition parameter(String name, String scope, Definition inline) {
        Definition result;
        if (inline != null) result = resolve(inline, new HashSet<>(), 0);
        else {
            var candidates = find(name, scope, new HashSet<>(), 0);
            if (candidates.size() == 1) result = resolve(candidates.getFirst(), new HashSet<>(), 0);
            else { result = new Definition(); result.setName(name); result.setScope(scope); result.setStatus(candidates.isEmpty() ? "UNRESOLVED" : "AMBIGUOUS"); result.setMessage(candidates.isEmpty() ? "未找到字段定义" : "找到多个定义，不能自动选择"); }
        }
        if (!complete && "RESOLVED".equals(result.getStatus())) { result.setStatus("PARTIAL"); result.setMessage("已找到此定义，但程序依赖不完整；尚不能排除缺失成员中的重名定义。"); }
        return result;
    }
    private Definition resolve(Definition input, Set<String> path, int depth) {
        Definition result = shallow(input);
        if (--remaining < 0) { result.setStatus("CYCLE_OR_LIMIT"); result.setMessage("参数属性展开超过10000项上限"); return result; }
        String identity = input.getSourceFileId() + ":" + input.getScope() + ":" + input.getName() + ":" + input.getStartLine();
        if (depth >= 16 || !path.add(identity)) { result.getFields().clear(); result.setStatus("CYCLE_OR_LIMIT"); result.setMessage("定义引用循环或超过16层解析上限"); return result; }
        try {
            if (input.isConditional()) { result.setStatus("CONDITIONAL"); result.setMessage("定义位于条件编译分支，未确定实际编译分支"); return result; }
            String reference = input.getLikeDs() == null ? input.getLikeName() : input.getLikeDs();
            if (reference != null) {
                var candidates = find(reference, input.getScope(), path, depth + 1);
                if (candidates.size() != 1) { result.setStatus(candidates.isEmpty() ? "UNRESOLVED" : "AMBIGUOUS"); result.setMessage("无法唯一确定引用定义：" + reference); return result; }
                Definition inherited = resolve(candidates.getFirst(), path, depth + 1);
                if (input.getLikeDs() == null && "DS".equals(inherited.getKind())) { result.setStatus("UNRESOLVED"); result.setMessage("LIKE引用结构的布局属性尚未解析，不推算字段类型"); return result; }
                if (input.getLikeDs() != null && !"DS".equals(inherited.getKind())) { result.setStatus("UNRESOLVED"); result.setMessage("LIKEDS目标不是数据结构"); return result; }
                result.setDataType(inherited.getDataType()); result.setLength(inherited.getLength()); result.setLengthUnit(inherited.getLengthUnit()); result.setScale(inherited.getScale());
                result.setKind(inherited.getKind()); result.setFields(inherited.getFields()); result.setVarying(inherited.isVarying());
                if (input.getDimensionExpression() == null) { result.setDimension(inherited.getDimension()); result.setDimensionExpression(inherited.getDimensionExpression()); }
                result.setStatus(inherited.getStatus()); result.setMessage(inherited.getMessage());
                // The definition source stays attached to the declaration that actually provides the attributes.
                result.setSourceFileId(inherited.getSourceFileId()); result.setSourcePath(inherited.getSourcePath()); result.setSourceChecksum(inherited.getSourceChecksum());
                result.setStartLine(inherited.getStartLine()); result.setEndLine(inherited.getEndLine());
            } else if (input.getExternalFile() != null) {
                var candidates = external.apply(input.getExternalFile());
                if (candidates.size() != 1) { result.setStatus(candidates.isEmpty() ? "UNRESOLVED" : "AMBIGUOUS"); result.setMessage("外部描述文件无法唯一关联：" + input.getExternalFile()); return result; }
                result.setFields(copy(candidates.getFirst()).getFields());
                result.setStatus(!result.getFields().isEmpty() && result.getFields().stream().allMatch(f -> "RESOLVED".equals(f.getStatus())) ? "RESOLVED" : "PARTIAL");
            } else if ("DS".equals(input.getKind())) {
                var fields = new ArrayList<Definition>();
                for (var field : input.getFields()) fields.add(resolve(field, path, depth + 1));
                result.setFields(fields);
                if (input.getStatus() != null) result.setStatus(input.getStatus());
                else result.setStatus(fields.stream().allMatch(f -> "RESOLVED".equals(f.getStatus())) && !fields.isEmpty() ? "RESOLVED" : "PARTIAL");
                if (fields.isEmpty()) result.setMessage("结构成员未完整记录，不推算总长度。");
            } else {
                result.setStatus(input.getDataType() == null || input.getDataType().startsWith("UNKNOWN") ? "UNRESOLVED" : "RESOLVED");
                if (input.getDataType() == null) result.setMessage("属性未声明或当前版本无法解析");
            }
            if (input.getStatus() != null && !"RESOLVED".equals(input.getStatus())) { result.setStatus(input.getStatus()); result.setMessage(input.getMessage()); }
            result.setFieldCount(count(result.getFields()));
            return result;
        } finally { path.remove(identity); }
    }
    private List<Definition> find(String name, String scope, Set<String> path, int depth) {
        String[] parts = name.split("\\.");
        var matches = new ArrayList<Definition>();
        for (var d : definitions) {
            if (d.getName().equalsIgnoreCase(parts[0]) && (d.getScope().equals(scope) || "GLOBAL".equals(d.getScope()))) matches.add(d);
            if (parts.length == 1 && "DS".equals(d.getKind()) && !d.getOptions().contains("QUALIFIED") && (d.getScope().equals(scope) || "GLOBAL".equals(d.getScope())))
                d.getFields().stream().filter(f -> f.getName().equalsIgnoreCase(name)).forEach(matches::add);
        }
        if (!"GLOBAL".equals(scope) && matches.stream().anyMatch(d -> d.getScope().equals(scope))) matches.removeIf(d -> !d.getScope().equals(scope));
        if (parts.length > 1) {
            List<Definition> nested = new ArrayList<>();
            for (var d : matches) {
                List<Definition> level = List.of(resolve(d, path, depth + 1));
                for (int i = 1; i < parts.length; i++) { String part = parts[i]; level = level.stream().flatMap(f -> f.getFields().stream()).filter(f -> f.getName().equalsIgnoreCase(part)).toList(); }
                nested.addAll(level);
            }
            return nested;
        }
        return matches;
    }
    static int count(List<Definition> fields) { return fields.stream().mapToInt(f -> 1 + count(f.getFields())).sum(); }
    static Definition shallow(Definition d) {
        Definition r = new Definition(); r.setName(d.getName()); r.setScope(d.getScope()); r.setKind(d.getKind());
        r.setDataType(d.getDataType()); r.setLength(d.getLength()); r.setLengthUnit(d.getLengthUnit()); r.setScale(d.getScale());
        r.setDimension(d.getDimension()); r.setDimensionExpression(d.getDimensionExpression()); r.setFromPosition(d.getFromPosition()); r.setToPosition(d.getToPosition());
        r.setVarying(d.isVarying()); r.setLikeName(d.getLikeName()); r.setLikeDs(d.getLikeDs()); r.setExternalFile(d.getExternalFile()); r.setBasedOn(d.getBasedOn());
        r.setConditional(d.isConditional()); r.setStatus(d.getStatus()); r.setMessage(d.getMessage()); r.setOptions(new ArrayList<>(d.getOptions()));
        r.setStartLine(d.getStartLine()); r.setEndLine(d.getEndLine()); r.setSourceFileId(d.getSourceFileId()); r.setSourcePath(d.getSourcePath()); r.setSourceChecksum(d.getSourceChecksum()); r.setFieldCount(d.getFieldCount()); return r;
    }
    static Definition copy(Definition d) { return JsonUtils.parseObject(JsonUtils.toJsonString(d), Definition.class); }
}
