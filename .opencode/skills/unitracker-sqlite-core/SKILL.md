---
name: unitracker-sqlite-core
description: "Use when changing UniTracker's SQLite data layer, point rollups, thread marshaling, WebView bridge, focus timer state, or quoted milestone parsing."
---

# UniTracker SQLite core and state invariants

## Source of truth

- `progress_logs` is the ONLY source of truth for skill points. `skills.current_points` is a derived cache.
- Never add a mutable in-memory point accumulator. Do not cache sums in controllers, commands, or models.
- Recursive rollups live in `DatabaseHelper.getDerivedPointsFor(int)` using `WITH RECURSIVE subtree(node, depth)` with `depth < 64`.
- `DatabaseHelper.recomputeAllPoints()` is the self-heal path. It runs during initialization and after structural changes.
- `DatabaseHelper.refreshPointsFor(List<Integer>)` recomputes affected ids; `getRollupTargets(int)` returns the ancestors to refresh.
- `PointRollup.apply(DatabaseHelper, List<Skill>, int, double)` deliberately ignores its delta and re-derives. Do not reintroduce delta arithmetic.
- `DatabaseHelper.updateSkill` must not write `current_points`.
- Manual corrections go through `DatabaseHelper.applyPointAdjustment(int, double, LocalDate, String)`, which writes a `source='adjustment'` log.

## Concurrency

- `DatabaseHelper` is a singleton over one shared JDBC `Connection`; its public methods are `synchronized`.
- Marshal UI work and WebKit bridge callbacks onto the JavaFX Application Thread with `Platform.runLater`. Never touch JavaFX nodes from a bridge or a background thread.
- Keep transactions short and never call back into the UI while holding the database monitor.

## Query shape

- No N+1 loops. Batch with `DatabaseHelper.setSkillStatuses(List<Integer>, String)` (`UPDATE ... WHERE id IN (...)`).
- Calendar reads are month-bounded: `DatabaseHelper.getNotesForMonth(YearMonth)` uses `BETWEEN` and is backed by `idx_calendar_notes_note_date`.
- PDF export scans once: `PdfExportUtil.exportProgressReport(...)` receives the grouped logs from `DashboardController`.

## WebView memory release

When a WebView is no longer needed (Sticky Notes), follow the existing sequence in `DashboardController`:

1. `engine.setJavaScriptEnabled(false)`.
2. Null the bridge: `window.javaCheckboxBridge = null` via `executeScript`.
3. `engine.load("about:blank")`.

`WebEngine.dispose()` is package-private in JavaFX 25, so it is not an option. Keep search input debounced.

## Focus timer

- `FocusTimerState.Phase` is `IDLE`, `PAUSED`, `RUNNING`; use `Phase.toggled()` for the shared transition.
- `DashboardController` owns the single `AnimationTimer` ticker. `FloatingTimerController` is an observer fed by `update(...)`; it must never start its own timer.
- Every transition persists immediately to `timer_sessions`: `ends_at_utc` is an absolute epoch-millis deadline; pause stores `paused_remaining_secs` as a count, not an Instant.
- Crash recovery goes through `FocusTimerState.restore(...)` and `restoreFrom(DatabaseHelper.TimerSessionState, Instant)`.

## Delimiter-safe parsing

- `ProgressPreset.splitTopLevel(String)` is a quote- and backslash-aware comma splitter. Never replace it with `String.split(",")`; milestone labels may contain commas.
- Milestone serialization uses the `\u001f` unit separator. Keep `serializeMilestones` and `parseMilestones` in step and keep parsing defensive.

## Verify

- `mvn test` covers `DerivedPointsModelTest`, `FocusTimerStateTest`, and `ProgressPresetTest`.
- `python run-tests.py` runs `SqlLogicCheck`, `DerivedPointsCheck`, and `TimerStateCheck` with assertions enabled.
