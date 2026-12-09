package view;



import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.util.LinkedHashMap;
import java.util.Map;

// common window for pie and bar pages: chart on top, controller inputs below
public abstract class ChartView extends View {
    private final JComboBox<String> category = new JComboBox<>();
    private long editVersion = -1;
    private boolean refreshing;
    private boolean dirty;
    private final JTextField value = new JTextField(5);
    private final JButton updateButton = new JButton("Update");
    private final JButton deleteButton = new JButton("Delete");
    private final JTextField newName = new JTextField(5);
    private final JTextField newValue = new JTextField(5);
    private final JButton addButton = new JButton("Add");
    protected Map<String, Double> data = new LinkedHashMap<>();

    protected final JPanel chart = new JPanel() {
        /** Returns the chart panel's preferred size using the current chart layout. */
        @Override
        public Dimension getPreferredSize() {
            return chartSize();
        }

        /** Paints the chart into the supplied graphics context at the panel's current size. */
        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            drawChart(g2, getWidth(), getHeight());
        }
    };

    /** Creates the common chart window and editing controls from the supplied title and horizontal position. */
    protected ChartView(String title, int x) {
        super(title);
        chart.setBackground(Color.WHITE);

        JPanel pick = new JPanel();
        pick.add(new JLabel("Category"));
        pick.add(category);
        pick.add(new JLabel("Value"));
        pick.add(value);

        JPanel change = new JPanel();
        change.add(updateButton);
        change.add(deleteButton);

        JPanel create = new JPanel();
        create.add(new JLabel("New"));
        create.add(newName);
        create.add(new JLabel("Value"));
        create.add(newValue);
        create.add(addButton);

        JPanel controls = new JPanel(new GridLayout(3, 1));
        controls.setBorder(BorderFactory.createTitledBorder("Controller"));
        controls.add(pick);
        controls.add(change);
        controls.add(create);

        add(new JScrollPane(chart), BorderLayout.CENTER);
        add(controls, BorderLayout.SOUTH);
        setSize(420, 520);
        setLocation(x, 80);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        // show the current value of the chosen category
        category.addActionListener(e -> {
            if (refreshing) return;
            dirty = false; editVersion = version(); refreshing=true;
            Double current = data.get(getSelectedName());
            value.setText(current == null ? "" : Format.number(current));
            refreshing=false;
        });
        value.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            /** Marks the first user edit as unsaved and records its starting revision. */
            private void changed() { if (!refreshing && !dirty) { dirty = true; editVersion = version(); } }
            /** Handles a text insertion event by recording that the user changed the draft. */
            public void insertUpdate(javax.swing.event.DocumentEvent e) { changed(); }
            /** Handles a text removal event by recording that the user changed the draft. */
            public void removeUpdate(javax.swing.event.DocumentEvent e) { changed(); }
            /** Handles a document change event by recording that the user changed the draft. */
            public void changedUpdate(javax.swing.event.DocumentEvent e) { changed(); }
        });
    }

    /** Returns the draft's starting revision while editing, or the displayed revision otherwise. */
    public long editVersion() { return dirty ? editVersion : version(); }
    /** Clears the flag that marks the chart input as an unsaved draft. */
    public void finishEdit() { dirty=false; }

    /** Draws the current chart using the supplied graphics and available width and height. */
    protected abstract void drawChart(Graphics2D g, int width, int height);

    // size needed to draw every category, the page scrolls if it is bigger than the window
    /** Returns the drawing size the chart needs for its current values. */
    protected abstract Dimension chartSize();

    // lets the controller react to the mouse on the chart
    /** Registers the given adapter for both mouse clicks and mouse movement on the chart. */
    public void addChartMouse(MouseAdapter mouse) {
        chart.addMouseListener(mouse);
        chart.addMouseMotionListener(mouse);
    }

    /** Selects the category with the given name in the chart's dropdown. */
    public void select(String name) {
        category.setSelectedItem(name);
    }

    /** Replaces the chart data with the supplied values and redraws it, preserving the draft when its category remains. */
    @Override
    public void dataChanged(Map<String, Double> newData) {
        String selected = getSelectedName();
        data = newData;
        refreshing = true;
        String draft = value.getText();
        category.removeAllItems();
        for (String name : data.keySet()) {
            category.addItem(name);
        }
        if (selected != null && data.containsKey(selected)) {
            category.setSelectedItem(selected);
        }
        if (dirty && selected != null && data.containsKey(selected)) value.setText(draft);
        else { dirty=false; Double current=data.get(getSelectedName()); value.setText(current == null ? "" : Format.number(current)); }
        refreshing=false;
        chart.revalidate();
        chart.repaint();
    }

    /** Returns the selected category name, or null if none is selected. */
    public String getSelectedName() {
        return (String) category.getSelectedItem();
    }

    /** Returns the dropdown used to select a category. */
    public JComboBox<String> getCategoryBox() {
        return category;
    }

    /** Returns the text field for the selected category's value. */
    public JTextField getValueField() {
        return value;
    }

    /** Returns the text field for the name of a new category. */
    public JTextField getNewNameField() {
        return newName;
    }

    /** Returns the text field for the value of a new category. */
    public JTextField getNewValueField() {
        return newValue;
    }

    /** Returns the button that submits a change to the selected category. */
    public JButton getUpdateButton() {
        return updateButton;
    }

    /** Returns the button that removes the selected category. */
    public JButton getDeleteButton() {
        return deleteButton;
    }

    /** Returns the button that creates a new category. */
    public JButton getAddButton() {
        return addButton;
    }

    /** Shows the given message in a dialog attached to this chart window. */
    public void showMessage(String message) {
        JOptionPane.showMessageDialog(window(), message);
    }
}
