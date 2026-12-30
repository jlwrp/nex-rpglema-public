package cn.fleet.app.rpglema.controller.admin.source.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - RPGLE-MA 源码文件 Response VO")
@Data
public class RpglemaSourceFileRespVO {

    private Long id;
    private Long projectId;
    private Long uploadBatchId;
    private Long sourceVersionId;
    private String relativePath;
    private String fileName;
    private String memberName;
    private String moduleName;
    private String sourceFileName;
    private String libraryName;
    private String fileType;
    private String manualFileType;
    private String encoding;
    private Long fileSize;
    private Integer lineCount;
    private Integer codeLineCount;
    private Integer commentLineCount;
    private Integer blankLineCount;
    private String parseStatus;
    private String parseMessage;
    private String checksum;
    private String description;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

}
