package cn.fleet.app.rpglema.service.analysis;

import lombok.Data;
import java.util.*;

/** Versioned entry contracts and declaration facts; coordinates always refer to the original member. */
@Data
public class RpglemaEntryParameterFacts {
    private String status = "NONE";
    private String form;
    private String owner;
    private List<Parameter> parameters = new ArrayList<>();
    private List<Definition> definitions = new ArrayList<>();
    @Data public static class Parameter {
        private String name;
        private int ordinal;
        private int line;
        private String scope = "GLOBAL";
        private Definition declaration;
    }
    @Data public static class Definition {
        private String name;
        private String scope = "GLOBAL";
        private String kind = "FIELD";
        private String dataType;
        private Integer length;
        private String lengthUnit;
        private Integer scale;
        private Integer dimension;
        private String dimensionExpression;
        private Integer fromPosition;
        private Integer toPosition;
        private boolean varying;
        private String likeName;
        private String likeDs;
        private String externalFile;
        private String basedOn;
        private boolean conditional;
        private String status;
        private String message;
        private List<String> options = new ArrayList<>();
        private List<Definition> fields = new ArrayList<>();
        private int startLine;
        private int endLine;
        private Long sourceFileId;
        private String sourcePath;
        private String sourceChecksum;
        private int fieldCount;
    }
    public int factCount() {
        return parameters.size() + parameters.stream().filter(p -> p.getDeclaration() != null).mapToInt(p -> size(p.getDeclaration())).sum()
                + definitions.stream().mapToInt(RpglemaEntryParameterFacts::size).sum();
    }
    private static int size(Definition definition) { return 1 + definition.getFields().stream().mapToInt(RpglemaEntryParameterFacts::size).sum(); }
}
