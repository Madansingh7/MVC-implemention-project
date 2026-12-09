package model;

import java.util.*;

public final class Protocol {
    public static final String JOIN = "JOIN_SPLIT_1";
    /** Prevents creation of instances of this message-format utility. */
    private Protocol() {}
    /** Converts the given snapshot into a tab-separated DATA line and returns it. */
    public static String encode(Snapshot state) {
        StringBuilder line = new StringBuilder("DATA\t" + state.version());
        state.data().forEach((name, value) -> line.append('\t').append(name).append('\t').append(value));
        return line.toString();
    }
    /** Parses the given DATA line and returns a snapshot with its revision and values. */
    public static Snapshot decode(String line) {
        String[] part = line.split("\t", -1);
        if (part.length < 2 || !part[0].equals("DATA") || part.length % 2 != 0)
            throw new IllegalArgumentException("Invalid DATA message.");
        Map<String, Double> data = new LinkedHashMap<>();
        for (int i = 2; i < part.length; i += 2) data.put(part[i], Double.parseDouble(part[i+1]));
        return new Snapshot(Long.parseLong(part[1]), data);
    }
    /** Returns the given field text if it has no control characters. Rejects null or invalid text. */
    public static String field(String text) {
        if (text == null || text.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Invalid protocol field.");
        return text;
    }
}
