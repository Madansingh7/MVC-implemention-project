package view;

import model.Snapshot;
import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

// model page: shows the data like an excel sheet
public class SheetView extends View {
    private final DefaultTableModel table = new DefaultTableModel(
            new String[] {"Category", "Value", "Share"}, 0) {
        /** Returns whether the requested cell column can be edited. Category and value columns are editable. */
        @Override
        public boolean isCellEditable(int row, int column) {
            return column < 2;
        }

        /** Passes changed text and the supplied row and column to the edit handler. The displayed values update from the Model. */
        @Override
        public void setValueAt(Object value, int row, int column) {
            // the cell is not changed here, the controller asks the model first
            if (!value.toString().equals(getValueAt(row, column).toString())) {
                editHandler.accept(new int[] {row, column}, value.toString());
            }
        }
    };
    private final JTable grid = new JTable(table);
    private final JLabel status = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel total = new JLabel("Total: 0");
    private final JButton addButton = new JButton("Add Row");
    private final JButton deleteButton = new JButton("Delete Row");
    private final List<String> names = new ArrayList<>();
    private BiConsumer<int[], String> editHandler = (cell, text) -> { };
    private Snapshot pendingRefresh;


    /** Creates the Data Sheet, its table and its controls at the supplied horizontal position. */
    public SheetView(int x) {
        super("Model Page - Data Sheet");
        grid.setRowHeight(28);
        grid.setShowGrid(true);
        grid.setGridColor(Color.LIGHT_GRAY);
        grid.getTableHeader().setReorderingAllowed(false);
        grid.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        grid.addPropertyChangeListener("tableCellEditor", event -> {
            if (event.getNewValue() == null && pendingRefresh != null) {
                SwingUtilities.invokeLater(() -> {
                    if (!grid.isEditing() && pendingRefresh != null) update(pendingRefresh);
                });
            }
        });
        DefaultTableCellRenderer centre = new DefaultTableCellRenderer();
        centre.setHorizontalAlignment(SwingConstants.CENTER);
        grid.setDefaultRenderer(Object.class, centre);

        JPanel buttons = new JPanel();
        buttons.add(addButton);
        buttons.add(deleteButton);
        JPanel bottom = new JPanel(new BorderLayout());
        total.setHorizontalAlignment(SwingConstants.CENTER);
        JPanel summary = new JPanel(new GridLayout(2,1));
        summary.add(total); summary.add(status);
        bottom.add(summary, BorderLayout.NORTH);
        bottom.add(buttons, BorderLayout.SOUTH);

        add(new JScrollPane(grid), BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);
        setSize(420, 520);
        setLocation(x, 80);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
    }

    /** Takes a new snapshot and updates the sheet, or delays the refresh while a table cell is being edited. */
    @Override
    public void update(Snapshot state) {
        if (grid.isEditing()) {
            pendingRefresh = state;
            if (state.version() != version()) {
                status.setText("Model now at revision " + state.version() + ". This edit uses " + version() + ".");
            }
            return;
        }
        pendingRefresh = null;
        status.setText(" ");
        super.update(state);
    }

    /** Rebuilds rows, shares and the total from the supplied category values. */
    @Override
    public void dataChanged(Map<String, Double> data) {
        int selected = grid.getSelectedRow();
        names.clear();
        table.setRowCount(0);
        double sum = Format.total(data);
        data.forEach((name, value) -> {
            names.add(name);
            table.addRow(new Object[] {name, Format.number(value), Format.percent(value, sum)});
        });
        if (selected >= 0 && selected < names.size()) {
            grid.setRowSelectionInterval(selected, selected);
        }
        total.setText("Total: " + Format.number(sum));
    }

    /** Registers the callback that receives a changed cell's coordinates and new text. */
    public void onEdit(BiConsumer<int[], String> handler) {
        editHandler = handler;
    }

    /** Returns the category name stored at the supplied row index. */
    public String getName(int row) {
        return names.get(row);
    }

    /** Returns the category name on the selected row, or null if no row is selected. */
    public String getSelectedName() {
        int row = grid.getSelectedRow();
        return row < 0 ? null : names.get(row);
    }

    /** Returns the JTable used to display and edit the data. */
    public JTable getGrid() {
        return grid;
    }

    /** Returns the button that adds a new category row. */
    public JButton getAddButton() {
        return addButton;
    }

    /** Returns the button that deletes the selected row. */
    public JButton getDeleteButton() {
        return deleteButton;
    }

    /** Shows the supplied message in a dialog attached to the Data Sheet. */
    public void showMessage(String message) {
        JOptionPane.showMessageDialog(window(), message);
    }
}
