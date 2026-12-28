package de.myheatplan.usecases.importing;

/**
 * Lock of one data set of a source that prevents two import runs of the same data set at the same time; closing
 * it releases the lock.
 */
public interface SourceLock extends AutoCloseable {

    /** Releases the lock. */
    @Override
    void close();
}
