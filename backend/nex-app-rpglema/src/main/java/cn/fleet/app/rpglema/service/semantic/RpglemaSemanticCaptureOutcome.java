package cn.fleet.app.rpglema.service.semantic;

public record RpglemaSemanticCaptureOutcome(boolean complete, int factCount, String diagnosticCode) {
    public static RpglemaSemanticCaptureOutcome success(int factCount) {
        return new RpglemaSemanticCaptureOutcome(true, factCount, null);
    }

    public static RpglemaSemanticCaptureOutcome partial(String diagnosticCode) {
        return new RpglemaSemanticCaptureOutcome(false, 0, diagnosticCode);
    }
}
