---
name: unitracker-release-ops
description: "Use when editing UniTracker's pom.xml, packaging, versioning, release notes, or commits: XML comment safety, dual-JAR builds, and ASCII release hygiene."
---

# UniTracker release and build operations

## XML comment rule

XML 1.0 forbids a double hyphen inside a comment. Never write `--` inside a comment in `pom.xml` or any FXML file.

- For a dashed rule use `=` or `.`.
- Refer to JVM flags by name instead of writing the literal flag.
- `python devcheck-xml.py` enforces this and also checks FXML imports.

## Packaging

- Thin jar: `target/uni-tracker-2.0.0.jar`. It must NOT declare `Main-Class`.
- Shaded runnable jar: `uni-tracker-windows.jar`, with `Main-Class: com.unitracker.Launcher`. The launcher indirection avoids missing JavaFX runtime errors.
- The `windows-exe` profile adds JavaFX win-classifier dependencies, `maven-shade-plugin`, and `launch4j-maven-plugin`, producing `target/UniTracker.exe`.
- Build the Windows artifact with `mvn clean package -Pwindows-exe`.
- `pom.xml` properties own the versions: `javafx.version` 25.0.1, `sqlite.jdbc.version` 3.53.2.0, `junit.version` 5.11.4, `surefire.version` 3.5.2.
- Launch4j uses `icon.ico`, `headerType` gui, main class `Launcher`, and a bundled `jre` with minimum 25.0.0.

## Versioning and releases

- The project version lives in `pom.xml` and is duplicated in artifact names and release notes. Bump it in one change and keep `README.md` and `RELEASE_NOTES_*.md` consistent.
- Repository: `Hovrr/UniTracker` (origin). Do not commit `target/`, `*.db`, `*.exe`, `dependency-reduced-pom.xml`, `.claude/`, or `graphify-out/`; they are gitignored.
- Keep `dependency-reduced-pom.xml` out of commits; the shade plugin regenerates it.

## ASCII hygiene

- Zero em dashes and zero emojis in code, UI strings, comments, commits, and release notes. Use ASCII punctuation: hyphen, colon, comma, pipe.
- `python devcheck-punct.py` flags em dash, en dash, curly quotes, ellipsis, and middle dot in Java string literals and FXML text (and the same characters written as Java unicode escapes). Comments are reported separately.
- Prefer plain wording over typographic decoration in release notes.

## Verify before release

1. `python devcheck-xml.py`
2. `mvn test`
3. `mvn clean package -Pwindows-exe`
4. Confirm the thin jar has no `Main-Class` and the shaded jar has `Main-Class: com.unitracker.Launcher`.
