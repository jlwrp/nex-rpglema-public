package cn.fleet.app.rpglema.service.analysis;

import lombok.Data;
import java.util.ArrayList;
import java.util.List;

/** Declarations only: device files are not tables; exported symbols are not implementations. */
@Data
public class RpglemaStructureFacts {
    private String scope = "STRUCTURE_ONLY";
    private List<RecordFormat> records = new ArrayList<>();
    private List<DeviceField> fields = new ArrayList<>();
    private List<Binding> bindings = new ArrayList<>();
    @Data public static class RecordFormat {
        private String name; private int line; private String description;
        private List<String> keywords = new ArrayList<>();
    }
    @Data public static class DeviceField {
        private String name; private String recordFormat; private int line;
        private Integer length; private Integer scale; private String dataType; private String usage;
        private boolean conditional; private String description; private String reference;
        private List<String> keywords = new ArrayList<>();
    }
    @Data public static class Binding {
        private String kind; private String value; private String level; private int line; private int endLine;
    }
    public int factCount() { return records.size() + fields.size() + bindings.size(); }
}
