package cn.fleet.app.rpglema.controller.admin.relation.vo;
import lombok.Data;
import java.time.LocalDateTime;
@Data
public class RpglemaDbFileRelationRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private Long id; private Long projectId; private Long taskId; private Long sourceFileId;
    private Long uploadBatchId; private Long parseResultId; private String parserVersion;
    private String sourceChecksum; private Integer factOrdinal; private Long sourceDbFileId;
    private String referenceName; private String relationType; private Integer sourceLine;
    private String resolutionStatus; private Integer candidateCount; private Long targetDbFileId;
    private Long targetSourceFileId; private Long targetParseResultId; private String targetSourceChecksum;
    private String analysisSource; private LocalDateTime createTime;
}
