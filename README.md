# Full-Screen Handwriting Notes (S Pen Optimised)

A native Android, offline-first, distraction-free handwriting application inspired by Samsung Notes' Screen Off Memo experience—designed for unlocked use on the **Samsung Galaxy S24 Ultra** and its **S Pen**.

---

## 1. Architecture Overview

The app follows **MVVM** with a clean separation between the low-latency native handwriting surface, Compose toolbar UI, and asynchronous local persistence:

- **`ui/canvas/HandwritingView.kt`**: Dedicated native Android `View` (hosted inside Compose via `AndroidView`) for minimum stylus-to-display latency:
  - Calls `requestUnbufferedDispatch(event)` (API 29+) for unbuffered S Pen input.
  - Processes `MotionEvent` historical samples (`getHistoricalX/Y/Pressure`, `AXIS_TILT`) and applies lightweight smoothing + fast-motion subdivision (`StrokeGeometry`).
  - Renders variable-width pressure-sensitive strokes (`StrokeRenderer`) with zero per-frame allocations on the hot path.
  - Uses a **vertical-band `SpatialStrokeIndex`** (`512 px` bands) and an **LRU `TileBitmapCache`** (`1024 px` bands, max 8 bitmaps) so only visible strokes/bands are rendered and memory stays bounded regardless of document length.
  - Separates `TOOL_TYPE_STYLUS` / `TOOL_TYPE_ERASER` (drawing/erasing), `TOOL_TYPE_FINGER` (single-finger vertical `OverScroller` fling), and palm rejection (stylus active/hover/cooldown, `FLAG_CANCELED`, multi-touch, and `touchMajor` threshold).
  - Supports **S Pen physical side button** (`BUTTON_STYLUS_PRIMARY` / `BUTTON_STYLUS_SECONDARY`) and `TOOL_TYPE_ERASER` for temporary erasing while held, restoring the previous pencil tool on release.
- **`engine/`**: Pure-Kotlin handwriting engine components (`SpatialStrokeIndex`, `StrokeGeometry`, `PartialEraserEngine`, `HistoryManager`, `StrokeRenderer`, `TileBitmapCache`).
  - `PartialEraserEngine` performs geometric polyline splitting into valid sub-strokes rather than painting white ink.
  - `HistoryManager` supports up to 150 undo/redo operations across stroke creation, stroke erasing, partial erasing, and erase-all.
- **`ui/toolbar/CompactTopToolbar.kt`**: Compact `44 dp` Jetpack Compose top toolbar with horizontal scrolling, left/right navigation arrows, icon-only controls, color/thickness popovers (including custom HSV color picker and thickness sliders), eraser mode/size popovers, undo/redo, erase-all confirmation, and pin/unpin collapse-to-arrow behaviour.
- **`data/local/`**:
  - **Room (`NotesDatabase` in WAL mode)** storing `NotebookEntity` (dimensions & scroll position) and `StrokeEntity` with compact binary `StrokeBinaryCodec` blobs (`16 bytes/point`).
  - **DataStore Preferences (`PreferencesRepository`)** persisting active tool, pencil color, custom color, pencil thickness, eraser mode, eraser radius, and toolbar pin state.
  - **`NotebookRepository`** serializing all DB writes asynchronously on `Dispatchers.IO` via a `Mutex` so rendering is never blocked.

### Handwriting Engine Evaluation: Native Canvas vs Jetpack Ink API
We evaluated **Jetpack Ink API (`androidx.ink`)** against an **optimised native Android `Canvas` + `TileBitmapCache` engine**:
- **Native Canvas** was selected because it provides direct control over geometric partial stroke splitting (`PartialEraserEngine`), custom pressure/tilt width curves, `requestUnbufferedDispatch`, bounded LRU band caching for infinite vertical scrolling, and exact Room binary persistence without alpha-API constraints.

---

## 2. Build & Installation Instructions

### Prerequisites
- JDK 17+ (tested on OpenJDK 21)
- Android SDK Platform 35 & Build-Tools 35.0.0

### Build Debug APK
```bash
./gradlew assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### Run Unit Tests
```bash
./gradlew testDebugUnitTest
```

### Install on Connected Device via ADB
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.notes.handwriting/.MainActivity
```

---

## 3. Feature Implementation Status

| Feature | Status | Notes |
|---|---|---|
| Immersive full-screen white canvas | Implemented | Hides status & nav bars; swipe to reveal transiently |
| Compact 44dp top toolbar (11 items + arrows) | Implemented | Horizontally scrollable, icon-based, pin/unpin |
| Pencil presets + custom HSV color & slider | Implemented | Black (default), Blue, Red, Green, Purple, Orange + custom |
| Pressure-sensitive S Pen handwriting | Implemented | Historical samples, `requestUnbufferedDispatch`, tilt & pressure |
| Single-finger vertical scroll & fling | Implemented | `VelocityTracker` + `OverScroller`; no horizontal scroll |
| Palm rejection | Implemented | Stylus active/hover/cooldown, `FLAG_CANCELED`, `touchMajor` |
| S Pen physical side-button temporary eraser | Implemented | Uses `BUTTON_STYLUS_PRIMARY/SECONDARY` + `TOOL_TYPE_ERASER` |
| Mode A: Stroke eraser & Mode B: Partial eraser | Implemented | Geometric stroke splitting; both work with side button |
| Infinite vertical canvas | Implemented | Auto-extends downward; spatial index + LRU band cache |
| Offline Room + DataStore persistence | Implemented | Async WAL DB writes; restores strokes, scroll & prefs |
| Undo / Redo (150 ops) & Erase All | Implemented | Confirmation dialog; Erase All is fully undoable |

---

## 4. Acceptance Criteria Verification Report

- **Verified via JVM Unit Tests (`./gradlew testDebugUnitTest`)**:
  - `SpatialStrokeIndexTest`: band indexing, viewport visibility queries, hit testing, 5,000-stroke scale query.
  - `PartialEraserEngineTest`: geometric splitting of strokes while preserving color, width, and pressure.
  - `HistoryManagerTest`: undo/redo stack semantics, redo clearing, and 100+ operation capacity.
  - `StrokeBinaryCodecTest`: lossless round-trip serialization and malformed input safety.
- **Compiled & Packaged (Instrumentation Tests Ready, No Physical Device / Emulator Attached in CI)**:
  - `NotebookDaoTest` (Room persistence) and `MainActivityTest` (Compose toolbar pin/unpin & erase-all dialog) are compiled in `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`.
- **Not Yet Verified on Physical Hardware (Requires Samsung Galaxy S24 Ultra)**:
  - Actual S Pen hardware latency at 120 Hz, physical S Pen side-button `BUTTON_STYLUS_PRIMARY` event delivery on One UI, real-world palm rejection ergonomics, and multi-hour battery/thermal profiling.

---

## 5. Physical-Device Testing Checklist (Galaxy S24 Ultra)

1. Install `app-debug.apk` on Galaxy S24 Ultra and launch directly into the white canvas.
2. Confirm status bar and navigation bar are hidden; swipe from edge to verify transient reveal.
3. Write rapidly with the S Pen: verify smooth variable-width pressure strokes, no gaps, and no perceptible lag.
4. Rest palm on the screen while writing with S Pen: verify palm does not draw or scroll the canvas.
5. Scroll vertically with one finger: verify smooth 120 Hz fling and that finger does not draw.
6. Press and hold the S Pen side button while moving across strokes: verify temporary eraser indicator appears, strokes erase (in both Stroke and Partial modes), and releasing restores the previous pencil.
7. Scroll down, write near the bottom, force-close the app, and reopen: verify strokes, scroll position, and toolbar preferences are restored.
8. Test Erase All -> Confirm -> Undo to verify full restoration.
