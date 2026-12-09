package model;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

public final class ModelClient implements AutoCloseable {
    private final ModelReference model;
    private final String password;
    private final String device;
    private final List<Observer> observers = new ArrayList<>();
    private final Map<String, Pending> pending = new LinkedHashMap<>();
    private final ExecutorService outgoing = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("mvc-view-writer").factory());
    private final ViewKind view;
    private volatile ControllerConnection connection;
    private volatile boolean closed;
    private Thread readerThread;

    // Swing and these callbacks use the event-dispatch thread.
    private Snapshot state;
    private long nextEdit;
    private boolean connected = true;
    private Consumer<String> errors = message -> {};
    private Consumer<Boolean> status = value -> {};

    /** Connects to the target Model with the given password, device and View type. Stores the verified Model and initial snapshot. */
    public ModelClient(ModelReference target, String password, String device, ViewKind view) throws IOException {
        this.password = password;
        this.device = device;
        this.view = view;
        connection = new ControllerConnection(target, password, device, view);
        model = connection.model();
        state = connection.initial();
    }

    /** Returns the reference to the selected and verified Model. */
    public ModelReference model() { return model; }
    /** Returns the values in the latest snapshot held by this client. */
    public Map<String, Double> getData() { return state.data(); }

    /** Registers the supplied observer and immediately gives it the current snapshot. */
    public void addListener(Observer observer) {
        observers.add(observer);
        observer.update(state);
    }

    /** Sets the callback that receives error messages for this client. */
    public void setErrorHandler(Consumer<String> handler) { errors = handler; }
    /** Sets the callback that receives changes in connection status. */
    public void setStatusHandler(Consumer<Boolean> handler) { status = handler; }

    /** Starts the background thread that reads Model messages and handles reconnection. */
    public void start() {
        readerThread = Thread.startVirtualThread(this::listen);
    }

    /** Receives snapshots, results and errors, and reconnects to the selected Model after a network interruption. */
    private void listen() {
        while (!closed) {
            ControllerConnection active = connection;
            try {
                if (active == null) {
                    Thread.sleep(1500);
                    if (closed) return;
                    active = new ControllerConnection(model, password, device, view);
                    if (closed) return;
                    connection = active;
                    accept(active.initial());
                }

                String line;
                while (!closed && (line = active.read()) != null) {
                    if (line.startsWith("DATA\t")) accept(Protocol.decode(line));
                    else if (line.startsWith("RESULT\t")) receiveResult(line);
                    else if (line.startsWith("ERROR\t")) showError(line.substring(6));
                }
            } catch (ControllerConnection.JoinRejected error) {
                showError("The Model rejected reconnection. Close these views and join with the current details.");
                return;
            } catch (IOException | IllegalArgumentException ignored) {
                // Retry the same head after a network interruption.
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            } finally {
                closeQuietly(active);
                connection = null;
                ControllerConnection lost = active;
                if (lost != null) SwingUtilities.invokeLater(() -> failPending(lost));
                SwingUtilities.invokeLater(() -> setConnected(false));
            }
        }
    }

    /** Accepts the supplied snapshot on Swing's event thread and refreshes the Views when its contents change. */
    private void accept(Snapshot snapshot) {
        SwingUtilities.invokeLater(() -> {
            if (closed) return;
            setConnected(true);
            if (state.equals(snapshot)) return;
            state = snapshot;
            refreshViews();
        });
    }

    /** Sends the client's current snapshot to all its local observers. */
    private void refreshViews() {
        for (Observer observer : List.copyOf(observers)) observer.update(state);
    }

    /** Updates the connected flag to the given value and runs the status callback if it changed. */
    private void setConnected(boolean value) {
        if (!closed && connected != value) {
            connected = value;
            status.accept(value);
        }
    }

    /** Sends an edit with the operation, revision, category and argument. Calls onRejected if the client or Model rejects it. */
    public void edit(String operation, long version, String name, String argument, Consumer<String> onRejected) {
        ControllerConnection active = connection;
        if (closed) return;
        if (active == null) {
            onRejected.accept("The Model is disconnected. Wait for reconnection and submit the edit again.");
            return;
        }
        try {
            String id = Long.toString(++nextEdit);
            String command = String.join("\t", "EDIT", id, Long.toString(version), operation,
                    Protocol.field(name), Protocol.field(argument));
            pending.put(id, new Pending(active, onRejected));
            send(active, command, id);
        } catch (IllegalArgumentException error) {
            onRejected.accept(error.getMessage());
        }
    }

    /** Queues the command for the given connection. Uses the edit ID to report a connection change or a send failure. */
    private void send(ControllerConnection active, String command, String editId) {
        if (active == null || closed) return;
        try {
            outgoing.execute(() -> {
                if (active != connection) {
                    completeEdit(editId, "The connection changed before the edit was sent. Check the latest values and retry.");
                    return;
                }
                try { active.send(command); }
                catch (IOException error) {
                    closeQuietly(active);
                    completeEdit(editId, "The connection dropped before the result arrived. Check the latest value before retrying.");
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException error) {
            if (!closed) throw error;
        }
    }

    /** Reads the supplied RESULT line and completes the matching edit with success or the reason for rejection. */
    private void receiveResult(String line) {
        String[] result = line.split("\t", 4);
        if (result.length == 4) {
            completeEdit(result[1], result[2].equals("OK") ? null : result[3]);
        }
    }

    /** Removes the pending edit with the given ID. Refreshes Views and calls its rejection handler if a reason is supplied. */
    private void completeEdit(String id, String rejection) {
        if (id == null) return;
        SwingUtilities.invokeLater(() -> {
            Pending edit = pending.remove(id);
            if (!closed && edit != null && rejection != null) {
                refreshViews();
                edit.onRejected.accept(rejection);
            }
        });
    }

    /** Finds pending edits for the lost connection and reports that the Model did not confirm them. */
    private void failPending(ControllerConnection lost) {
        if (closed) return;
        var ids = pending.entrySet().stream().filter(entry -> entry.getValue().connection == lost)
                .map(Map.Entry::getKey).toList();
        ids.forEach(id -> completeEdit(id,
                "The connection dropped before the Model confirmed this edit. Check the latest value before retrying."));
    }

    /** Delivers the given error message to the registered callback on Swing's event thread. */
    private void showError(String message) {
        SwingUtilities.invokeLater(() -> {
            if (closed) return;
            errors.accept(message);
        });
    }

    /** Closes the supplied connection if present and ignores any I/O error during cleanup. */
    private static void closeQuietly(ControllerConnection connection) {
        if (connection == null) return;
        try { connection.close(); } catch (IOException ignored) { }
    }

    /** Marks this client closed, closes its connection and stops its reader and writer. */
    @Override public void close() {
        closed = true;
        closeQuietly(connection);
        if (readerThread != null) readerThread.interrupt();
        outgoing.shutdownNow();
    }

    /** Links an outstanding edit to the connection that sent it and the callback for a rejected or unconfirmed edit. */
    private record Pending(ControllerConnection connection, Consumer<String> onRejected) {}
}
