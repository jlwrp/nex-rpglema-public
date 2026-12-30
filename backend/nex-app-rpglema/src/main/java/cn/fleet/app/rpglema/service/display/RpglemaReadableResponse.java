package cn.fleet.app.rpglema.service.display;

import java.util.Map;

/** Additive display labels; identifiers remain unchanged for navigation and auditing. */
public interface RpglemaReadableResponse {
    void setReferenceNames(Map<String, String> names);
}
