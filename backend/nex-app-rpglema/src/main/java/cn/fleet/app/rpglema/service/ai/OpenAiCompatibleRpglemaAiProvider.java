package cn.fleet.app.rpglema.service.ai;

import cn.fleet.app.rpglema.config.RpglemaAiProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** OpenAI-compatible adapter. The API key is read from runtime configuration and is never persisted. */
@Component
public class OpenAiCompatibleRpglemaAiProvider implements RpglemaAiProvider {
    @Resource private RpglemaAiProperties properties;
    @Resource private ObjectMapper objectMapper;

    @Override
    public String generate(String prompt) throws Exception {
        if (properties.getApiKey() == null || properties.getApiKey().isBlank()) {
            throw new IllegalStateException("AI API key is not configured");
        }
        String body = objectMapper.writeValueAsString(Map.of(
                "model", properties.getModel(),
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "stream", false));
        HttpRequest request = HttpRequest.newBuilder(URI.create(trimSlash(properties.getBaseUrl()) + "/chat/completions"))
                .timeout(Duration.ofSeconds(properties.getTimeoutSeconds()))
                .header("Authorization", "Bearer " + properties.getApiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
        HttpResponse<String> response = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(properties.getTimeoutSeconds())).build()
                .send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("AI provider returned HTTP " + response.statusCode());
        }
        JsonNode content = objectMapper.readTree(response.body()).at("/choices/0/message/content");
        if (!content.isTextual() || content.asText().isBlank()) throw new IllegalStateException("AI provider returned empty content");
        return content.asText();
    }

    private static String trimSlash(String value) { return value.endsWith("/") ? value.substring(0, value.length() - 1) : value; }
}
