package com.unitracker.util;

/**
 * One sample of desktop activity.
 *
 * <p>{@code idleSeconds} is the time since the last keyboard or mouse input.
 * {@code foregroundProcess} is the executable file name of the foreground
 * window's process (for example {@code Code.exe}), and {@code foregroundTitle}
 * is its window title. Both strings are empty when Windows would not tell us,
 * which is normal for elevated or protected windows.
 */
public record ActivitySnapshot(long idleSeconds, String foregroundProcess, String foregroundTitle) {

    public ActivitySnapshot {
        idleSeconds = Math.max(0, idleSeconds);
        foregroundProcess = foregroundProcess == null ? "" : foregroundProcess;
        foregroundTitle = foregroundTitle == null ? "" : foregroundTitle;
    }

    /** Nothing could be measured: no idle time and no foreground window. */
    public static ActivitySnapshot unknown() {
        return new ActivitySnapshot(0, "", "");
    }
}
