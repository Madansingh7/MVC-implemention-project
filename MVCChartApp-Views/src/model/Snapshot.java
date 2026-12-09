package model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Stores a revision number and an immutable map of category values. */
public record Snapshot(long version, Map<String, Double> data) {
    /** Creates a snapshot from the given revision and makes a read-only copy of the input values. */
    public Snapshot {
        data = Collections.unmodifiableMap(new LinkedHashMap<>(data));
    }
}
