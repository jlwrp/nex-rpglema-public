package cn.fleet.app.rpglema.controller.admin.model.vo;

import lombok.Data;
import java.util.*;

@Data
public class RpglemaProgramWorkbenchRespVO {
    private List<Row> list = new ArrayList<>();
    private long total;
    private long unfilteredTotal;
    private Map<String, Long> counts = new LinkedHashMap<>();
    private boolean available = true;
    private String message;
    private cn.fleet.app.rpglema.service.analysis.RpglemaEntryParameterFacts.Definition parameterDefinition;
    @Data
    public static class Row {
        private String key;
        private String declarationForm;
        private String fileType;
        private String fileDesignation;
        private Boolean fileAddition;
        private Boolean keyed;
        private String fileDevice;
        private List<String> declaredUsage;
        private String usageStatus;
        private Integer ordinal;
        private Integer level;
        private cn.fleet.app.rpglema.service.analysis.RpglemaEntryParameterFacts.Definition parameterDefinition;
        private String name;
        private String kind;
        private String status;
        private String sourcePath;
        private Long sourceFileId;
        private String sourceChecksum;
        private Integer startLine;
        private Integer endLine;
        private Long targetSourceFileId;
        private String targetChecksum;
        private String targetPath;
        private Long targetProgramId;
        private Long targetDbFileId;
        private Integer targetLine;
        private long occurrences;
        private String opcode;
        private String recordFormat;
        private boolean imported;
        private List<String> operations = new ArrayList<>();
        private Map<String, Long> operationCounts = new LinkedHashMap<>();
    }
}
