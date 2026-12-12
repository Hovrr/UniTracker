package com.unitracker;

import com.unitracker.util.ActivitySnapshot;
import com.unitracker.util.AutoPauseEngine;
import com.unitracker.util.FocusTimerState;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AutoPauseEngineTest {

    private static AutoPauseEngine.Rules idleRules(long threshold, boolean trim) {
        return new AutoPauseEngine.Rules(true, threshold, false, List.of(), true, trim);
    }

    private static AutoPauseEngine.Rules focusRules(List<String> entries, boolean resume) {
        return new AutoPauseEngine.Rules(false, 180, true, entries, resume, true);
    }

    @Test
    void idleTakesPrecedenceOverFocus() {
        AutoPauseEngine.Rules rules = new AutoPauseEngine.Rules(
                true, 60, true, List.of("Code.exe"), true, true);
        ActivitySnapshot snapshot = new ActivitySnapshot(90, "Other.exe", "Other");
        assertEquals(FocusTimerState.PauseReason.IDLE,
                AutoPauseEngine.pauseReason(snapshot, rules));
    }

    @Test
    void emptyAllowlistDoesNotPause() {
        AutoPauseEngine.Rules rules = focusRules(List.of(), true);
        assertNull(AutoPauseEngine.pauseReason(
                new ActivitySnapshot(0, "Anything.exe", "Anything"), rules));
    }

    @Test
    void processMatchIsCaseInsensitive() {
        AutoPauseEngine.Rules rules = focusRules(List.of("Code.exe"), true);
        assertNull(AutoPauseEngine.pauseReason(
                new ActivitySnapshot(0, "code.EXE", "main.java"), rules));
        assertEquals(FocusTimerState.PauseReason.FOCUS,
                AutoPauseEngine.pauseReason(
                        new ActivitySnapshot(0, "chrome.exe", "docs"), rules));
    }

    @Test
    void titlePatternMatches() {
        AutoPauseEngine.Rules rules = focusRules(List.of("title:UniTracker"), true);
        assertNull(AutoPauseEngine.pauseReason(
                new ActivitySnapshot(0, "explorer.exe", "UniTracker - File Explorer"), rules));
        assertEquals(FocusTimerState.PauseReason.FOCUS,
                AutoPauseEngine.pauseReason(
                        new ActivitySnapshot(0, "explorer.exe", "Downloads"), rules));
    }

    @Test
    void unknownForegroundIsNotAllowed() {
        AutoPauseEngine.Rules rules = focusRules(List.of("Code.exe"), true);
        assertEquals(FocusTimerState.PauseReason.FOCUS,
                AutoPauseEngine.pauseReason(ActivitySnapshot.unknown(), rules));
    }

    @Test
    void idleTrimCountsOnlyTimeBeyondThreshold() {
        ActivitySnapshot snapshot = new ActivitySnapshot(300, "", "");
        assertEquals(240, AutoPauseEngine.idleTrimSeconds(snapshot, idleRules(60, true)));
        assertEquals(0, AutoPauseEngine.idleTrimSeconds(snapshot, idleRules(60, false)));
        assertEquals(0, AutoPauseEngine.idleTrimSeconds(
                new ActivitySnapshot(30, "", ""), idleRules(60, true)));
    }

    @Test
    void canAutoResumeOnlyForAutoReasons() {
        AutoPauseEngine.Rules rules = idleRules(60, true);
        ActivitySnapshot active = new ActivitySnapshot(0, "Code.exe", "main");
        assertTrue(AutoPauseEngine.canAutoResume(
                FocusTimerState.PauseReason.IDLE, active, rules));
        assertFalse(AutoPauseEngine.canAutoResume(
                FocusTimerState.PauseReason.MANUAL, active, rules));
        assertFalse(AutoPauseEngine.canAutoResume(
                FocusTimerState.PauseReason.IDLE, new ActivitySnapshot(90, "", ""), rules));
    }

    @Test
    void canAutoResumeRespectsToggle() {
        AutoPauseEngine.Rules rules = new AutoPauseEngine.Rules(
                true, 60, false, List.of(), false, true);
        assertFalse(AutoPauseEngine.canAutoResume(
                FocusTimerState.PauseReason.IDLE,
                new ActivitySnapshot(0, "Code.exe", "main"), rules));
    }

    @Test
    void parseEntriesDropsBlankLines() {
        assertEquals(List.of("Code.exe", "title:Figma"),
                AutoPauseEngine.parseEntries("  Code.exe \n\n title:Figma \n"));
        assertEquals(List.of(), AutoPauseEngine.parseEntries("   "));
    }
}
