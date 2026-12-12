package com.unitracker.util;

/**
 * Read-only source of desktop activity samples.
 *
 * <p>Implementations must never touch JavaFX state: sampling runs on a
 * background thread, and the caller marshals decisions back to the FX thread
 * with {@code Platform.runLater}.
 */
public interface ActivityMonitor extends AutoCloseable {

    ActivitySnapshot sample();

    /** False when the platform probe could not be initialised. */
    default boolean available() {
        return true;
    }

    @Override
    default void close() {
        // Nothing native to release by default.
    }
}
