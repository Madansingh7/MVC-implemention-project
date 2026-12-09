package model;

public abstract class Observer {
    /** Receives a snapshot and lets the observer handle the new revision and values. */
    public abstract void update(Snapshot snapshot);
}
