package controller;

import model.DataModel;
import model.Snapshot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

final class EditArbiter implements AutoCloseable {
    static final int WINDOW_MS = 250;
    private static final int MAX_PENDING = 512;
    private final long window = TimeUnit.MILLISECONDS.toNanos(WINDOW_MS);
    private final ArrayDeque<Request> queue = new ArrayDeque<>();
    private final DataModel model;
    private final Thread worker;
    private boolean closed;
    private Edit lastAccepted;

    /** Creates an arbiter for the given data model and starts its edit worker. */
    EditArbiter(DataModel model) {
        this.model = model;
        worker = Thread.startVirtualThread(this::work);
    }

    /** Queues the edit and returns a future for its result. Returns an already completed rejection if the queue is closed or full. */
    CompletableFuture<SharedController.EditResult> submit(Edit edit) {
        synchronized (queue) {
            if (closed) return answer("The Model is shutting down. Join the running Model and retry.");
            if (queue.size() >= MAX_PENDING) return answer("The Model has too many pending edits. Retry after refreshing.");

            var result = new CompletableFuture<SharedController.EditResult>();
            queue.addLast(new Request(edit, System.nanoTime(), result));
            queue.notifyAll();
            return result;
        }
    }

    /** Processes queued edit batches, trying head requests first and completing each request's result. */
    private void work() {
        try {
            List<Request> batch;
            while ((batch = nextBatch()) != null) {
                batch.sort(Comparator.comparing(request -> !request.edit.head));
                var winners = new HashMap<Long, Edit>();
                for (Request request : batch) apply(request, winners);
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    /** Waits for pending edits. Returns the next timed batch, one stale request for immediate rejection, or null at shutdown. */
    private List<Request> nextBatch() throws InterruptedException {
        synchronized (queue) {
            while (queue.isEmpty() && !closed) queue.wait();
            if (closed) return null;
            if (queue.getFirst().edit.revision != model.getData().version()) {
                return new ArrayList<>(List.of(queue.removeFirst()));
            }
            long deadline = queue.getFirst().receivedAt + window;
            long remaining;
            while (!closed && (remaining = deadline - System.nanoTime()) > 0) {
                TimeUnit.NANOSECONDS.timedWait(queue, remaining);
            }
            if (closed) return null;

            var result = new ArrayList<Request>();
            while (!queue.isEmpty() && queue.getFirst().receivedAt - deadline <= 0) {
                result.add(queue.removeFirst());
            }
            return result;
        }
    }

    /** Checks and applies the request using the batch's prior winners. Records a successful change and completes the request's result. */
    private void apply(Request request, HashMap<Long, Edit> winners) {
        Edit edit = request.edit;
        Snapshot current = model.getData();
        if (edit.revision != current.version()) {
            Edit winner = winners.get(edit.revision);
            String cause = winner == null
                    ? staleReason(edit, current)
                    : winner.head && !edit.head
                        ? "The head's edit to \"" + winner.category + "\" had priority in the same "
                                + WINDOW_MS + " ms window."
                        : "The first valid edit in this window was from " + winner.actor + " to \"" + winner.category + "\".";
            reject(request, cause + " You started at revision " + edit.revision + ". The Model is now at revision "
                    + current.version() + ". " + currentValue(current, edit.category)
                    + " Review the current data before retrying.");
            return;
        }

        try {
            long version = model.service(edit.revision, edit.operation, edit.category, edit.argument);
            if (version != edit.revision) {
                winners.put(edit.revision, edit);
                lastAccepted = edit;
            }
            String message = version == edit.revision
                    ? "No change was needed. Revision " + version + "."
                    : "Saved " + edit.description() + " at revision " + version + ".";
            System.out.println(edit.actor + " | " + message);
            request.result.complete(new SharedController.EditResult(true, message));
        } catch (NumberFormatException error) {
            reject(request, "Enter a numeric value between 0 and 1,000,000,000,000.");
        } catch (IllegalArgumentException | IllegalStateException error) {
            reject(request, error.getMessage() + " " + currentValue(current, edit.category));
        }
    }

    /** Compares the edit's revision with the current snapshot and returns an explanation for rejecting it. */
    private String staleReason(Edit edit, Snapshot current) {
        if (edit.revision > current.version()) return "Your edit uses a revision newer than this Model.";
        String reason = "The Model advanced after you started this edit.";
        if (lastAccepted != null) {
            reason += " The latest saved edit was " + lastAccepted.description() + " from " + lastAccepted.actor + ".";
        }
        return reason;
    }

    /** Looks up the named category in the given snapshot and returns its current value or an absence message. */
    private static String currentValue(Snapshot data, String name) {
        Double value = data.data().get(name);
        return value == null ? "Category \"" + name + "\" is absent in the current data."
                : "Current \"" + name + "\" value is " + value + ".";
    }

    /** Logs the rejection reason and completes the request's future with a failed result. */
    private static void reject(Request request, String reason) {
        String message = "Rejected " + request.edit.description() + ". " + reason;
        System.out.println(request.edit.actor + " | " + message);
        request.result.complete(new SharedController.EditResult(false, message));
    }

    /** Returns an already completed rejection containing the given reason. */
    private static CompletableFuture<SharedController.EditResult> answer(String reason) {
        return CompletableFuture.completedFuture(new SharedController.EditResult(false, reason));
    }

    /** Closes the queue, rejects waiting requests and waits for the worker to stop. */
    @Override public void close() {
        List<Request> abandoned;
        synchronized (queue) {
            closed = true;
            abandoned = List.copyOf(queue);
            queue.clear();
            queue.notifyAll();
        }
        abandoned.forEach(request -> reject(request, "The Model was stopped before this edit was processed."));
        boolean interrupted = false;
        while (worker.isAlive()) {
            try { worker.join(); }
            catch (InterruptedException error) { interrupted = true; }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }

    /** Carries the actor, head flag, starting revision, operation, category and argument for one edit. */
    record Edit(String actor, boolean head, long revision, String operation, String category, String argument) {
        /** Returns a readable description of this edit based on its operation and values. */
        String description() {
            return switch (operation) {
                case "SET" -> "\"" + category + "\" = " + argument;
                case "RENAME" -> "renaming \"" + category + "\" to \"" + argument + "\"";
                case "DELETE" -> "deleting \"" + category + "\"";
                default -> "the edit to \"" + category + "\"";
            };
        }
    }

    /** Holds a queued edit, its arrival time and the future that receives its result. */
    private record Request(Edit edit, long receivedAt, CompletableFuture<SharedController.EditResult> result) {}
}
