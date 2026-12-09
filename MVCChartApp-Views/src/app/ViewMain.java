package app;

import model.ModelClient;
import model.ViewKind;
import view.BarView;
import view.PieView;
import view.SheetView;
import view.View;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.lang.reflect.InvocationTargetException;

public final class ViewMain {
    /** Prevents creation of instances of this window launcher. */
    private ViewMain() {}

    /** Opens the requested View with the given client on Swing's event thread, then starts listening for Model updates. */
    public static void open(ModelClient client, ViewKind kind)
            throws InterruptedException, InvocationTargetException {
        SwingUtilities.invokeAndWait(() -> {
            View window = switch (kind) {
                case SHEET -> new SheetView(20);
                case PIE -> new PieView(20);
                case BAR -> new BarView(20);
            };
            client.setErrorHandler(window::showMessage);
            client.setStatusHandler(window::showConnection);
            var screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            window.window().setLocation(screen.x + 30 + 70 * kind.ordinal(), screen.y + 60 + 45 * kind.ordinal());
            window.initialize(client);
            window.window().addWindowListener(new WindowAdapter() {
                /** Handles the window-closed event by closing that window's Model client. */
                @Override public void windowClosed(WindowEvent event) { client.close(); }
            });
            window.activate();
            client.start();
        });
    }
}
