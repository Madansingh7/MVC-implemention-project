package view;

import model.ModelClient;
import javax.swing.JOptionPane;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** Swing event wiring. Authorization and edits are handled by the shared Controller. */
final class ViewInput {
    /** Prevents creation of instances of this event-binding utility. */
    private ViewInput() {}

    /** Connects the given View's controls to the Model client using the bindings for its window type. */
    static void bind(View view, ModelClient connection) {
        if (view instanceof SheetView sheet) {
            bindSheet(sheet, connection);
        } else if (view instanceof ChartView chart) {
            bindChart(chart, connection);
            if (chart instanceof PieView pie) bindPie(pie, connection);
            if (chart instanceof BarView bar) bindBar(bar, connection);
        }
    }

    /** Binds edits and row buttons in the given sheet to requests sent through the Model client. */
    private static void bindSheet(SheetView view, ModelClient model) {
        view.onEdit((cell, text) -> {
            String name = view.getName(cell[0]);
            if (cell[1] == 0) {
                if (InputCheck.validName(view.window(), text)) {
                    model.edit("RENAME", view.version(), name, text.trim(), view::showRejected);
                }
            } else {
                Double value = InputCheck.value(view.window(), text);
                if (value != null) set(view, model, view.version(), name, value);
            }
        });
        view.getAddButton().addActionListener(event -> {
            long version = view.version();
            String name = JOptionPane.showInputDialog(view.window(), "Category name:");
            if (name == null || !InputCheck.newName(view.window(), model, name)) return;
            String text = JOptionPane.showInputDialog(view.window(), "Value:");
            Double value = text == null ? null : InputCheck.value(view.window(), text);
            if (value != null) set(view, model, version, name.trim(), value);
        });
        view.getDeleteButton().addActionListener(event -> {
            String name = view.getSelectedName();
            if (name == null) view.showMessage("Select a row first.");
            else model.edit("DELETE", view.version(), name, "", view::showRejected);
        });
    }

    /** Binds the given chart's update, delete and add buttons to the Model client. */
    private static void bindChart(ChartView view, ModelClient model) {
        view.getUpdateButton().addActionListener(event -> {
            String name = view.getSelectedName();
            Double value = InputCheck.value(view.window(), view.getValueField().getText());
            if (name != null && value != null) {
                long version = view.editVersion();
                view.finishEdit();
                set(view, model, version, name, value);
            }
        });
        view.getDeleteButton().addActionListener(event -> {
            if (view.getSelectedName() != null) {
                model.edit("DELETE", view.version(), view.getSelectedName(), "", view::showRejected);
            }
        });
        view.getAddButton().addActionListener(event -> {
            String name = view.getNewNameField().getText();
            if (!InputCheck.newName(view.window(), model, name)) return;
            Double value = InputCheck.value(view.window(), view.getNewValueField().getText());
            if (value != null) {
                set(view, model, view.version(), name.trim(), value);
                view.getNewNameField().setText("");
                view.getNewValueField().setText("");
            }
        });
    }

    /** Binds a click on a pie slice to category selection and a value update through the Model client. */
    private static void bindPie(PieView view, ModelClient model) {
        view.addChartMouse(new MouseAdapter() {
            /** Uses the click location to select a slice, prompts for a value and submits it when valid. */
            @Override public void mouseClicked(MouseEvent event) {
                String name = view.categoryAt(event.getPoint());
                if (name == null) return;
                view.select(name);
                long version = view.version();
                String text = JOptionPane.showInputDialog(view.window(), "New value for " + name + ":");
                Double value = text == null ? null : InputCheck.value(view.window(), text);
                if (value != null) set(view, model, version, name, value);
            }
        });
    }

    /** Binds the given bar chart's drag preview and release action to the Model client. */
    private static void bindBar(BarView view, ModelClient model) {
        view.addChartMouse(new MouseAdapter() {
            private String name;
            private boolean dragged;
            private long version;

            /** Uses the press location to choose a bar and stores the revision at the start of the drag. */
            @Override public void mousePressed(MouseEvent event) {
                name = view.categoryAt(event.getPoint());
                dragged = false;
                version = view.version();
                if (name != null) view.select(name);
            }

            /** Uses the drag event's height to preview the selected bar's new value. */
            @Override public void mouseDragged(MouseEvent event) {
                if (name == null) return;
                dragged = true;
                view.preview(name, view.valueAt(event.getY()));
            }

            /** Uses the release height to calculate and submit the final value when a bar was dragged. */
            @Override public void mouseReleased(MouseEvent event) {
                if (name != null && dragged) {
                    double value = view.valueAt(event.getY());
                    view.preview(null, 0);
                    set(view, model, version, name, value);
                }
                name = null;
            }
        });
    }

    /** Sends a SET edit through the client using the given revision, category and value. Shows any rejection in the supplied View. */
    private static void set(View view, ModelClient model, long version, String name, double value) {
        model.edit("SET", version, name, Double.toString(value), view::showRejected);
    }
}
