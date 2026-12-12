# UniTracker v3.0.0

## Stopwatch

- New Stopwatch mode next to the Focus Timer. The Focus and Stopwatch toggles sit in the timer card, and the mode cannot be changed while a session is live.
- The stopwatch counts up, pauses and resumes, and keeps its state across restarts. A running session stores banked seconds, the instant the current segment started, and a heartbeat. After a crash it recovers only up to the last trusted heartbeat instead of counting the time the app was closed.
- The floating timer widget shows the same Stopwatch state. It stays a pure observer: the dashboard owns the single ticker.
- The Log button supports three modes:
  - Auto: points are calculated from elapsed minutes with the Focus Timer reward rules and logged immediately.
  - Confirm: the elapsed time fills the Minutes and Points fields so you can adjust them before pressing Log Session.
  - Time only: the session is recorded with zero points, so it appears in Time Split but not in Velocity.
- Stopwatch logs use the normal command path, so Undo removes the entry and recomputes points.

## Auto-pause

- Idle detection: pause the stopwatch after 1, 3, 5 or 10 minutes without keyboard or mouse input. An option trims the time past the idle threshold so idle time is not counted.
- Foreground app tracking: pause when the active window is not in your allowlist. Entries are process names such as Code.exe or Figma.exe, or title: patterns matched against the window title. Auto-resume is optional and needs two clear samples.
- A manual pause is never resumed automatically. Resuming an auto-paused timer by hand grants a 60 second override before the rules apply again.
- Status badges in the sidebar and the floating widget: Running, Paused, Auto-paused - idle, Auto-paused - app unfocused.
- The Windows probe uses the Java FFM API against user32 and kernel32, so there is no new runtime dependency. One daemon poller samples once per second and hands each snapshot to the JavaFX thread.

## UI and layout

- The sidebar fills spare vertical space on tall displays. fitToHeight is enabled only when the viewport is taller than the content, so 1080p keeps its scrolling behavior.
- The multi-skill filter checklist is capped so it cannot squeeze the chart, and the zoom and spacing controls wrap instead of clipping.
- The main progress bar track is brighter and the fill is inset, so low percentages remain visible.
- Chart node labels get a dark backdrop and slightly larger type, which keeps them readable where they cross edges.
- The top bar groups Save, Import, Export and Export PDF into a Data menu and turns Settings into a gear icon.
- The notes empty state now says how to add the first note.

## Settings and persistence

- New settings: default timer mode, stopwatch logging mode, idle auto-pause and threshold, foreground app auto-pause and allowlist, auto-resume, and idle trimming.
- timer_sessions has new columns: mode, accumulated_secs, running_since_utc, last_heartbeat_utc and pause_reason. Existing databases migrate in place, and existing rows default to the countdown mode.
- The .utrack format is unchanged. It remains a backup of skills, notes and logs, not of timer state.

## Verification and build

- JUnit 5 suite: 86 tests, with new coverage for stopwatch math, restore behavior, and auto-pause decisions.
- Devcheck harnesses: SqlLogicCheck, DerivedPointsCheck (121 checks), TimerStateCheck (150 checks), and FxmlCheck, plus the XML and punctuation checks.
- Windows package: UniTracker.exe, uni-tracker-windows.jar (runnable, Main-Class com.unitracker.Launcher), and the thin uni-tracker-3.0.0.jar.
