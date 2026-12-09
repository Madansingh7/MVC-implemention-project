package view;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.geom.Arc2D;
import java.util.LinkedHashMap;
import java.util.Map;

// view 1: pie chart
public class PieView extends ChartView {
    private static final int SIZE = 250;
    private final Map<String, Arc2D> slices = new LinkedHashMap<>();

    /** Creates the pie chart window at the supplied horizontal position. */
    public PieView(int x) {
        super("View 1 - Pie Chart", x);
    }


    /** Returns the preferred size of the pie chart and its category legend. */
    @Override
    protected Dimension chartSize() {
        return new Dimension(SIZE + 40, SIZE + 30 + data.size() * 20);
    }

    /** Draws slices and their legend in the supplied graphics area and records each slice for mouse selection. */
    @Override
    protected void drawChart(Graphics2D g, int width, int height) {
        slices.clear();
        double total = Format.total(data);
        int left = (width - SIZE) / 2;
        if (total == 0) {
            g.drawString("No data to show", width / 2 - 55, SIZE / 2);
        }
        double start = 90;
        int i = 0;
        int y = SIZE + 22;
        for (Map.Entry<String, Double> entry : data.entrySet()) {
            double angle = total == 0 ? 0 : entry.getValue() * 360 / total;
            Arc2D slice = new Arc2D.Double(left, 10, SIZE, SIZE, start, -angle, Arc2D.PIE);
            slices.put(entry.getKey(), slice);
            g.setColor(Format.color(i));
            g.fill(slice);
            g.fillRect(40, y, 12, 12);
            g.setColor(Color.BLACK);
            g.drawString(entry.getKey() + " = " + Format.number(entry.getValue())
                    + "  (" + Format.percent(entry.getValue(), total) + ")", 60, y + 11);
            start -= angle;
            y += 20;
            i++;
        }
    }

    // which category slice is under the mouse
    /** Returns the category under the supplied point, or null if no slice contains it. */
    public String categoryAt(Point point) {
        for (Map.Entry<String, Arc2D> entry : slices.entrySet()) {
            if (entry.getValue().contains(point)) {
                return entry.getKey();
            }
        }
        return null;
    }
}
