package cn.fleet.app.rpglema.controller.admin.graph.vo;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class RpglemaGraphReqVO {
    @NotNull private Long taskId;
    @Pattern(regexp = "SYSTEM|CALL|DATA_ACCESS|DB_FILE|FIELD_LINEAGE") private String graphType = "SYSTEM";
    @Pattern(regexp = "FORWARD|REVERSE|BOTH") private String direction = "BOTH";
    @Pattern(regexp = "PROGRAM|DB_FILE|FIELD") private String rootType;
    private Long rootId;
    @Min(1) @Max(10) private Integer depth = 3;
    @Min(1) @Max(1000) private Integer nodeLimit = 300;
}
