# Full-Screen Handwriting Notes (S Pen Optimised)

[![Android CI](https://github.com/mrkumarawanish88/SamsungNotes/actions/workflows/android-ci.yml/badge.svg)](https://github.com/mrkumarawanish88/SamsungNotes/actions/workflows/android-ci.yml)
[![License: PolyForm Noncommercial 1.0.0](https://img.shields.io/badge/License-PolyForm%20Noncommercial%201.0.0-blue.svg)](LICENSE)
[![Android API](https://img.shields.io/badge/Android-API%2029%2B-3DDC84.svg)](https://developer.android.com/)

A native Android, offline-first, distraction-free handwriting application inspired by Samsung Notes' Screen Off Memo experience—designed for unlocked use on the **Samsung Galaxy S24 Ultra** and its **S Pen** (and compatible with other Android stylus devices running Android 10 / API 29+).

> **Privacy:** Strictly 100% offline. Declares **no `INTERNET` permission**, no ads, no accounts, and no telemetry. All notebooks are stored locally on your device.

---

## 1. Architecture Overview

The app follows **MVVM** with a clean separation between the low-latency native handwriting surface, Compose toolbar UI, and asynchronous local persistence:

- **`ui/canvas/HandwritingView.kt`**: Dedicated native Android `View` (hosted inside Compose via `AndroidView`) for minimum stylus-to-display latency:
  - Calls `requestUnbufferedDispatch(event)` (API 29+) for unbuffered S Pen input.
  - Processes `MotionEvent` historical samples (`getHistoricalX/Y/Pressure`, `AXIS_TILT`) and applies lightweight smoothing + fast-motion subdivision (`StrokeGeometry`).
  - Renders variable-width pressure-sensitive strokes (`StrokeRenderer`) with zero per-frame allocations on the hot path.
  - Uses a **vertical-band `SpatialStrokeIndex`** (`512 px` bands, `O(1)` ID lookup) and a **pooled LRU `TileBitmapCache`** (`1024 px` bands, max 8 bitmaps, zero unsafe `Bitmap.recycle()`) so only visible strokes/bands are rendered and memory stays bounded regardless of document length.
  - Tracks active stylus input by `pointerId` across `ACTION_DOWN` / `ACTION_POINTER_DOWN` / `ACTION_POINTER_UP` / `ACTION_UP` so resting a palm before or during S Pen writing never steals pen coordinates or cancels strokes.
  - Separates `TOOL_TYPE_STYLUS` / `TOOL_TYPE_ERASER` (drawing/erasing), `TOOL_TYPE_FINGER` (single-finger vertical `OverScroller` fling), and palm rejection (stylus active/hover/cooldown, API-33-guarded `FLAG_CANCELED`, multi-touch, and `touchMajor` threshold).
  - Supports **S Pen physical side button** (`BUTTON_STYLUS_PRIMARY` / `BUTTON_STYLUS_SECONDARY` across touch, hover, and `onGenericMotionEvent`) and `TOOL_TYPE_ERASER` for temporary erasing while held, restoring the previous pencil tool on release.
- **`engine/`**: Pure-Kotlin handwriting engine components (`SpatialStrokeIndex`, `StrokeGeometry`, `PartialEraserEngine`, `HistoryManager`, `StrokeRenderer`, `TileBitmapCache`).
  - `PartialEraserEngine` performs analytic circle-segment geometric polyline splitting (preserving interpolated pressure, tilt, and z-order even on sparse 2-point strokes) rather than painting white ink.
  - `HistoryManager` supports up to 150 undo/redo operations across stroke creation, stroke erasing, and partial erasing.
- **`ui/toolbar/CompactTopToolbar.kt`**: Compact `44 dp` top-aligned Jetpack Compose toolbar with **8 controls fitting on a single screen without scrolling** on Galaxy S24 Ultra (`Notebooks`, `Pencil`, `Eraser`, `Undo`, `Redo`, `Pencil thickness`, `Eraser settings`, `Pin/Unpin`):
  - **Notebooks switcher:** Opens a picker dialog to switch existing notes, create `+ New Note` (with optional title), rename, or delete notes; app automatically reopens the last active notebook.
  - **Pencil button:** Displays an active-color indicator dot and opens a **non-blocking inline color strip** (6 presets + custom HSV picker) that auto-dismisses the instant you start writing on the canvas.
  - **Eraser button:** Activates Eraser and opens a **non-blocking inline `Erase all` bar**; confirming resets the notebook completely like a fresh note while preserving its title.
  - **Unified Eraser settings:** Combines eraser radius presets + slider on top with **Stroke eraser / Partial eraser** mode selection in one popover.
- **`data/local/`**:
  - **Room (`NotesDatabase` v2 with `MIGRATION_1_2`, WAL mode)** storing `NotebookEntity` (id, title, dimensions, scroll position, timestamps) and `StrokeEntity` with compact binary `StrokeBinaryCodec` blobs (`16 bytes/point`), paged stroke loading (`500` strokes/page), and `900`-ID chunked deletes.
  - **DataStore Preferences (`PreferencesRepository`)** persisting active notebook ID, active tool, pencil color, custom color, pencil thickness, eraser mode, eraser radius, and toolbar pin state.
  - **`NotebookRepository`** serializing all DB reads/writes in strict FIFO order on a single `Channel` on `Dispatchers.IO`, surfacing persistence errors via `StateFlow`.

### Handwriting Engine Evaluation: Native Canvas vs Jetpack Ink API
We evaluated **Jetpack Ink API (`androidx.ink`)** against an **optimised native Android `Canvas` + `TileBitmapCache` engine**:
- **Native Canvas** was selected because it provides direct control over analytic geometric partial stroke splitting (`PartialEraserEngine`), custom pressure/tilt width curves, `requestUnbufferedDispatch`, bounded pooled LRU band caching for infinite vertical scrolling, and exact Room binary persistence without alpha-API constraints.

---

## 2. Build & Installation Instructions

### Prerequisites
- JDK 17–22 (tested on OpenJDK 21; note Gradle 8.8 does not run on JDK 25+)
- Android SDK Platform 36 & Build-Tools 36.0.0

### Build Debug & Release Builds
```bash
./gradlew assembleDebug
./gradlew bundleRelease
```
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`
- Signed Play Store Bundle: `app/build/outputs/bundle/release/app-release.aab` (see [PLAY_STORE_LISTING.md](PLAY_STORE_LISTING.md) for signing & Play Console instructions)

### Run Unit & Instrumentation Tests
```bash
./gradlew testDebugUnitTest lintDebug
./gradlew connectedDebugAndroidTest
```

### Install on Connected Samsung Galaxy S24 Ultra via ADB
Pass `--user 0` on Samsung One UI devices with Dual Messenger enabled so it installs only to your main profile:
```bash
adb install -r --user 0 app/build/outputs/apk/debug/app-debug.apk
adb shell am start --user 0 -n com.awanish.notebook/com.notes.handwriting.MainActivity
```

---

## 3. Feature Implementation Status

| Feature | Status | Notes |
|---|---|---|
| Immersive full-screen white canvas | Implemented | Hides status & nav bars; swipe to reveal transiently |
| Compact 44dp top toolbar (8 icons, no scroll on S24 Ultra) | Implemented | `Notebooks`, `Pencil`, `Eraser`, `Undo`, `Redo`, `Pen width`, `Eraser settings`, `Pin` |
| Multi-notebook offline storage | Implemented | Reopens last active note; create, switch, rename, delete (Room v1→v2 migration) |
| Inline Pencil color strip + custom HSV | Implemented | Non-blocking bar under toolbar; write immediately to auto-dismiss |
| Inline Eraser `Erase all` full reset | Implemented | Resets strokes, scroll, height & history while preserving notebook title |
| Unified Eraser settings popover | Implemented | Radius presets + slider on top, Stroke / Partial mode underneath |
| Pressure-sensitive S Pen handwriting | Implemented | Historical samples, `requestUnbufferedDispatch`, tilt & pressure |
| Single-finger vertical scroll & fling | Implemented | `VelocityTracker` + `OverScroller`; no horizontal scroll |
| Multi-pointer palm rejection | Implemented | Tracks stylus by `pointerId`; resting palm before/during stylus ignored |
| S Pen physical side-button temporary eraser | Implemented | Handled in touch, hover, and `onGenericMotionEvent` |
| Mode A: Stroke eraser & Mode B: Partial eraser | Implemented | Analytic circle-segment splitting preserving pressure/tilt/z-order |
| Infinite vertical canvas | Implemented | Auto-extends downward; spatial index + pooled LRU band cache |
| Offline Room + DataStore persistence | Implemented | Strict FIFO WAL DB queue, paged loads, chunked deletes, error banner |
| Undo / Redo (150 ops) | Implemented | Instant optimistic tool/UI updates; synchronous canvas mutations |

---

## 4. Verification Summary

- **JVM Unit Tests (`./gradlew testDebugUnitTest`):** **22 / 22 passed** (`StrokeBinaryCodecTest`, `HistoryManagerTest`, `PartialEraserEngineTest`, `SpatialStrokeIndexTest`, `QaDefectAndPersistenceAuditTest`, `QaStressBenchmarkTest`).
- **Android Instrumentation Tests (`./gradlew connectedDebugAndroidTest` on API 35 `Samsung_S24_Ultra_Test` AVD):** **15 / 15 passed** (`EmulatorFunctionalTest`, `MainActivityTest`, `PalmStylusTest`, `NotebookDaoTest`).
- **Android Lint (`./gradlew lintDebug`):** **0 errors**.
- **Physical Device Deployment (`SM-S928B` Galaxy S24 Ultra):** Verified cold launch (~420 ms), Room v1→v2 migration, zero startup crashes, and no-scroll 8-icon toolbar layout.

---

## 5. Contributing & Reporting Bugs

Contributions, bug reports, and S Pen / stylus testing feedback are welcome!

- **Found a bug?** Open a [Bug Report](https://github.com/mrkumarawanish88/SamsungNotes/issues/new?template=bug_report.yml).
- **Have an idea?** Open a [Feature Request](https://github.com/mrkumarawanish88/SamsungNotes/issues/new?template=feature_request.yml).
- **Want to submit code?** Read [CONTRIBUTING.md](CONTRIBUTING.md) and our [Code of Conduct](CODE_OF_CONDUCT.md).
- **Security or privacy concern?** See [SECURITY.md](SECURITY.md) and [PRIVACY_POLICY.md](PRIVACY_POLICY.md).

---

## 6. License

This project is licensed under the **[PolyForm Noncommercial License 1.0.0](LICENSE)** (source-available, noncommercial).

In plain English:
- **You MAY:** clone, fork, build, modify, share, and use this software freely for **personal, educational, research, or other noncommercial purposes**.
- **You MAY NOT:** sell this software, offer it as a paid/commercial product or service, or use it for commercial purposes without separate written permission from the copyright holder.
- **Required Notice:** Keep the `Required Notice` and license text intact when sharing copies or modified versions.

For commercial licensing inquiries, please contact the repository owner.

---

## 7. Trademark Disclaimer

This is an independent community project and is **not affiliated with, endorsed by, or sponsored by Samsung Electronics Co., Ltd.** "Samsung", "Galaxy", "S Pen", and "Samsung Notes" are trademarks of Samsung Electronics Co., Ltd.
