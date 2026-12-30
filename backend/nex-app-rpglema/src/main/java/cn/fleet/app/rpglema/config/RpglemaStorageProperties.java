package cn.fleet.app.rpglema.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** Limits and isolated root for application-owned source objects. */
@Component
@ConfigurationProperties(prefix = "nex.rpglema.storage")
@Validated
@Data
public class RpglemaStorageProperties {

    @NotBlank
    private String rootPath = "./data/rpglema";

    @Min(1)
    private long maxArchiveBytes = 100L * 1024 * 1024;

    @Min(1)
    private long maxEntryBytes = 10L * 1024 * 1024;

    @Min(1)
    private long maxTotalBytes = 1024L * 1024 * 1024;

    @Min(1)
    @Max(100_000)
    private int maxEntries = 20_000;

    @Min(1)
    @Max(10_000)
    private int maxCompressionRatio = 100;

    @Min(64)
    @Max(1024)
    private int maxPathLength = 1000;

}
