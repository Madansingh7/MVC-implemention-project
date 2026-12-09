package model;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.WRITE;

/** A committed file contains both the change and the resulting snapshot. */
final class ChangeLog implements AutoCloseable {
    private final Path directory;
    private final FileChannel owner;
    private final FileLock lock;

    /** Creates the log in the supplied directory and locks it for exclusive use. */
    ChangeLog(Path directory) throws IOException {
        this.directory = Files.createDirectories(directory);
        owner = FileChannel.open(directory.resolve(".owner"), CREATE, WRITE);
        try {
            lock = owner.tryLock();
            if (lock == null) throw new IOException("The data directory is already in use.");
        } catch (IOException | RuntimeException error) {
            owner.close();
            throw error;
        }
    }

    /** Reads the latest revision file. Returns its snapshot or null if the log is empty. */
    Snapshot load() throws IOException {
        try (var files = Files.list(directory)) {
            var latest = files.filter(path -> path.getFileName().toString().matches("[0-9]{19}\\.tsv"))
                    .max(Comparator.naturalOrder());
            if (latest.isEmpty()) return null;
            var lines = Files.readAllLines(latest.get(), StandardCharsets.UTF_8);
            if (lines.size() != 2 || !lines.getFirst().startsWith("CHANGE\t")) {
                throw new IOException("The latest saved change is invalid.");
            }
            Snapshot snapshot = Protocol.decode(lines.get(1));
            if (!latest.get().equals(file(snapshot.version()))) {
                throw new IOException("The latest saved version does not match its file.");
            }
            return snapshot;
        }
    }

    /** Saves the operation, category, old and new values and resulting snapshot in one revision file. */
    void commit(Snapshot snapshot, String operation, String name, String before, String after) throws IOException {
        String entry = String.join("\t", "CHANGE", Long.toString(snapshot.version()), Instant.now().toString(),
                operation, name, before, after);
        byte[] data = (entry + "\n" + Protocol.encode(snapshot) + "\n").getBytes(StandardCharsets.UTF_8);
        Path temp = Files.createTempFile(directory, ".pending-", ".tmp");
        try {
            try (var channel = FileChannel.open(temp, WRITE)) {
                var buffer = ByteBuffer.wrap(data);
                while (buffer.hasRemaining()) channel.write(buffer);
                channel.force(true);
            }
            Files.move(temp, file(snapshot.version()), ATOMIC_MOVE);
        } catch (IOException error) {
            try { Files.deleteIfExists(temp); } catch (IOException cleanup) { error.addSuppressed(cleanup); }
            throw error;
        }
    }

    /** Reads history backwards from the given revision and returns up to the requested number of entries. */
    List<String> recent(long version, int limit) throws IOException {
        var entries = new ArrayList<String>();
        for (long current = version; current > 0 && entries.size() < limit; current--) {
            try (var reader = Files.newBufferedReader(file(current), StandardCharsets.UTF_8)) {
                entries.add(reader.readLine());
            }
        }
        return entries;
    }

    /** Returns the path for the supplied revision number in the log directory. */
    private Path file(long version) {
        return directory.resolve(String.format(Locale.ROOT, "%019d.tsv", version));
    }

    /** Releases the directory lock and closes the file channel that owns it. */
    @Override public void close() throws IOException {
        try { lock.close(); } finally { owner.close(); }
    }
}
