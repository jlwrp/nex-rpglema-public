package cn.fleet.app.rpglema.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - RPGLE-MA 项目详情 Response VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaProjectDetailRespVO extends RpglemaProjectRespVO {

    private String description;
    private String basePackage;
    private String remark;
    private Permission permission;

    @Data
    public static class Permission {
        private Boolean canEdit;
        private Boolean canUpload;
        private Boolean canAnalyze;
        private Boolean canConfirm;
        private Boolean canExportReport;
    }

}
