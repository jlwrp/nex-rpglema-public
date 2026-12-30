package cn.fleet.app.rpglema.controller.admin.model.vo;

import lombok.Data;
import java.util.List;

@Data
public class RpglemaDbStructurePageRespVO {
    private List<RpglemaDbStructureRowRespVO> list;
    private Long total;
    private long pfCount;
    private long lfCount;
    private long attentionCount;
    private boolean relationsAvailable;
}
