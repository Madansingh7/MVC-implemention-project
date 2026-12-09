package model;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;

public class DataModel implements AutoCloseable {
    private Map<String, Double> coreData = new LinkedHashMap<>();
    private final ChangeLog log;
    private final Set<Observer> setOfObservers = new LinkedHashSet<>();
    private final ReentrantLock lock = new ReentrantLock();
    private long version;

    /** Creates an in-memory model with default values and no change log. */
    public DataModel() {
        log = null;
        coreData.put("X", 10.0); coreData.put("Y", 20.0); coreData.put("Z", 30.0);
    }

    /** Creates a persistent model in the given directory and loads saved values or starts with defaults. */
    public DataModel(Path directory) throws IOException {
        log = new ChangeLog(directory);
        try {
            Snapshot saved = log.load();
            if (saved == null) {
                coreData.put("X", 10.0); coreData.put("Y", 20.0); coreData.put("Z", 30.0);
            } else {
                coreData.putAll(saved.data());
                version = saved.version();
            }
        } catch (IOException | RuntimeException error) {
            try { log.close(); } catch (IOException cleanup) { error.addSuppressed(cleanup); }
            throw error;
        }
    }
    /** Registers the given observer and immediately sends it the current snapshot. */
    public void attach(Observer observer) {
        lock.lock();
        try { setOfObservers.add(observer); observer.update(snapshot()); }
        finally { lock.unlock(); }
    }
    /** Removes the given observer from future data updates. */
    public void detach(Observer observer) {
        lock.lock();
        try { setOfObservers.remove(observer); } finally { lock.unlock(); }
    }
    /** Returns the number of observers currently registered. */
    public int observerCount() {
        lock.lock();
        try { return setOfObservers.size(); } finally { lock.unlock(); }
    }
    /** Returns a snapshot of the current values and revision while holding the model lock. */
    public Snapshot getData() {
        lock.lock();
        try { return snapshot(); } finally { lock.unlock(); }
    }
    /** Returns an immutable copy of the current revision and values. The caller holds the model lock. */
    private Snapshot snapshot() { return new Snapshot(version, coreData); }
    /** Sends a fresh snapshot to every registered observer. */
    public void notifyObservers() {
        lock.lock();
        try {
            Snapshot state = snapshot();
            for (Observer observer : List.copyOf(setOfObservers)) observer.update(state);
        } finally { lock.unlock(); }
    }
    /** Checks the expected revision, operation, category and argument. Saves a valid change and returns the resulting revision. */
    public long service(long expectedVersion, String operation, String name, String argument) {
        lock.lock();
        try {
            if (version != expectedVersion)
                throw new IllegalArgumentException("STALE: change rejected; current version " + version + ". Retry after refresh.");
            checkName(name);
            Map<String, Double> next = new LinkedHashMap<>(coreData);
            String before = Objects.toString(coreData.get(name), "");
            String after = "";
            switch (operation) {
                case "SET" -> {
                    double value = Double.parseDouble(argument);
                    if (!Double.isFinite(value) || value < 0 || value > 1e12)
                        throw new IllegalArgumentException("Value must be between 0 and 1e12.");
                    next.put(name, value);
                    after = Double.toString(value);
                }
                case "RENAME" -> {
                    checkName(argument);
                    if (!coreData.containsKey(name)) throw new IllegalArgumentException("Unknown category.");
                    if (name.equals(argument)) return version;
                    if (coreData.containsKey(argument)) throw new IllegalArgumentException("Category already exists.");
                    next.clear();
                    coreData.forEach((k,v) -> next.put(k.equals(name) ? argument : k,v));
                    before = name;
                    after = argument;
                }
                case "DELETE" -> {
                    if (next.remove(name) == null) throw new IllegalArgumentException("Unknown category.");
                }
                default -> throw new IllegalArgumentException("Unknown request.");
            }
            if (log != null) {
                try {
                    log.commit(new Snapshot(version + 1, next), operation, name, before, after);
                } catch (IOException error) {
                    System.err.println("Could not save change: " + error);
                    throw new IllegalStateException("Could not save the change. Please retry.");
                }
            }
            coreData = next;
            version++;
            notifyObservers();
            return version;
        } finally { lock.unlock(); }
    }

    /** Returns up to 25 saved change entries, newest first, or an empty list when logging is disabled. */
    public List<String> recentChanges() throws IOException {
        lock.lock();
        try { return log == null ? List.of() : log.recent(version, 25); }
        finally { lock.unlock(); }
    }

    /** Closes the change log, when present, while holding the model lock. */
    @Override public void close() throws IOException {
        lock.lock();
        try { if (log != null) log.close(); }
        finally { lock.unlock(); }
    }
    /** Checks the given category name. Throws an exception when the name is missing or violates the naming rules. */
    public static void checkName(String name) {
        if (name == null || name.isBlank() || !name.equals(name.trim()) || name.length() > 30 || name.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Category name must have 1 to 30 printable characters.");
    }
}
