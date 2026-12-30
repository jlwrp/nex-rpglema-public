package cn.fleet.app.rpglema.config.report;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Component
@ConfigurationProperties(prefix = "nex.rpglema.report")
@Validated
@Data
public class RpglemaReportProperties {
    @Min(1) @Max(1000)
    private int maxEvidenceRowsPerSection = 100;
    @Min(1) @Max(10_000)
    private int maxRenderedEvidenceRows = 1000;
    @Min(1024) @Max(16 * 1024 * 1024)
    private int maxMarkdownBytes = 2 * 1024 * 1024;
    @Min(1024) @Max(32 * 1024 * 1024)
    private int maxHtmlBytes = 4 * 1024 * 1024;
}
