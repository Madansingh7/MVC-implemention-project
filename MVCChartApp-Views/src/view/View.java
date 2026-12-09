package view;

import model.ModelClient;
import model.Observer;
import model.Snapshot;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import java.awt.Component;
import java.util.Map;

public abstract class View extends Observer {
    protected final JFrame frame;
    protected long displayedVersion = -1;
    private String title;

    /** Creates the base window with the given title. */
    protected View(String title) { frame = new JFrame(title); }
    /** Returns the Swing frame for this View. */
    public JFrame window() { return frame; }
    /** Binds the given Model client to the View's controls and registers the View for snapshot updates. */
    public void initialize(ModelClient connection) {
        title = frame.getTitle() + " | " + connection.model().name();
        showConnection(true);
        ViewInput.bind(this, connection);
        connection.addListener(this);
    }

    /** Updates the window title from the given connection state, showing Reconnecting when disconnected. */
    public void showConnection(boolean connected) {
        frame.setTitle(connected ? title : title + " | Reconnecting");
    }

    /** Returns the revision currently displayed in this View. */
    public long version() { return displayedVersion; }
    /** Makes this View's window visible. */
    public void activate() { frame.setVisible(true); }
    /** Passes the supplied category values to the View's renderer. */
    public void display(Map<String, Double> data) { dataChanged(data); }
    /** Lets the specific View redraw itself from the supplied category values. */
    public abstract void dataChanged(Map<String, Double> data);
    /** Stores the supplied snapshot's revision and displays its category values. */
    @Override public void update(Snapshot state) { displayedVersion = state.version(); display(state.data()); }
    /** Adds the supplied Swing component to the frame using the given layout constraints. */
    protected void add(Component component, Object constraints) { frame.add(component, constraints); }
    /** Sets the frame size to the supplied width and height in pixels. */
    protected void setSize(int width, int height) { frame.setSize(width, height); }
    /** Moves the frame to the supplied screen coordinates. */
    protected void setLocation(int x, int y) { frame.setLocation(x, y); }
    /** Sets the frame's close behaviour to the supplied Swing operation. */
    protected void setDefaultCloseOperation(int operation) { frame.setDefaultCloseOperation(operation); }
    /** Shows the supplied text in a message dialog attached to the frame. */
    public void showMessage(String message) { JOptionPane.showMessageDialog(frame, message); }

    /** Displays the supplied rejection reason in a scrollable warning if the frame is still open. */
    public void showRejected(String message) {
        if (!frame.isDisplayable()) return;
        var details = new JTextArea(message, 6, 46);
        details.setLineWrap(true);
        details.setWrapStyleWord(true);
        details.setEditable(false);
        JOptionPane.showMessageDialog(frame, new JScrollPane(details), "Edit rejected", JOptionPane.WARNING_MESSAGE);
    }
}
