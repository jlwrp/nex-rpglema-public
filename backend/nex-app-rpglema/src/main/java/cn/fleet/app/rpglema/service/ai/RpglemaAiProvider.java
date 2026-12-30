package cn.fleet.app.rpglema.service.ai;

public interface RpglemaAiProvider {
    String generate(String prompt) throws Exception;
}
