package model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public final class ControllerConnection implements AutoCloseable {
    private final Socket socket;
    private final BufferedReader reader;
    private final PrintWriter writer;
    private final ModelReference model;
    private final Snapshot initial;

    /** Connects to the supplied Model using the password, device and View type. Verifies login and reads the initial snapshot. */
    public ControllerConnection(ModelReference target, String password, String device, ViewKind view) throws IOException {
        socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(target.host(), target.port()), 3500);
            socket.setSoTimeout(8000);
            reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
            send(String.join("\t", Protocol.JOIN, target.id(), Protocol.field(password), Protocol.field(device), view.name()));
            String reply = reader.readLine();
            if (reply == null) throw new IOException("The head closed the connection.");
            if (reply.startsWith("ERROR\t")) throw new JoinRejected(reply.substring(6));

            String[] fields = reply.split("\t", -1);
            if (fields.length != 3 || !fields[0].equals("OK") || !fields[2].equalsIgnoreCase(target.id())) {
                throw new IOException("The selected head is running a different project.");
            }
            model = new ModelReference(fields[1], fields[2], target.host(), target.port());
            String frame = reader.readLine();
            if (frame == null) throw new IOException("Could not load the Model's data.");
            initial = Protocol.decode(frame);
            socket.setSoTimeout(16000);
        } catch (IOException | RuntimeException error) {
            try { socket.close(); } catch (IOException cleanup) { error.addSuppressed(cleanup); }
            throw error;
        }
    }

    /** Returns the verified Model reference for the open connection. */
    public ModelReference model() { return model; }
    /** Returns the initial snapshot received during login. */
    public Snapshot initial() { return initial; }
    /** Returns the next line received from the Controller, or null when the connection ends. */
    public String read() throws IOException { return reader.readLine(); }

    /** Writes the given command line to the Controller. Reports a failed send as an I/O error. */
    public synchronized void send(String command) throws IOException {
        writer.println(command);
        if (writer.checkError()) throw new IOException("The view is disconnected from the head.");
    }

    /** Closes the socket used by this connection. */
    @Override public void close() throws IOException { socket.close(); }

    public static final class JoinRejected extends IOException {
        /** Creates a login rejection exception containing the given message. */
        JoinRejected(String message) { super(message); }
    }
}
