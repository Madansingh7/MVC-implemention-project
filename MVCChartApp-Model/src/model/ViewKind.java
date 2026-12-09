package model;

public enum ViewKind {
    SHEET("Data Sheet"), PIE("Pie Chart"), BAR("Bar Chart");

    private final String title;

    /** Stores the given display title for this View type. */
    ViewKind(String title) { this.title = title; }

    /** Returns the display title for this View type. */
    public String title() { return title; }
}
