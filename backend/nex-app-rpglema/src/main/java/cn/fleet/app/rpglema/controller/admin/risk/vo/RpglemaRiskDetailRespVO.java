package cn.fleet.app.rpglema.controller.admin.risk.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data @EqualsAndHashCode(callSuper = true)
public class RpglemaRiskDetailRespVO extends RpglemaRiskRespVO {
    private Long projectId; private String statementText;
}
