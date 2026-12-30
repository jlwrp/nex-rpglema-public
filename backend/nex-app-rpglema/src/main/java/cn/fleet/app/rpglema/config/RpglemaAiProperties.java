package cn.fleet.app.rpglema.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "nex.rpglema.ai")
public class RpglemaAiProperties {
    private boolean enabled = false;
    private String provider = "deepseek";
    private String baseUrl = "https://api.deepseek.com";
    private String model = "deepseek-v4-flash";
    private String apiKey;
    private int timeoutSeconds = 30;
    private int maxInputChars = 12000;
    private int maxOutputChars = 16000;
}
