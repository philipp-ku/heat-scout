package de.heatscout.usecases.importing;

/**
 * Lock of one source that prevents two import runs of the same source at the same time; closing it
 * releases the lock.
 */
public interface SourceLock extends AutoCloseable {

    /** Releases the lock. */
    @Override
    void close();
}
