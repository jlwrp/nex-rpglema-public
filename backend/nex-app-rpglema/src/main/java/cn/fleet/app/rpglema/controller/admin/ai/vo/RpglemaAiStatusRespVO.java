package cn.fleet.app.rpglema.controller.admin.ai.vo;

public record RpglemaAiStatusRespVO(boolean enabled, String provider, String model, boolean apiKeyConfigured,
                                    int timeoutSeconds, int maxInputChars, int maxOutputChars) {
}
