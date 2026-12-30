package cn.fleet.app.rpglema.dal.dataobject.report;

import lombok.Data;

@Data
public class RpglemaReportAggregateRow {
    private String dimensionOne;
    private String dimensionTwo;
    private Long rowCount;
}
