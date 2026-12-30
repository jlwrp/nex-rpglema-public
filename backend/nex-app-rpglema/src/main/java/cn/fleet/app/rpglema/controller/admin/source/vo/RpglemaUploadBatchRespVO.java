package cn.fleet.app.rpglema.controller.admin.source.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - RPGLE-MA 源码上传批次 Response VO")
@Data
public class RpglemaUploadBatchRespVO {

    private Long id;
    private Long projectId;
    private String batchNo;
    private String uploadType;
    private String originalFileName;
    private Integer fileCount;
    private Long totalSize;
    private String uploadStatus;
    private LocalDateTime createTime;

}
