package view;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.LinkedHashMap;
import java.util.Map;

// view 2: bar chart
public class BarView extends ChartView {
    private static final int SLOT = 70;
    private final Map<String, Rectangle> columns = new LinkedHashMap<>();
    private double scale;
    private int base;
    private String dragName;
    private double dragValue;

    /** Creates the bar chart window at the supplied horizontal position. */
    public BarView(int x) {
        super("View 2 - Bar Chart", x);
    }


    /** Returns the preferred drawing size based on the number of bars. */
    @Override
    protected Dimension chartSize() {
        return new Dimension(40 + data.size() * SLOT, 250);
    }

    /** Draws bars in the supplied graphics area and records where each bar can be selected. */
    @Override
    protected void drawChart(Graphics2D g, int width, int height) {
        columns.clear();
        if (data.isEmpty()) {
            g.drawString("No data to show", width / 2 - 55, height / 2);
            return;
        }
        double max = data.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
        base = height - 30;
        // keep some space above the tallest bar so it can be dragged higher
        if (dragName == null) {
            scale = (base - 20) / (Math.max(max, 1) * 1.25);
        }
        int slot = Math.max(SLOT, (width - 40) / data.size());
        int barWidth = Math.min(80, slot * 3 / 5);
        int i = 0;
        for (Map.Entry<String, Double> entry : data.entrySet()) {
            double value = entry.getKey().equals(dragName) ? dragValue : entry.getValue();
            int barHeight = (int) (value * scale);
            int left = 20 + i * slot + (slot - barWidth) / 2;
            columns.put(entry.getKey(), new Rectangle(left, 0, barWidth, base));
            g.setColor(Format.color(i));
            g.fillRect(left, base - barHeight, barWidth, barHeight);
            g.setColor(Color.BLACK);
            drawCentred(g, Format.number(value), left + barWidth / 2, base - barHeight - 5);
            drawCentred(g, entry.getKey(), left + barWidth / 2, base + 18);
            i++;
        }
        g.drawLine(20, base, width - 20, base);
    }

    /** Returns the category under the supplied point, or null if it is outside the selectable bars. */
    public String categoryAt(Point point) {
        for (Map.Entry<String, Rectangle> entry : columns.entrySet()) {
            if (entry.getValue().contains(point)) {
                return entry.getKey();
            }
        }
        return null;
    }

    // value that matches a mouse height, as a whole number
    /** Converts the supplied mouse height to a rounded value between zero and one trillion. */
    public double valueAt(int y) {
        return Math.min(1e12, Math.max(0, Math.round((base - y) / scale)));
    }

    // show the bar while it is being dragged, null to stop
    /** Shows the supplied category and value during dragging. A null name clears the preview. */
    public void preview(String name, double value) {
        dragName = name;
        dragValue = value;
        chart.repaint();
    }

    /** Draws the given text with the supplied graphics, centred at x and placed on baseline y. */
    private void drawCentred(Graphics2D g, String text, int x, int y) {
        g.drawString(text, x - g.getFontMetrics().stringWidth(text) / 2, y);
    }
}
