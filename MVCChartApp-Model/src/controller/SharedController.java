package controller;

import model.DataModel;
import model.Discovery;
import model.ModelReference;
import model.Observer;
import model.Protocol;
import model.Snapshot;
import model.ViewKind;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public final class SharedController implements AutoCloseable {
    private final DataModel model;
    private final EditArbiter edits;
    private final ModelReference reference;
    private final byte[] password;
    private final ServerSocket server;
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private final Set<Session> sessions = ConcurrentHashMap.newKeySet();
    private final Map<InetAddress, Attempts> attempts = new ConcurrentHashMap<>();
    private final java.util.concurrent.ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private DatagramSocket discovery;

    /** Creates a TCP controller for the given model, name, ID, password and port. Port zero requests a free port. */
    public SharedController(DataModel model, String name, String id, String password, int port) throws IOException {
        this.model = model;
        this.password = Protocol.field(password).getBytes(StandardCharsets.UTF_8);
        if (this.password.length == 0) throw new IllegalArgumentException("Password is required.");
        new ModelReference(name, id, "127.0.0.1", 1);
        server = new ServerSocket(port, 32, InetAddress.getByName("0.0.0.0"));
        reference = new ModelReference(name, id, "127.0.0.1", server.getLocalPort());
        edits = new EditArbiter(model);
    }

    /** Returns this Model's connection details, including the TCP port in use. */
    public ModelReference reference() { return reference; }
    /** Returns the current saved revision of the data model. */
    public long revision() { return model.getData().version(); }
    /** Returns the length of the edit priority window in milliseconds. */
    public int priorityWindowMillis() { return EditArbiter.WINDOW_MS; }

    /** Queues a head-terminal edit with the supplied revision, category and value. Returns a future for the outcome. */
    public CompletableFuture<EditResult> setFromHead(long revision, String category, String value) {
        return edits.submit(new EditArbiter.Edit("Head terminal", true, revision, "SET",
                Protocol.field(category), Protocol.field(value)));
    }

    /** Holds the success flag and message for one edit. */
    public record EditResult(boolean saved, String message) {}

    /** Starts accepting View connections and assigns each accepted socket to a worker. */
    public void start() {
        workers.submit(() -> {
            while (!server.isClosed()) {
                try {
                    Socket socket = server.accept();
                    sockets.add(socket);
                    if (server.isClosed()) {
                        closeQuietly(socket);
                        return;
                    }
                    workers.submit(() -> serve(socket));
                } catch (IOException error) {
                    if (!server.isClosed()) System.err.println("Could not accept a view: " + error.getMessage());
                    return;
                }
            }
        });
    }

    /** Starts discovery on the given UDP port and returns the UDP port actually in use. */
    public int startDiscovery(int port) throws IOException {
        discovery = new DatagramSocket(new InetSocketAddress("0.0.0.0", port));
        workers.submit(() -> {
            try { Discovery.announce(discovery, reference); }
            catch (IOException error) {
                if (!discovery.isClosed()) System.err.println("Discovery stopped. Use manual connection.");
            }
        });
        return discovery.getLocalPort();
    }

    /** Returns a sorted list of the connected Views' descriptions. */
    public List<String> availableSessions() {
        return sessions.stream().map(Session::details).sorted().toList();
    }

    /** Handles login and edits for an accepted socket. Sends replies and snapshots, then removes the Session on disconnect. */
    private void serve(Socket socket) {
        Session session = null;
        try (socket;
             var reader = new BufferedReader(new java.io.InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             var writer = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8)) {
            socket.setSoTimeout(8000);
            String hello = reader.readLine();
            if (hello == null) return;
            String[] parts = hello.split("\t", -1);
            if (parts.length != 5 || !parts[0].equals(Protocol.JOIN)) {
                writer.println("ERROR\tUse the Views ZIP made for this Model ZIP.");
                return;
            }
            String failure = login(socket.getInetAddress(), parts[1], parts[2]);
            if (failure != null) {
                writer.println("ERROR\t" + failure);
                return;
            }
            if (parts[3].isBlank() || parts[3].length() > 60) {
                writer.println("ERROR\tInvalid PC name.");
                return;
            }
            ViewKind view;
            try {
                view = ViewKind.valueOf(parts[4]);
            } catch (IllegalArgumentException invalid) {
                writer.println("ERROR\tSelect a Data Sheet, Pie Chart or Bar Chart.");
                return;
            }
            Session joined = new Session(socket, Protocol.field(parts[3]), view);
            session = joined;
            writer.println("OK\t" + reference.name() + "\t" + reference.id());
            socket.setSoTimeout(0);
            model.attach(joined);
            sessions.add(joined);
            System.out.println("Joined  " + joined.details());
            Thread sender = Thread.startVirtualThread(() -> writeSnapshots(joined, writer));
            try {
                handleMessages(reader, joined);
            } finally {
                sender.interrupt();
            }
        } catch (IOException | IllegalArgumentException ignored) {
            // Closing a view or losing the network disconnects this session.
        } finally {
            if (session != null) {
                model.detach(session);
                sessions.remove(session);
                System.out.println("Left    " + session.details());
            }
            sockets.remove(socket);
        }
    }

    /** Reads lines for the supplied Session. Passes valid edit lines to the arbiter and sends errors for malformed lines. */
    private void handleMessages(BufferedReader reader, Session session) throws IOException {
        String line;
        while ((line = reader.readLine()) != null) {
            String[] fields = line.split("\t", -1);
            try {
                if (fields.length == 6 && fields[0].equals("EDIT") && fields[1].matches("[0-9]{1,18}")) {
                    submitViewEdit(fields, session);
                } else {
                    session.send("ERROR\tInvalid edit or view message.");
                }
            } catch (IllegalArgumentException error) {
                session.send("ERROR\t" + error.getMessage());
                System.out.printf("Rejected %s  %s%n", session.device, error.getMessage());
            }
        }
    }

    /** Reads edit fields for the given Session, queues the edit and sends its outcome using the request ID. */
    private void submitViewEdit(String[] fields, Session session) {
        String id = fields[1];
        try {
            long revision = Long.parseLong(fields[2]);
            if (revision < 0 || !fields[3].matches("SET|RENAME|DELETE")) {
                throw new IllegalArgumentException("The request contains an invalid revision or edit operation.");
            }
            var edit = new EditArbiter.Edit(session.device + " / " + session.view.title(), false, revision, fields[3],
                    Protocol.field(fields[4]), Protocol.field(fields[5]));
            edits.submit(edit).thenAccept(result -> session.result(id, result));
        } catch (IllegalArgumentException error) {
            session.result(id, new EditResult(false, "The Model could not read the edit. " + error.getMessage()));
        }
    }

    /** Checks the source address, Model ID and supplied password. Returns null on success or a login error message. */
    private String login(InetAddress address, String id, String sent) {
        var history = attempts.computeIfAbsent(address, ignored -> new Attempts());
        synchronized (history) {
            long now = System.nanoTime();
            if (history.until != 0 && history.until - now > 0) return "Too many attempts. Try again in one minute.";
            if (history.until != 0) {
                history.count = 0;
                history.until = 0;
            }
            if (reference.id().equalsIgnoreCase(id)
                    && MessageDigest.isEqual(password, sent.getBytes(StandardCharsets.UTF_8))) {
                history.count = 0;
                return null;
            }
            if (++history.count >= 3) {
                history.until = now + TimeUnit.MINUTES.toNanos(1);
                return "Incorrect ID or password. Try again in one minute.";
            }
            return "Incorrect Model ID or password.";
        }
    }

    /** Writes queued messages for the Session to the supplied writer, sends idle PING messages and closes the socket when done. */
    private static void writeSnapshots(Session session, PrintWriter out) {
        try {
            while (!session.socket.isClosed()) {
                String line = session.messages.poll(4, TimeUnit.SECONDS);
                out.println(line == null ? "PING" : line);
                if (out.checkError()) return;
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        } finally {
            closeQuietly(session.socket);
        }
    }

    /** Closes the given socket and ignores any I/O error during cleanup. */
    private static void closeQuietly(Socket socket) {
        try { socket.close(); } catch (IOException ignored) { }
    }

    /** Closes the TCP server, discovery socket and connected sockets, then stops the workers and edit arbiter. */
    @Override public void close() throws IOException {
        server.close();
        if (discovery != null) discovery.close();
        sockets.forEach(SharedController::closeQuietly);
        workers.close();
        edits.close();
    }

    private static final class Attempts {
        private int count;
        private long until;
    }

    private static final class Session extends Observer {
        private final Socket socket;
        private final String device;
        private final LinkedBlockingQueue<String> messages = new LinkedBlockingQueue<>(128);
        private final ViewKind view;

        /** Creates a Session that holds the given socket, device name and View type. */
        Session(Socket socket, String device, ViewKind view) {
            this.socket = socket;
            this.device = device;
            this.view = view;
        }

        /** Returns the Session's device name, IP address and View title as display text. */
        String details() {
            return device + " (" + socket.getInetAddress().getHostAddress() + ") | " + view.title();
        }

        /** Queues the given line for sending. Closes the connection if its queue is full. */
        void send(String line) {
            if (!messages.offer(line)) closeQuietly(socket);
        }

        /** Queues a reply with the request ID, edit success status and result message. */
        void result(String id, EditResult result) {
            send("RESULT\t" + id + "\t" + (result.saved ? "OK" : "REJECTED") + "\t" + result.message);
        }

        /** Encodes the supplied snapshot as a DATA message and queues it for this View. */
        @Override public void update(Snapshot snapshot) {
            send(Protocol.encode(snapshot));
        }
    }
}
