---
name: unitracker-javafx-ui
description: "Use when changing UniTracker's JavaFX UI: styles.css, UiScale tier or motion stylesheets, floating timer widget, dialogs, DatePicker, FXML styleClass, layout guards, or chart resize behavior."
---

# UniTracker JavaFX UI

## Ground rules

- JavaFX CSS is CSS 2.1: no `var()`, no `calc()`, no unit arithmetic.
- Text scales through `em`. Structural padding and radii scale through the generated tier stylesheet. Never mix the two.
- Never hand-edit a generated stylesheet. Change `UiScale` and let it regenerate.

## Sources of truth

- `src/main/resources/com/unitracker/css/styles.css`
- `src/main/java/com/unitracker/util/UiScale.java`
- `src/main/java/com/unitracker/util/Anim.java`
- `src/main/java/com/unitracker/controller/DashboardController.java`
- `src/main/java/com/unitracker/controller/FloatingTimerController.java`
- `src/main/java/com/unitracker/controller/FloatingTimerWindow.java`
- `src/main/java/com/unitracker/controller/SettingsDialogController.java`
- `src/main/resources/com/unitracker/view/Dashboard.fxml`
- `src/main/resources/com/unitracker/view/FloatingTimer.fxml`
- `src/main/resources/com/unitracker/view/SettingsDialog.fxml`

## em scaling (JDK-8205473)

- `.root` in `styles.css` is the only absolute font size (13px base). Every other `-fx-font-size` is `em`.
- `em` on `-fx-font-size` resolves against the inherited font, so it compounds down the tree. A selector must never be both a font-size rule and an ancestor of another font-size rule. `SqlLogicCheck#checkEmScaling` asserts this.
- `em` on non-font properties resolves against `Font.getDefault()`, not the root font. Keep padding, spacing, and radii in px in `styles.css`; `UiScale.buildScaleStylesheet` regenerates them per tier.
- `UiScale.Scale` tiers: `AUTO`, `COMPACT`, `DEFAULT`, `LARGE`, `EXTRA_LARGE`; base font 11.5 / 13 / 15.5 / 18 and spacing factor 0.88 / 1.0 / 1.14 / 1.28.
- `AUTO` resolves through `Scale.forDiagonal(double)` in logical pixels: below 1900 COMPACT, below 3400 DEFAULT, below 4300 LARGE, otherwise EXTRA_LARGE. 1080p and 1440p must land on DEFAULT.

## Tier and motion stylesheet attachment

- `UiScale.sheetHost(Scene)` returns `scene.getRoot().getStylesheets()`. Attach generated sheets there, never to `scene.getStylesheets()`: node-level stylesheets outrank scene-level ones, and `styles.css` is attached at node level.
- In that list the generated sheet must come AFTER `styles.css`.
- `UiScale.apply(Scene, Scale)` swaps the previous tier URL (tracked by `appliedUrl`), adds the new data URL, sets the root inline style `-fx-font-size: <tier>px`, and calls `forceRestyle(scene)`.
- `forceRestyle` re-resolves CSS and lays out the subtree recursively. Do not replace it with a single root `applyCss()`: em cascades and stale child bounds otherwise survive.
- `UiScale.clear(Scene)` resets the applied-tier guard before re-applying.
- `UiScale.applyMotion(Scene, boolean)` appends `NO_MOTION_CSS` last when animations are off; `UiScale.applyMotionTo(DialogPane, boolean)` does the same for a dialog's separate scene.
- Every hover or pressed scale selector added to `styles.css` must be mirrored in `UiScale.NO_MOTION_CSS`. `FxmlCheck` asserts the mirror stays in step.

## Floating timer widget

- `FloatingTimerWindow` uses `StageStyle.TRANSPARENT`, `scene.setFill(null)`, and deliberately no `initOwner`, so the widget stays above the dashboard.
- Drag handling lives in `FloatingTimerController.installDragHandlers(Scene)` as Scene-level event filters for pressed, dragged, released, and exited.
- Anchor from screen coordinates: `dragAnchorX = e.getScreenX() - stage.getX()`. Move the stage directly on drag.
- Ignore presses inside buttons (`isInsideButton`). Clamp to the screen only in `endDrag()`, using `Screen.getScreensForRectangle`.
- Keep the transparent root and card pickable (`pickOnBounds` true) or the drag surface loses events.
- `FloatingTimerController.update(...)` is a pure observer. It owns no time state and marshals to the FX thread with `Platform.runLater` when needed.

## Dialogs

- `SettingsDialogController` is write-through: every control persists immediately, there is no Apply/Cancel. Only OK closes. The `loading` guard suppresses writes while populating. `SettingsDialog.fxml` has a `StackPane` root hosted as the `DialogPane` content.
- Advanced Log resize uses the anchored delta in `DashboardController.applyAdvancedLogWindowHeight(DialogPane, Window)`: `advLogBaseStageHeight + (content - advLogBaseContentHeight)`.
- Before measuring, set the pane min height to `Region.USE_PREF_SIZE` and pref height to `Region.USE_COMPUTED_SIZE`.
- Never use `sizeToScene()` for a dynamic DialogPane toggle. Measure after the mode change has propagated (`resizeAdvancedLogWindow` posts through `Platform.runLater`).

## DatePicker

- `.date-picker` is non-editable; clicking anywhere calls `show()`.
- The calendar glyph is a `Region` painted through `-fx-background-color` on `.date-picker > .arrow-button > .arrow`, with zero padding, `-fx-scale-shape: true`, and a 13px box.
- The popup is a SEPARATE Scene. Style it through `.date-picker-popup`, `.month-year-pane`, `.calendar-grid`, `.day-name-cell`, `.day-cell`, `.day-cell.today`, `.day-cell:selected`, `.previous-month`, and `.next-month`.

## FXML

- `styleClass` is COMMA-separated. A space-separated value becomes one literal class name that matches no CSS.
- Keep `<?import?>` directives in sync with every tag type. `python devcheck-xml.py` enforces both this and the XML comment rule.

## 1080p layout guards

- Lock `minHeight` / `minWidth` to `Region.USE_PREF_SIZE` (`-Infinity`) on the main skill progress bar and top action buttons. Narrowing the window or expanding Sticky Notes must not crush them.
- `Refresh` must preserve the active skill selection.

## Chart resize and collapse

- Multi-skill modes (Comb-Shaped, Skill-Tree, Radar) show the filter and toolbar plus the resize divider. Single-skill modes (Velocity, Time Split, Curve, I-Shaped) must collapse completely with no dead space.
- `DashboardController.syncChartResizeHandle()` uses `filterScrollPane.isManaged()` as the source of truth and sets `chartResizeDivider` visible, mouse-transparent, and pick-on-bounds together.
- `reanchorDivider(boolean force)` positions the divider from `chartControlsPane.prefHeight(-1)`. Call it explicitly after a visibility change with `force` true.
- `multiSkillDividerRatio` is remembered only while the full multi-skill controls are visible (filter list managed), never for Time Split's toolbar-only layout.
- Do not zero the skin-owned divider height. Height changes are coalesced through a 16ms `PauseTransition`.

## Verify

Run in this order from the repository root:

1. `python devcheck-xml.py`
2. `python build-check.py`
3. `python devcheck-fxml.py`
4. `mvn test`
