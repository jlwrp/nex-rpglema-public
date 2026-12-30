package cn.fleet.app.rpglema.service.semantic;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
public class RpglemaSemanticParseResult {
    private String semanticVersion;
    private String objectName;
    private String objectType;
    private int lineCount;
    private List<Fact> facts = new ArrayList<>();

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Fact {
        private int ordinal;
        private String factType;
        private String sourceKind;
        private String sourceName;
        private String targetKind;
        private String targetName;
        private String expression;
        private int startLine;
        private int endLine;
        private String statement;
        private String evidenceSource;
        private String certainty;
    }
}
