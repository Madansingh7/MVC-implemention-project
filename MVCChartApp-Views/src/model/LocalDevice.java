package model;

public final class LocalDevice {
    /** Prevents creation of instances of this device-name utility. */
    private LocalDevice() {}

    /** Reads the computer or host name and returns a cleaned label, or PC when no usable name is available. */
    public static String name() {
        String name = System.getenv("COMPUTERNAME");
        if (name == null || name.isBlank()) name = System.getenv("HOSTNAME");
        if (name == null || name.isBlank()) return "PC";
        String safe = name.replaceAll("\\p{Cntrl}", "").strip();
        if (safe.isBlank()) return "PC";
        return safe.substring(0, Math.min(50, safe.length()));
    }
}
