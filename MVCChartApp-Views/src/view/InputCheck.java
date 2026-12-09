package view;

import model.ModelClient;

import javax.swing.JOptionPane;
import java.awt.Component;

// checks what the user typed before sending it
class InputCheck {
    /** Parses text as a value from zero to one trillion. Returns the number or shows an error in the parent and returns null. */
    static Double value(Component parent, String text) {
        try {
            double value = Double.parseDouble(text.trim());
            if (value >= 0 && value <= 1e12) {
                return value;
            }
        } catch (NumberFormatException e) {
            // message shown below
        }
        JOptionPane.showMessageDialog(parent, "Enter a number from 0 to 1,000,000,000,000.");
        return null;
    }

    /** Checks the trimmed name and returns true when valid. Shows an error in the parent if it fails. */
    static boolean validName(Component parent, String name) {
        String text = name.trim();
        if (text.isEmpty() || text.length() > 30 || text.contains("\t")) {
            JOptionPane.showMessageDialog(parent, "Category name must have 1 to 30 characters.");
            return false;
        }
        return true;
    }

    /** Checks the name against the client's current categories. Returns true when valid and unused, or shows an error in the parent. */
    static boolean newName(Component parent, ModelClient model, String name) {
        if (!validName(parent, name)) {
            return false;
        }
        if (model.getData().containsKey(name.trim())) {
            JOptionPane.showMessageDialog(parent, "This category already exists.");
            return false;
        }
        return true;
    }
}
