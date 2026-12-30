package cn.fleet.app.rpglema.service.analysis;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
public class RpglemaLightParseResult {
    public static final String MODEL_ROLE_PROGRAM = "PROGRAM";
    public static final String MODEL_ROLE_MODULE = "MODULE";
    public static final String MODEL_ROLE_FRAGMENT = "FRAGMENT";
    public static final String MODEL_ROLE_OTHER = "OTHER";

    private String parserVersion;
    private String objectName;
    private String objectType;
    private int lineCount;
    private String modelRole;
    private String modelEvidence;
    private String sourceRole;
    private String sourceRelativePath;
    private String sourceModule;
    private String sourceLibraryName;
    private String copyContentKind;
    private Boolean mainFlowPresent;
    private CopyClosure copyClosure;
    private List<Procedure> procedures = new ArrayList<>();
    private List<Subroutine> subroutines = new ArrayList<>();
    private RpglemaEntryParameterFacts entryParameters;
    private List<Reference> copyReferences = new ArrayList<>();
    private List<Call> calls = new ArrayList<>();
    private List<FileAccess> fileAccesses = new ArrayList<>();
    private List<DdsField> fields = new ArrayList<>();
    private List<Reference> basedOnFiles = new ArrayList<>();
    private List<FileDeclaration> fileDeclarations = new ArrayList<>();
    private List<Reference> recordFormats = new ArrayList<>();
    private List<Diagnostic> diagnostics = new ArrayList<>();
    private int diagnosticCount;
    private String analysisScope = "STATIC_ANALYSIS";
    private List<Prototype> prototypes = new ArrayList<>();
    private LfAccessPath lfAccessPath;
    private RpglemaStructureFacts structureFacts;
    private List<DescriptionEvidence> recordDescriptions = new ArrayList<>();

    public int factCount() {
        return (java.util.Set.of("LIGHT-10", "LIGHT-11", "LIGHT-12").contains(java.util.Objects.toString(parserVersion, "")) && structureFacts != null ? structureFacts.factCount() : 0)
                + (java.util.Set.of("LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(parserVersion) && entryParameters != null ? entryParameters.factCount() : 0)
                + (java.util.Set.of("LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(parserVersion) ? subroutines.size() : 0) + procedures.size() + copyReferences.size() + calls.size() + fileAccesses.size()
                + fields.size() + basedOnFiles.size()
                + (java.util.Set.of("LIGHT-3", "LIGHT-4", "LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(parserVersion) ? fileDeclarations.size() + recordFormats.size()
                    + fileDeclarations.stream().filter(d -> d != null && d.getRecordRenames() != null)
                        .mapToInt(d -> d.getRecordRenames().size()).sum() : 0)
                + (java.util.Set.of("LIGHT-4", "LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(parserVersion) ? prototypes.size()
                    + (lfAccessPath == null ? 0 : lfAccessPath.getFilters().size()) : 0)
                + (java.util.Set.of("LIGHT-5", "LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(parserVersion) ? recordDescriptions.size()
                    + fields.stream().mapToInt(f -> f.getDescriptionEvidence().size()).sum() : 0)
                + (java.util.Set.of("LIGHT-6", "LIGHT-7", "LIGHT-8", "LIGHT-9", "LIGHT-10", "LIGHT-11", "LIGHT-12").contains(parserVersion) ? (int) fields.stream().filter(f -> f.getOrigin() != null).count() : 0);
    }

    public boolean isProgramModelEligible() {
        return MODEL_ROLE_PROGRAM.equals(modelRole) || MODEL_ROLE_MODULE.equals(modelRole);
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class Subroutine {
        private String name;
        private int startLine;
        private Integer endLine;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class Procedure {
        private String name; private int startLine; private int endLine;
        private Boolean exported;
        public Procedure(String name, int startLine, int endLine) { this.name=name; this.startLine=startLine; this.endLine=endLine; }
    }
    @Data @NoArgsConstructor
    public static class Reference {
        private String name; private String qualifiedName; private int line;
        private String includeSpec;
        public Reference(String name, String qualifiedName, int line) {
            this.name = name; this.qualifiedName = qualifiedName; this.line = line;
        }
    }
    @Data @NoArgsConstructor
    public static class CopyClosure {
        private String version = "COPY-CONTEXT-1";
        private String expandedDigest;
        private int expandedLineCount;
        private List<CopyMember> members = new ArrayList<>();
        private List<SourceSegment> segments = new ArrayList<>();
    }
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class CopyMember {
        private Long ownerSourceId; private int includeLine; private String includeSpec;
        private Long sourceId; private String sourcePath; private String sourceChecksum;
    }
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class SourceSegment {
        private Long sourceId; private String sourceChecksum;
        private int sourceStartLine; private int expandedStartLine; private int lineCount;
    }
    @Data @NoArgsConstructor
    public static class Call {
        private String name; private String callType; private int line;
        private String externalName; private String externalBinding;
        private Integer prototypeLine; private String prototypeSourcePath;
        public Call(String name,String callType,int line) { this.name=name; this.callType=callType; this.line=line; }
    }
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class Prototype { private String name; private String binding; private String externalName; private int line; private String sourcePath; }
    @Data
    public static class LfAccessPath {
        private String uniqueState="NOT_DECLARED";
        private String filteringState="NONE";
        private boolean dynamicSelection;
        private List<Integer> uniqueSourceLines=new ArrayList<>();
        private List<Reference> baseFiles=new ArrayList<>();
        private List<Reference> formats=new ArrayList<>();
        private List<LfFilter> filters=new ArrayList<>();
    }
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class LfFilter {
        private String recordFormat; private String action; private String fieldName;
        private String combination; private String expression; private String interpretation;
        private int line; private String raw;
    }
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class FileAccess {
        private String objectName; private String accessType; private String operation; private int line;
        private int endLine;
        private String dialect;
        private Boolean dynamicFlag;
        private String qualifiedName;
        private String recordFormat;
        public FileAccess(String objectName, String accessType, String operation, int line) {
            this.objectName = objectName; this.accessType = accessType; this.operation = operation; this.line = line;
        }
    }
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class DdsField {
        private String name; private Integer length; private Integer decimalPlaces; private boolean key; private int line;
        private String dataType; private String fieldText; private String recordFormat;
        private String keyDirection;
        private Integer keyOrdinal;
        private List<String> columnHeadings = new ArrayList<>();
        private LfFieldOrigin origin;
        private String sourceComment;
        private List<DescriptionEvidence> descriptionEvidence = new ArrayList<>();
        public DdsField(String name, Integer length, Integer decimalPlaces, boolean key, int line) {
            this.name = name; this.length = length; this.decimalPlaces = decimalPlaces; this.key = key; this.line = line;
        }
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class LfFieldOrigin {
        private boolean columnHeadingDeclared;
        private boolean textDeclared;
        private String kind;
        private String physicalFieldName;
        private List<Integer> baseOrdinals;
        private List<String> baseFiles;
        private String raw;
        private int startLine;
    }

    @Data @NoArgsConstructor @AllArgsConstructor
    public static class DescriptionEvidence {
        private String kind;
        private String recordFormat;
        private List<String> values;
        private String raw;
        private int startLine;
        private int endLine;
    }

    @Data @NoArgsConstructor
    public static class FileDeclaration {
        private String name; private String objectType; private int line;
        private String declarationForm;
        private String fileType;
        private String fileDesignation;
        private Boolean fileAddition;
        private Boolean keyed;
        private List<String> declaredUsage;
        private String usageStatus;
        private List<RecordRename> recordRenames = new ArrayList<>();
        public FileDeclaration(String name, String objectType, int line) {
            this.name = name; this.objectType = objectType; this.line = line;
        }
    }
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class RecordRename { private String originalName; private String renamedName; private int line; }
    @Data @NoArgsConstructor @AllArgsConstructor
    public static class Diagnostic { private String code; private String message; private int line; }

    public void diagnostic(String code, int line) {
        diagnosticCount++;
        if (diagnostics.size() < 128) diagnostics.add(new Diagnostic(code, code, line));
        else diagnostics.set(127, new Diagnostic("DIAGNOSTICS_LIMIT", "DIAGNOSTICS_LIMIT", line));
    }
}
