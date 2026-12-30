package cn.fleet.app.rpglema.controller.admin.model.vo;

import cn.fleet.app.rpglema.controller.admin.relation.vo.RpglemaDbFileRelationRespVO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaDbStructureRowRespVO extends RpglemaDbFileModelRespVO {
    private Long associatedLfCount;
    private int resolvedBaseCount;
    private boolean needsReview;
    private List<RpglemaDbFileRelationRespVO> baseRelations = List.of();
    private List<RpglemaDbFieldModelRespVO> accessKeys = List.of();
}
