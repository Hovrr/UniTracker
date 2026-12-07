---
name: unitracker-verify-gate
description: "Use before claiming any UniTracker change is done: run and interpret the XML, compile, FXML, JUnit, and devcheck verification sequence."
---

# UniTracker verification gate

## Order

Run from the repository root:

1. `python devcheck-xml.py` - parses every XML file, rejects `--` inside XML comments, and rejects FXML tag types without a matching `<?import?>`.
2. `python build-check.py` - compiles `src/main/java` (and `src/test/java` when JUnit is in `~/.m2`) with `--release 25` into `target/classes-check`.
3. `python run-tests.py` - XML preflight, then `SqlLogicCheck`, `DerivedPointsCheck`, and `TimerStateCheck` with `-ea` in isolated homes.
4. `python devcheck-fxml.py` - requires `target/classes-check`; loads all three FXML views, styles them, and runs `FxmlCheck`.
5. `mvn test` - JUnit 5 suite (`DerivedPointsModelTest`, `FocusTimerStateTest`, `ProgressPresetTest`).
6. `python devcheck-punct.py` - reports non-ASCII punctuation in Java strings and FXML text.

For packaging changes add `mvn clean package -Pwindows-exe`.

## Rules

- The devcheck harnesses refuse to run without `-ea`. Never remove it.
- Surefire is isolated: `user.home` is `target/surefire-home`, `forkCount` 1, `reuseForks` false. Do not add a JavaFX module path to Surefire; the JUnit tests are headless.
- Keep the `unitracker_fxmlcheck_*` sandbox prefix and the per-run `user.home` isolation. Harnesses must never touch the real `~/.unitracker/unitracker.db`.
- Never weaken an assertion or a harness to make a change pass. Fix the code.
- Mutation-test every new layout or behavior assertion: break the guarded code, confirm the check fails, restore it, confirm it passes.
- `run-tests.py` accepts harness names as arguments for targeted reruns.
- Expected markers: `XML_OK`, `COMPILE_OK`, `FXML_OK`, and the PASS/FAIL summary from `run-tests.py`.
- Keep background RAM free during heavy `javac` builds on Windows; paging-file crashes are real here.

## Done means

All six commands above pass, plus a fresh `mvn clean package -Pwindows-exe` when `pom.xml` or packaging changed.
