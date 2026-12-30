package cn.fleet.app.rpglema.controller.admin.source.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - RPGLE-MA 源码目录树节点 Response VO")
@Data
public class RpglemaSourceTreeNodeRespVO {

    private String key;
    private String title;
    private Boolean directory;
    private Long sourceFileId;
    private String relativePath;
    private String fileType;
    private List<RpglemaSourceTreeNodeRespVO> children = new ArrayList<>();

}
