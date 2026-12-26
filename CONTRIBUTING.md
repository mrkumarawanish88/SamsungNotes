# Contributing to Full-Screen Handwriting Notes

Thank you for your interest in contributing! Bug reports, device feedback (especially on S Pen and other Android stylus devices), documentation improvements, and pull requests are all welcome.

---

## Ground Rules & Project Philosophy

Before opening a pull request for a new feature, please keep our core goals in mind:
- **Offline-first & private:** Do not add `INTERNET` permissions, analytics, ads, or cloud tracking.
- **Low-latency handwriting first:** Avoid allocations, blocking I/O, or heavy work on the `HandwritingView` hot path (`onTouchEvent` / `onDraw`).
- **Minimal, distraction-free UI:** Keep the white canvas maximized and the top toolbar compact.
- **License & commercial distribution grant:** By submitting a contribution, you agree that (1) your contribution is licensed under the project's [PolyForm Noncommercial License 1.0.0](LICENSE) for public repository users, and (2) you grant the repository copyright holder a perpetual, worldwide, royalty-free, non-exclusive license to use, modify, and distribute your contribution in official builds of **Quick Notebook** (including paid Google Play Store releases).

---

## Ways to Contribute

### 1. Reporting Bugs
Use the **[Bug Report](https://github.com/mrkumarawanish88/SamsungNotes/issues/new?template=bug_report.yml)** issue form and include:
- Device model (e.g., Galaxy S24 Ultra, Tab S9, Pixel, etc.) and Android / One UI version
- Whether you were using an S Pen, third-party stylus, or finger
- Clear steps to reproduce, expected vs. actual behavior, and screenshots or Logcat if available

### 2. Suggesting Enhancements
Use the **[Feature Request](https://github.com/mrkumarawanish88/SamsungNotes/issues/new?template=feature_request.yml)** issue form. For larger changes, please open an issue to discuss the design before spending time writing code.

### 3. Submitting Pull Requests

#### Prerequisites
- **JDK 17–22** (tested on OpenJDK 21; Gradle 8.8 does not currently support JDK 25+)
- **Android SDK Platform 35** and **Build-Tools 35.0.0**

#### Workflow
1. **Fork** the repository and clone your fork locally:
   ```bash
   git clone https://github.com/<your-username>/SamsungNotes.git
   cd SamsungNotes
   ```
2. Create a focused branch from `main`:
   ```bash
   git checkout -b fix/short-description
   ```
3. Make your changes and add/update tests covering your work:
   - Pure-Kotlin engine/persistence unit tests live under `app/src/test/`.
   - Compose UI, Room DAO, and synthetic stylus instrumentation tests live under `app/src/androidTest/`.
4. Run all local verification checks before opening your PR:
   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```
   If you have an Android emulator (API 35 recommended) or device attached, also run instrumentation tests:
   ```bash
   ./gradlew connectedDebugAndroidTest
   ```
   *(Tip: pass `-PisolatedNotebookTests=true` to run instrumentation tests in `.qa.sandbox` without touching your personal notes on a physical phone, and pass `--user 0` on Samsung devices with Dual Messenger enabled.)*
5. Push your branch and open a **Pull Request** using the PR template, linking any related issue.

---

## Codebase Quick Map

| Path | Responsibility |
|---|---|
| `app/src/main/java/com/notes/handwriting/ui/canvas/HandwritingView.kt` | Native Android `View` handling S Pen, finger scroll, palm rejection, and rendering |
| `app/src/main/java/com/notes/handwriting/engine/` | Spatial index, geometry smoothing, analytic partial eraser, renderer, tile cache, undo/redo history |
| `app/src/main/java/com/notes/handwriting/ui/toolbar/CompactTopToolbar.kt` | Compact Compose top toolbar, inline Pencil/Eraser bars, and Notebooks picker |
| `app/src/main/java/com/notes/handwriting/ui/NotesViewModel.kt` | MVVM state, optimistic tool switches, multi-notebook lifecycle, undo/redo coordination |
| `app/src/main/java/com/notes/handwriting/data/local/` | Room v2 SQLite database, FIFO async `NotebookRepository`, binary stroke codec, DataStore preferences |

---

## Code of Conduct

All participants are expected to follow our [Code of Conduct](CODE_OF_CONDUCT.md).
