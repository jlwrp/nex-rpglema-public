package cn.fleet.app.rpglema.controller.admin.source.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - RPGLE-MA 源码内容 Response VO")
@Data
public class RpglemaSourceContentRespVO {

    private Long id;
    private String relativePath;
    private String fileName;
    private String fileType;
    private String encoding;
    private Integer lineCount;
    private List<Line> lines;

    @Data
    public static class Line {
        private Integer lineNo;
        private String content;
    }

}
