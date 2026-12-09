package model;

/** Stores a Model's display name, ID, network address and TCP port. */
public record ModelReference(String name, String id, String host, int port) {
    /** Validates the supplied name, ID, host and port before creating the connection reference. */
    public ModelReference {
        Protocol.field(name);
        if (name.isBlank() || !id.matches("[A-Za-z0-9-]{4,16}") || host.isBlank()
                || port < 1 || port > 65535) {
            throw new IllegalArgumentException("Enter a valid Model ID, head IP and TCP port.");
        }
    }

    /** Returns the Model's name, ID, host and port as one line for display. */
    @Override public String toString() {
        return name + " | ID " + id + " | " + host + ":" + port;
    }
}
