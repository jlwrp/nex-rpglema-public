package cn.fleet.app.rpglema.config.analysis;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Component
@ConfigurationProperties(prefix = "nex.rpglema.analysis")
@Validated
@Data
public class RpglemaAnalysisProperties {

    @Min(1) @Max(16)
    private int coreThreads = 1;
    @Min(1) @Max(32)
    private int maxThreads = 2;
    @Min(1) @Max(1000)
    private int queueCapacity = 32;
    @Min(10) @Max(100_000)
    private int maxFactsPerFile = 10_000;
    @Min(1024) @Max(16 * 1024 * 1024)
    private int maxResultJsonBytes = 2 * 1024 * 1024;
    @Min(10) @Max(500_000)
    private int maxModelRowsPerTask = 100_000;
    @Min(1) @Max(100_000)
    private int maxRelationFactsPerSource = 10_000;
    @Min(10) @Max(1_000_000)
    private int maxRelationRowsPerTask = 200_000;
    @Min(1) @Max(100_000)
    private int maxLineageFactsPerSource = 10_000;
    @Min(10) @Max(1_000_000)
    private int maxLineageRowsPerTask = 200_000;
}
