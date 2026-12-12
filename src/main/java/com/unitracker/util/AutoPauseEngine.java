package com.unitracker.util;

import java.util.List;
import java.util.Locale;

/**
 * Pure decision logic for automatic pauses. No native calls, no JavaFX, no
 * database: everything here is a function of a sample and the user's rules,
 * which is what makes the whole matrix unit-testable.
 *
 * <p>Idle wins over focus. Being away from the keyboard explains the other
 * condition, and reporting "idle" is more useful than "app unfocused" when
 * both are true.
 */
public final class AutoPauseEngine {

    /**
     * The user's auto-pause configuration.
     *
     * <p>{@code focusEntries} holds process names ({@code Code.exe}) and
     * window-title patterns prefixed with {@code title:}. An empty list
     * disables the focus rule rather than pausing on everything, because an
     * empty allowlist cannot mean "allow nothing" without making the toggle a
     * trap.
     */
    public record Rules(boolean idleEnabled, long idleThresholdSeconds, boolean focusEnabled,
                        List<String> focusEntries, boolean autoResume, boolean trimIdle) {
        public Rules {
            idleThresholdSeconds = Math.max(1, idleThresholdSeconds);
            focusEntries = focusEntries == null ? List.of() : List.copyOf(focusEntries);
        }
    }

    private AutoPauseEngine() {
    }

    /** The reason to pause now, or null when the user counts as active. */
    public static FocusTimerState.PauseReason pauseReason(ActivitySnapshot snapshot, Rules rules) {
        if (snapshot == null || rules == null) {
            return null;
        }
        if (rules.idleEnabled() && snapshot.idleSeconds() >= rules.idleThresholdSeconds()) {
            return FocusTimerState.PauseReason.IDLE;
        }
        if (rules.focusEnabled() && !rules.focusEntries().isEmpty()
                && !isAllowed(snapshot, rules.focusEntries())) {
            return FocusTimerState.PauseReason.FOCUS;
        }
        return null;
    }

    /**
     * Whether the foreground window matches the allowlist.
     *
     * <p>Process names compare case-insensitively against the executable file
     * name. A {@code title:} entry compares as a case-insensitive substring of
     * the window title, and is the fallback that still works when the process
     * cannot be queried (elevated windows).
     */
    public static boolean isAllowed(ActivitySnapshot snapshot, List<String> entries) {
        if (snapshot == null || entries == null) {
            return true;
        }
        String process = snapshot.foregroundProcess();
        String title = snapshot.foregroundTitle();
        for (String raw : entries) {
            if (raw == null) continue;
            String entry = raw.trim();
            if (entry.isEmpty()) continue;
            if (entry.regionMatches(true, 0, "title:", 0, 6)) {
                String needle = entry.substring(6).trim().toLowerCase(Locale.ROOT);
                if (!needle.isEmpty() && title.toLowerCase(Locale.ROOT).contains(needle)) {
                    return true;
                }
            } else if (!process.isEmpty() && process.equalsIgnoreCase(entry)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Seconds to subtract from the active segment when an idle pause fires.
     *
     * <p>The threshold itself is grace: the user gets that long before being
     * considered away. Only the time beyond it is trimmed, so the stopwatch
     * stops counting at last input plus threshold rather than at detection.
     */
    public static long idleTrimSeconds(ActivitySnapshot snapshot, Rules rules) {
        if (snapshot == null || rules == null || !rules.trimIdle() || !rules.idleEnabled()) {
            return 0;
        }
        return Math.max(0, snapshot.idleSeconds() - rules.idleThresholdSeconds());
    }

    /** Whether an automatic pause may lift on its own. Manual pauses never do. */
    public static boolean canAutoResume(FocusTimerState.PauseReason reason,
                                        ActivitySnapshot snapshot, Rules rules) {
        if (reason == null || !reason.isAuto() || rules == null || !rules.autoResume()) {
            return false;
        }
        return pauseReason(snapshot, rules) == null;
    }

    /** One allowlist entry per line, blanks and surrounding spaces removed. */
    public static List<String> parseEntries(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return raw.lines().map(String::trim).filter(line -> !line.isEmpty()).toList();
    }
}
