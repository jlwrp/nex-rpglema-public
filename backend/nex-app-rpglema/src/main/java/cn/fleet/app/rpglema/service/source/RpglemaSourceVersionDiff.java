package cn.fleet.app.rpglema.service.source;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Pure, case-insensitive path comparison for a proposed complete source version. */
public final class RpglemaSourceVersionDiff {
    private RpglemaSourceVersionDiff() {}

    public enum Mode { MERGE, REPLACE }
    public enum Change { ADDED, MODIFIED, SAME, NOT_PROVIDED }
    public record Entry(String path, String checksum) {}
    public record Item(String path, Change change) {}
    public record Preview(List<Item> items, List<Entry> result, boolean changed) {}

    public static Preview compare(List<Entry> base, List<Entry> incoming, Mode mode) {
        Objects.requireNonNull(mode, "mode");
        Map<String, Entry> previous = index(base);
        Map<String, Entry> proposed = index(incoming);
        if (proposed.isEmpty()) throw new IllegalArgumentException("empty import");
        Map<String, Entry> result = new LinkedHashMap<>();
        List<Item> items = new ArrayList<>();
        boolean changed = false;
        for (var pair : proposed.entrySet()) {
            Entry old = previous.get(pair.getKey());
            Entry value = pair.getValue();
            Change change = old == null ? Change.ADDED
                    : old.checksum().equalsIgnoreCase(value.checksum()) ? Change.SAME : Change.MODIFIED;
            items.add(new Item(value.path(), change));
            result.put(pair.getKey(), change == Change.SAME ? old : value);
            changed |= change != Change.SAME;
        }
        for (var pair : previous.entrySet()) {
            if (proposed.containsKey(pair.getKey())) continue;
            items.add(new Item(pair.getValue().path(), Change.NOT_PROVIDED));
            if (mode == Mode.MERGE) result.put(pair.getKey(), pair.getValue());
            else changed = true;
        }
        return new Preview(List.copyOf(items), List.copyOf(result.values()), changed);
    }

    private static Map<String, Entry> index(List<Entry> entries) {
        Map<String, Entry> result = new LinkedHashMap<>();
        for (Entry item : Objects.requireNonNull(entries, "entries")) {
            Objects.requireNonNull(item, "entry");
            String path = normalize(item.path());
            String checksum = Objects.requireNonNull(item.checksum(), "checksum");
            if (!checksum.matches("(?i)[a-f0-9]{64}")) throw new IllegalArgumentException("invalid checksum");
            String key = path.toLowerCase(Locale.ROOT);
            if (result.putIfAbsent(key, new Entry(path, checksum.toLowerCase(Locale.ROOT))) != null)
                throw new IllegalArgumentException("duplicate source path");
        }
        return result;
    }

    private static String normalize(String raw) {
        String path = Objects.requireNonNull(raw, "path").replace('\\', '/');
        if (path.isBlank() || path.startsWith("/") || path.contains(":") || path.indexOf('\0') >= 0)
            throw new IllegalArgumentException("invalid source path");
        for (String part : path.split("/", -1)) {
            if (part.isBlank() || part.equals(".") || part.equals(".."))
                throw new IllegalArgumentException("invalid source path");
        }
        return path;
    }
}
