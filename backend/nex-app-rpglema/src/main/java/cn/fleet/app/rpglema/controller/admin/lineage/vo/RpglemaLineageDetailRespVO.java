package cn.fleet.app.rpglema.controller.admin.lineage.vo;
import lombok.Data;
import lombok.EqualsAndHashCode;
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaLineageDetailRespVO extends RpglemaLineageEvidenceRespVO {
    private Long projectId; private Long uploadBatchId; private Long parseResultId;
    private String semanticVersion; private String sourceChecksum;
    private String expressionText; private String statementText;
    private boolean expressionTruncated; private boolean statementTruncated;
    private int expressionOriginalBytes; private int statementOriginalBytes;
    private String evidenceSource; private String certainty;
}
