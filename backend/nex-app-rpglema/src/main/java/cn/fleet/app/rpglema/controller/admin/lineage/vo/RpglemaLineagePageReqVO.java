package cn.fleet.app.rpglema.controller.admin.lineage.vo;
import cn.fleet.framework.common.pojo.PageParam;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaLineagePageReqVO extends PageParam {
    @NotNull @Positive private Long taskId;
    @Positive private Long sourceFileId;
    @Positive private Long ownerProgramId;
    @Positive private Long resolvedDbFileId;
    @Positive private Long resolvedDbFieldId;
    private String relationType; private String edgeRole; private String resolutionStatus;
    private String name; // Trimmed and bounded in the query service.
}
