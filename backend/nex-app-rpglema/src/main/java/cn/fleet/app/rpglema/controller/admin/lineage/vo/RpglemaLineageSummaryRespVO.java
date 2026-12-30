package cn.fleet.app.rpglema.controller.admin.lineage.vo;
import lombok.Data;
@Data
public class RpglemaLineageSummaryRespVO implements cn.fleet.app.rpglema.service.display.RpglemaReadableResponse {
    private java.util.Map<String, String> referenceNames;
    private Long taskId; private String taskStatus; private String state;
    private String projectionVersion; private String projectionStatus;
    private Integer semanticSnapshotCount;
    private Integer assignCount; private Integer computeCount; private Integer conditionCount;
    private Integer paramCount; private Integer outputCount; private Integer fieldUseCount;
    private Integer dataWriteCount; private Integer totalEvidenceCount; private String lineageDigest;
}
