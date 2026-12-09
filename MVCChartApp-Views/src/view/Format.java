package view;

import java.awt.Color;
import java.util.Locale;
import java.util.Map;

// small helpers used by all the pages
public class Format {
    private static final Color[] COLORS = {
        new Color(66, 133, 244), new Color(234, 67, 53), new Color(251, 188, 5),
        new Color(52, 168, 83), new Color(155, 89, 182), new Color(0, 172, 193),
        new Color(255, 112, 67), new Color(121, 134, 203)
    };

    /** Returns a colour for the supplied nonnegative index, using the palette first and calculated colours thereafter. */
    static Color color(int index) {
        if (index < COLORS.length) {
            return COLORS[index];
        }
        return Color.getHSBColor((index * 0.618034f) % 1, 0.65f, 0.85f);
    }

    /** Returns the supplied number as plain decimal text with trailing zeros removed. */
    public static String number(double value) {
        return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    /** Returns the sum of all values in the supplied category map. */
    static double total(Map<String, Double> data) {
        return data.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    /** Returns the given value's share of the total as a one-decimal percentage. A zero total gives zero percent. */
    static String percent(double value, double total) {
        return String.format(Locale.ROOT, "%.1f%%", total == 0 ? 0 : value * 100 / total);
    }
}
