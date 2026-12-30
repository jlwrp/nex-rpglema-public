package cn.fleet.app.rpglema.controller.admin.report.vo;

import cn.fleet.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
public class RpglemaReportPageReqVO extends PageParam {
    private Long projectId;
    private Long taskId;
    private String reportType;
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime generatedTimeStart;
    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime generatedTimeEnd;
}
