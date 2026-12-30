package cn.fleet.app.rpglema.service.analysis;

import cn.fleet.app.rpglema.dal.dataobject.analysis.RpglemaSourceParseResultDO;
import cn.fleet.framework.common.util.json.JsonUtils;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Versioned evidence checks; source checksums never substitute for a payload digest. */
public final class RpglemaParserSnapshots {
    private RpglemaParserSnapshots() {}
    public static boolean supported(String version) { return Set.of("LIGHT-1", "LIGHT-2", "LIGHT-3", "LIGHT-4", "LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(version == null ? "" : version); }
    public static boolean valid(RpglemaSourceParseResultDO row) {
        if (!supported(row.getParserVersion()) || row.getResultJson() == null) return false;
        try {
            JsonNode root = JsonUtils.getObjectMapper().reader().with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).readTree(row.getResultJson());
            if (root == null || !root.isObject() || !row.getParserVersion().equals(root.path("parserVersion").asText())
                    || !Objects.equals(row.getObjectName(), root.path("objectName").asText())
                    || !Objects.equals(row.getObjectType(), root.path("objectType").asText())) return false;
            for (String name : List.of("procedures", "copyReferences", "calls", "fileAccesses", "fields", "basedOnFiles"))
                if (!root.path(name).isArray()) return false;
            if (!Set.of("LIGHT-3", "LIGHT-4", "LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(row.getParserVersion())) return true;
            if (Set.of("LIGHT-4", "LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(row.getParserVersion()) && (!root.path("prototypes").isArray() || !(java.util.Set.of("LIGHT-10", "LIGHT-11", "LIGHT-12").contains(java.util.Objects.toString(row.getParserVersion(), "")) ? Set.of("STATIC_ANALYSIS","IDENTIFICATION_ONLY","STRUCTURE_ONLY") : Set.of("STATIC_ANALYSIS","IDENTIFICATION_ONLY")).contains(root.path("analysisScope").asText()))) return false;
            if (Set.of("LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(row.getParserVersion()) && !root.path("recordDescriptions").isArray()) return false;
            if (Set.of("LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(row.getParserVersion()) && "DDS_LF".equals(row.getObjectType()))
                for (JsonNode field : root.path("fields")) if (!field.path("origin").isObject() || !field.path("origin").path("baseOrdinals").isArray()) return false;
            if (Set.of("LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(row.getParserVersion()) && !root.path("subroutines").isArray()) return false;
            if (Set.of("LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(row.getParserVersion()) && (!root.path("entryParameters").isObject() || !root.path("entryParameters").path("parameters").isArray() || !root.path("entryParameters").path("definitions").isArray())) return false;
            if (java.util.Set.of("LIGHT-10", "LIGHT-11", "LIGHT-12").contains(java.util.Objects.toString(row.getParserVersion(), "")) && Set.of("DDS_DSPF", "DDS_PRTF", "BND").contains(row.getObjectType())) {
                JsonNode facts = root.path("structureFacts");
                if (!"STRUCTURE_ONLY".equals(root.path("analysisScope").asText()) || !facts.isObject()
                        || !"STRUCTURE_ONLY".equals(facts.path("scope").asText())
                        || !facts.path("records").isArray() || !facts.path("fields").isArray() || !facts.path("bindings").isArray()) return false;
            }
            for (String name : List.of("fileDeclarations", "recordFormats", "diagnostics"))
                if (!root.path(name).isArray()) return false;
            if (!Set.of("CODE", "COPY_MEMBER", "UNKNOWN").contains(root.path("sourceRole").asText())) return false;
            return row.getResultDigest() != null && row.getResultDigest().equals(digest(row.getResultJson()));
        } catch (Exception e) { return false; }
    }
    public static String digest(String json) {
        try {
            JsonNode root = JsonUtils.getObjectMapper().reader().with(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).readTree(json);
            byte[] bytes = JsonUtils.getObjectMapper().writeValueAsString(canonical(root)).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception e) { throw new IllegalArgumentException("invalid parser evidence JSON", e); }
    }
    private static JsonNode canonical(JsonNode node) {
        if (node.isObject()) {
            ObjectNode out = JsonUtils.getObjectMapper().createObjectNode(); List<String> names = new ArrayList<>();
            node.fieldNames().forEachRemaining(names::add); Collections.sort(names);
            names.forEach(n -> out.set(n, canonical(node.get(n)))); return out;
        }
        if (node.isArray()) { ArrayNode out = JsonUtils.getObjectMapper().createArrayNode(); node.forEach(n -> out.add(canonical(n))); return out; }
        return node;
    }
}
