# Independent QA Audit & Verification Report

**Project:** Native Android Full-Screen Handwriting Application (`com.notes.handwriting`)  
**Audit Baseline Checkpoint:** Git commit `dd89c25` (tag: `qa-baseline-pre-audit`)  
**Audit Date:** 2026-12-25  
**Target Device:** Samsung Galaxy S24 Ultra (S Pen, QHD+ 1440×3120, 505 ppi, 120 Hz)  
**Debug APK Path:** `/home/antigravity/mrkumarawanish88/SamsungNotes/app/build/outputs/apk/debug/app-debug.apk`  
**Instrumentation Test APK Path:** `/home/antigravity/mrkumarawanish88/SamsungNotes/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`

---

## 1. Overall Application Readiness Assessment

**Verdict: NOT READY FOR PRODUCTION — Conditional Early Prototype (Alpha)**

The initial implementation establishes a clean, modular architecture separating a native Android `Canvas` handwriting view (`HandwritingView`), pure-Kotlin geometry/index/history engine components, a compact Jetpack Compose top toolbar (`CompactTopToolbar`), and Room + DataStore persistence. It compiles cleanly with zero Lint errors, passes all 10 baseline unit tests (plus 8 newly added QA audit/stress tests), contains no `INTERNET` permission (offline-only), and demonstrates strong spatial-index query performance (`O(visible)` ~29–58 µs across 100 to 50,000 strokes).

However, **independent code, static-analysis, and stress auditing uncovered critical P0 and P1 defects** that block real-world daily use on a Samsung Galaxy S24 Ultra:

- **4 × P0 (Critical)** defects: broken palm-before-stylus / multi-pointer input handling (lost strokes & stuck `isStylusDown`), startup DB-load race wiping early strokes + pre-layout scroll clamping, unbounded eager loading of the entire notebook at startup with SQLite `CursorWindow` scaling risk, and `SQLITE_MAX_VARIABLE_NUMBER` (>999 IDs) crash risk compounded by silent exception swallowing.
- **8 × P1 (High)** defects: dropped rapid Undo/Redo mutations, non-FIFO async DB write ordering race (resurrected deleted strokes), synchronous ~5.6 MiB `Bitmap.createBitmap` + full-band re-rasterization on the main UI thread with unsafe `Bitmap.recycle()`, S24 Ultra top punch-hole camera cutout colliding with the centered toolbar and expand arrow, missing `onGenericMotionEvent` (`ACTION_BUTTON_PRESS`/`ACTION_BUTTON_RELEASE`) + no S Pen button fallback, `O(N log N)` full-notebook `allStrokes()` copy/sort on the UI thread during partial erase commits, unsmoothed active-stroke rendering that jumps on `ACTION_UP`, and `PartialEraserEngine` deleting entire sparse 2-point strokes instead of splitting them.
- **9 × P2 (Medium)** and **7 × P3 (Low)** defects covering raw `px` instead of `dp` stroke sizes (hair-thin lines on 505 ppi), DataStore slider write storms, 56 MiB debug APK bloat from `material-icons-extended` (105× larger than app code), toolbar flicker/dead boolean, `FLAG_CANCELED` API 33 Lint warning on `minSdk = 29`, missing performance monitor, and accessibility/test issues.
- **Hardware validation gap:** No physical Samsung Galaxy S24 Ultra, macOS Android Studio installation, or Android emulator was accessible from this remote Linux VM; all emulator tests are `NOT TESTED` and all S Pen hardware behaviors are `REQUIRES PHYSICAL DEVICE TESTING`.

**No application source code, resources, manifest, or build configuration files were modified during this audit.**

---

## 2. Environment & Testing Scope Disclosure

This audit executed inside a **remote Linux x86_64 VM**, not on your local macOS machine. Tools and devices actually present vs. unavailable:

| Item | Status in Audit Environment | Details |
|---|---|---|
| OS / Architecture | Available | `Linux devbox 6.18.65 x86_64 GNU/Linux` (Ubuntu 24.04) |
| JDK | Available | OpenJDK `21.0.13.0.3` (`compileOptions` / `jvmTarget` = 17) |
| Gradle | Available | Gradle Wrapper `8.8` (embedded Kotlin `1.9.22`; project Kotlin `2.0.21`) |
| Android SDK | Available | `/opt/android-sdk` — `platforms;android-{34,35,36}`, `build-tools;{33.0.2,34.0.0,35.0.0}`, `platform-tools 37.0.1`, `cmdline-tools` (`avdmanager`, `apkanalyzer`) |
| Android Studio GUI | **Unavailable** | Not installed in remote Linux VM (`find` found no Studio binary); cannot inspect user's macOS Android Studio installation |
| Android Emulator / AVDs | **Unavailable** | No `emulator` binary, no `/dev/kvm`, `avdmanager list avd` returned empty |
| Physical Samsung Galaxy S24 Ultra | **Unavailable** | `adb devices -l` returned empty list; cannot reach USB-connected phone on macOS |
| Git Checkpoint | Completed | Root commit `dd89c25` created and tagged `qa-baseline-pre-audit` (`41 files changed, 4019 insertions(+)`) |

---

## 3. Build, Static Analysis & APK Verification Results

### 3.1 Clean Build (`./gradlew clean testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest --warning-mode all`)
- **Result:** `BUILD SUCCESSFUL in 1m 2s` (82 actionable tasks: 81 executed, 1 up-to-date), exit code `0`.
- **Gradle / AGP Warning:**
  - `WARNING: We recommend using a newer Android Gradle plugin to use compileSdk = 35. This Android Gradle plugin (8.5.2) was tested up to compileSdk = 34.`
- **Native Library Packaging Note:**
  - `stripDebugDebugSymbols`: `Unable to strip the following libraries, packaging them as they are: libandroidx.graphics.path.so, libdatastore_shared_counter.so.`
- **Dependencies & Compatibility:**
  - `compileSdk = 35`, `targetSdk = 35`, `minSdk = 29` (Android 10–15).
  - Kotlin `2.0.21`, KSP `2.0.21-1.0.27`, Compose BOM `2024.10.01`, Room `2.6.1`, DataStore `1.1.1`, Coroutines `1.9.0`.
  - No missing or conflicting dependencies encountered during resolution (Google Maven Central mirror configured in `settings.gradle.kts`).

### 3.2 Android Lint (`lintDebug`)
- **Report Location:** `app/build/reports/lint-results-debug.html` and `app/build/reports/lint-results-debug.xml`.
- **Summary:** **0 Errors**, **44 Warning entries** (18 unique issues; Lint duplicates dependency warnings across debug, unitTest, and androidTest models).

| Severity | Lint ID | Category | Location | Message |
|---|---|---|---|---|
| Warning | `InlinedApi` | Correctness | `HandwritingView.kt:394` | `Field requires API level 33 (current min is 29): android.view.MotionEvent#FLAG_CANCELED` |
| Warning | `ClickableViewAccessibility` | Accessibility | `HandwritingView.kt:292` | `Custom view HandwritingView overrides onTouchEvent but not performClick` |
| Warning | `ObsoleteSdkInt` | Performance | `HandwritingView.kt:327` | `Unnecessary; SDK_INT is always >= 29` |
| Warning | `ObsoleteSdkInt` | Performance | `app/src/main/res/mipmap-anydpi-v26` | `This folder configuration (v26) is unnecessary; minSdkVersion is 29` |
| Warning | `OldTargetApi` | Correctness | `app/build.gradle.kts:15` | `Not targeting the latest versions of Android; compatibility modes apply` |
| Warning | `AndroidGradlePluginVersion` | Correctness | `gradle/libs.versions.toml:2` | Newer `com.android.application` available (`8.5.2` → `9.5.3`) |
| Warning | `GradleDependency` (×12 unique) | Correctness | `gradle/libs.versions.toml:5-14` | Newer versions flagged for `core-ktx` (`1.15.0` → `1.20.0`), `lifecycle-*` (`2.8.7` → `2.11.1`), `activity-compose` (`1.9.3` → `1.13.1`), `compose-bom` (`2024.10.01` → `2026.12.00`), `room-*` (`2.6.1` → `2.8.5`), `datastore-preferences` (`1.1.1` → `1.3.0`), `androidx.test.ext:junit` (`1.2.1` → `1.3.0`), `espresso-core` (`3.6.1` → `3.7.0`) |

### 3.3 Debug APK Verification (`aapt2`, `apkanalyzer`, `apksigner`, `unzip`)
- **Debug APK:** `/home/antigravity/mrkumarawanish88/SamsungNotes/app/build/outputs/apk/debug/app-debug.apk`
  - **File size:** `58,242,887` bytes (`56M` on disk)
  - **Estimated download size:** `14,501,644` bytes (~`13.8 MiB`)
- **AndroidTest APK:** `/home/antigravity/mrkumarawanish88/SamsungNotes/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` (`2.3M`)
- **Package Name:** `com.notes.handwriting` (`versionCode = 1`, `versionName = "1.0.0"`)
- **Label / Launchable Activity:** `Notes` / `com.notes.handwriting.MainActivity`
- **Supported Android Versions:** `minSdkVersion = 29` (Android 10), `targetSdkVersion = 35`, `compileSdkVersion = 35` (Android 15)
- **ABIs:** `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`
- **Permissions (`aapt2 dump permissions`):** Only `com.notes.handwriting.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` — **no `INTERNET` permission** (confirms offline-only operation).
- **Signature (`apksigner verify --verbose`):** `Verifies` — APK Signature Scheme **v2: true** (`v1: false`, `v3: false`, 1 signer).
- **APK Size & DEX Breakdown (Root Cause of 56 MiB Debug APK):**
  - `classes.dex`: `44,708,028` bytes (`42.6 MiB`) uncompressed
  - `classes10.dex`: `12,524,964` bytes (`11.9 MiB`) uncompressed
  - `resources.arsc`: `415,688` bytes
  - Total defined DEX bytecode: `24,580,619` bytes (`118,340` methods)
  - `androidx.compose.material.icons`: **`14,204,182` bytes (`23,529` methods — 57.8% of total DEX bytecode)** across 5 icon packs (`twotone`, `rounded`, `outlined`, `filled`, `sharp` — 4,409 methods each)
  - Actual application code `com.notes.handwriting`: **`135,267` bytes (`1,054` methods)** — `material-icons-extended` is **105× larger than the entire application's own bytecode** for only **14 icons** actually imported in `CompactTopToolbar.kt`.
  - Release builds enable `isMinifyEnabled = true` and `isShrinkResources = true`, which will strip unused icons in release, but debug startup/install/DEX-load remain heavily bloated.

---

## 4. Unit Test & Instrumentation Test Results

### 4.1 Baseline JVM Unit Tests (10/10 Passed)
Run during `./gradlew clean testDebugUnitTest ...`:

| Test Suite | Tests | Failures | Errors | Skipped | Time |
|---|---:|---:|---:|---:|---:|
| `com.notes.handwriting.data.local.StrokeBinaryCodecTest` | 2 | 0 | 0 | 0 | `0.109s` |
| `com.notes.handwriting.engine.HistoryManagerTest` | 2 | 0 | 0 | 0 | `0.026s` |
| `com.notes.handwriting.engine.PartialEraserEngineTest` | 2 | 0 | 0 | 0 | `0.008s` |
| `com.notes.handwriting.engine.SpatialStrokeIndexTest` | 4 | 0 | 0 | 0 | `0.051s` |
| **Baseline Total** | **10** | **0** | **0** | **0** | **`0.194s`** |

### 4.2 Non-Destructive QA Audit & Stress Tests Added (8/8 Passed)
Added under `app/src/test/java/com/notes/handwriting/qa/` without touching `app/src/main/`:

| Test Suite | Tests | Failures | Errors | Skipped | Time |
|---|---:|---:|---:|---:|---:|
| `com.notes.handwriting.qa.QaDefectAndPersistenceAuditTest` | 7 | 0 | 0 | 0 | `0.121s` |
| `com.notes.handwriting.qa.QaStressBenchmarkTest` | 1 | 0 | 0 | 0 | `1.386s` |
| **Combined Suite Total (`./gradlew testDebugUnitTest --rerun-tasks`)** | **18** | **0** | **0** | **0** | **`1.536s`** |

Key `[QA_AUDIT]` findings verified programmatically:
- `persistence_roundtrip=PASS partial_replace_count=2 scroll=500.0`
- `delete_all_reset_scroll=PASS remaining=0 scroll=0.0`
- `history_all_ops_and_cap_150=PASS undoCount=150`
- `renderer_pressure_tilt_monotonic=PASS rLow=1.48 rMid=3.00 rHigh=4.69 rTilted=3.36`
- `DEFECT_CONFIRMED partial_eraser_drops_2pt_stroke removed=1 added=0 (expected 2 split segments)`
- `DEFECT_CONFIRMED partial_eraser_createdAt_collision strokeB=1001 splitPiece2=1001`
- `DEFECT_CONFIRMED StrokeEntity_equals_hashCode_mismatch diffCreatedAtEquals=false sameHash=true diffBoundsEquals=true`
- `s24_ultra_physical_sizes pxPerMm=19.88 extraFineMin=0.060mm (1.20px) fineMin=0.089mm (1.78px) fineMid=0.181mm (3.60px) medEraserDiameter=3.42mm (68px)`

*(Note: During initial authoring of `QaStressBenchmarkTest.kt`, a Kotlin string-concatenation `.format()` precedence bug failed once before being switched to `String.format(...)`; no app code was involved.)*

### 4.3 Android Instrumentation Tests (`NOT TESTED`)
- `NotebookDaoTest` (1 test: in-memory Room save/restore) and `MainActivityTest` (2 Compose UI tests: pin/unpin toggle, erase-all confirmation dialog) compiled into `app-debug-androidTest.apk`, but were **NOT TESTED** because no emulator or physical device is connected in this VM.
- **Latent test defect detected in `MainActivityTest.kt:24`:** `tool_pin` is the 10th item inside a horizontally scrollable row (`378 dp` content width). On typical portrait phone widths (`<= 412 dp`, where inner viewport width is `<= 320 dp`), `tool_pin` lies off-screen/clipped behind the right scroll chevron; `onNodeWithTag("tool_pin").performClick()` will likely fail on portrait devices unless `.performScrollTo()` is called first.

---

## 5. Emulator & Physical Device Testing Results

### 5.1 Android Emulator (`NOT TESTED`)
No Android emulator binary, KVM acceleration, or AVD exists in this remote VM. Therefore, visual layout verification, screenshots, immersive-mode runtime checks, Compose popup rendering, lifecycle rotation/background tests, and Logcat inspection are **NOT TESTED**.

### 5.2 Physical Samsung Galaxy S24 Ultra (`REQUIRES PHYSICAL DEVICE TESTING`)
No physical Android device is connected via ADB to this VM. Do **not** treat any S Pen, palm-rejection, 120 Hz latency, or One UI system-gesture behavior as verified until you execute the steps below on your Mac with the Galaxy S24 Ultra attached:

#### Step-by-Step Mac + S24 Ultra Validation Instructions
1. **Install & Launch (from macOS Terminal):**
   ```bash
   adb devices -l
   adb install -r /path/to/app/build/outputs/apk/debug/app-debug.apk
   adb logcat -c
   adb shell am start -W -n com.notes.handwriting/.MainActivity
   ```
   Record the printed `TotalTime` (cold startup ms).
2. **Visual & Cutout Check:** Capture a screenshot (`adb exec-out screencap -p > s24_launch.png`). Inspect whether the top camera punch-hole overlaps the center icons of the pinned toolbar (`Eraser` / `Eraser mode` / `Eraser thickness`) or the unpinned expand arrow.
3. **Immersive Full-Screen Check:** Verify status bar and navigation bar are hidden on launch; swipe down from the top edge and up from the bottom edge to confirm transient system bar reveal and auto-hide.
4. **Toolbar Scrolling & Pin/Unpin:** Swipe the top toolbar left/right and tap the `<` / `>` chevrons. Tap the Pin icon to unpin; verify it collapses to the top arrow, tap the arrow to reveal transiently, and verify whether re-pinning flickers.
5. **S Pen Writing, Pressure, Tilt & Smoothness:** Write fast cursive, slow strokes, dots, light-pressure lines, heavy-pressure lines, and tilted strokes. Check if `EXTRA_FINE`/`FINE` feel too thin at 505 ppi and whether strokes jump/snap visually when lifting the pen.
6. **Palm Rejection & Multi-Pointer Defect Verification (Critical P0 Check):**
   - **Test 6a (Stylus first, palm second):** Start writing with S Pen, rest your palm on screen, lift S Pen *before* lifting palm. Confirm whether the stroke disappears or S Pen locks up (tests Defect #1).
   - **Test 6b (Palm first, stylus second):** Rest your palm firmly on the white canvas, then try writing with the S Pen while the palm remains down. Record whether ink appears (tests Defect #1).
   - **Test 6c (Natural writing posture):** Write 3 lines normally while resting hand/wrist. Note any accidental scrolling or stray dots.
7. **Single-Finger Scrolling & Finger Drawing Prevention:** Drag vertically with one finger (verify smooth fling, no ink, no horizontal drift). Confirm touch responsiveness immediately after lifting S Pen (220 ms cooldown).
8. **S Pen Hover & Physical Side Button:**
   - Hover the S Pen ~5 mm above the screen in Eraser mode — confirm circular cursor appears and tracks smoothly.
   - While Pencil is selected, **press and hold the S Pen physical side button while hovering stationary** — record whether the `"Stroke Eraser • S Pen"` / `"Partial Eraser • S Pen"` badge appears immediately (tests Defect #9).
   - While holding the side button, drag across existing handwriting in both **Stroke** and **Partial** modes; release the button and verify the previous pencil tool, color, and thickness return.
9. **Eraser Modes & Rapid Undo/Redo (Critical P1 Check):**
   - Draw 10 strokes; tap **Undo** rapidly 5 times within 1 second — verify all 5 disappear visually (tests Defect #5).
   - Draw a stroke, immediately tap **Undo**, force-close the app (`adb shell am force-stop com.notes.handwriting`), reopen — check if the undone stroke reappears (tests Defect #6).
   - Draw a single short 2-point tap-drag line quickly and erase its middle in Partial mode — check if the whole line vanishes (tests Defect #12).
10. **Infinite Scroll & Persistence:** Scroll downward past multiple screen heights writing near the bottom. Verify smooth downward auto-extension. Background (`HOME`) and force-stop/reopen; verify strokes, color, thickness, pressure, scroll offset, and toolbar pin preference restore. Run **Erase All → Cancel**, then **Erase All → Confirm → Undo**.
11. **Collect Diagnostics:**
    ```bash
    adb shell dumpsys gfxinfo com.notes.handwriting framestats > s24_gfxinfo.txt
    adb shell dumpsys meminfo com.notes.handwriting > s24_meminfo.txt
    adb logcat -d -s AndroidRuntime:E NotebookRepository:E *:W > s24_logcat.txt
    ```
12. **Run Instrumentation Tests on Device:**
    ```bash
    ./gradlew connectedDebugAndroidTest
    ```

---

## 6. Performance Measurements & Handwriting Engine Audit

### 6.1 Actual JVM Stress Benchmark (`QaStressBenchmarkTest`)
Measured on `devbox` x86_64 OpenJDK 21 (`JVM maxHeapMb = 512.0`, `rawPointsPerStroke = 40`, Galaxy S24 Ultra viewport `1440×3120 px`).

**Smoothing Expansion Factor:**
- `StrokeGeometry.smoothAndInterpolate(100 strokes)`: **`10.41 ms`** total (`0.104 ms/stroke`), **`4,000` raw pts → `11,800` smoothed pts (`2.95×` point expansion)**.
- *Important:* Because `HandwritingView.commitPencilStroke()` (`HandwritingView.kt:522-527`) persists the **smoothed** points rather than raw samples, real-world SQLite blob size and heap usage will be **~2.95× larger** than the raw-point figures in the table below.

| Stroke Tier | Doc Height (px) | Base Heap (MiB) | Post-Index Heap (MiB) | Heap Δ (MiB) | `addAll` (ms) | `queryRange` avg (µs) | Visible Strokes | `hitTest` avg (µs) | `allStrokes()` avg (ms) | `PartialEraser` avg (µs) | Codec Encode (ms) | Codec Decode (ms) | Raw Blob Size (MiB) | vs. 2 MiB `CursorWindow` | Est. Smoothed Blob (~2.95×) |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| **100** | 2,494 | 12.5 | 12.7 | 0.2 | 0.98 | 57.6 | 50 | 0.7 | 0.09 | 18.9 | 4.02 | 2.60 | 0.06 | 0.03× | ~0.18 MiB |
| **1,000** | 24,994 | 12.3 | 14.1 | 1.8 | 1.83 | 48.2 | 126 | 22.8 | 0.62 | 501.2 | 5.26 | 4.84 | 0.62 | 0.31× | ~1.83 MiB |
| **10,000** | 249,994 | 12.3 | 29.7 | 17.4 | 14.34 | 41.4 | 126 | 7.5 | 2.15 | 132.6 | 23.26 | 25.10 | 6.18 | **3.09×** | **~18.2 MiB** |
| **50,000** | 1,249,994 | 12.3 | 99.1 | **86.8** | 56.70 | 28.7 | 126 | 5.7 | 1.71 | 143.8 | 256.08 | **322.07** | **30.90** | **15.45×** | **~91.2 MiB** |

*(Notes: `queryRange` latency improved slightly at higher tiers due to JVM JIT warmup; 126 visible strokes remained constant once doc height exceeded viewport height. `allStrokes()` averaged 1.71–2.15 ms on desktop x86_64 with pre-sorted `createdAt`, which hides Android ART GC pressure and post-partial-erase unsorted `createdAt` worst-case costs. On mobile SQLite + ARM, multi-window CursorWindow paging over 30–91 MiB blobs will be substantially slower than pure-JVM `decodeMs=322 ms`.)*

### 6.2 Handwriting Engine Architectural Audit (7 Criteria)

| Engine Criterion | Assessment | Technical Evidence |
|---|---|---|
| Vector-based stroke storage | **Good** | Stores `StrokePoint(x, y, pressure, tilt)` lists as compact little-endian binary blobs (`8B header + 16B/point`) in `StrokeBinaryCodec.kt`. However, persists **2.95× expanded** post-smoothed points instead of raw input. |
| Avoids unnecessary full-canvas redraws | **Weak** | Committed strokes use `TileBitmapCache` (1024 px bands), but: (a) `invalidateRange` throws away the **entire 1440×1024 band** on every single stroke commit and every single eraser move step; (b) `HandwritingView.onDraw` redraws **all active raw points from index 0** on every `ACTION_MOVE` without dirty-rect invalidation (`invalidate()` full screen); (c) `updateToolConfig` calls `invalidate()` unconditionally on Compose recomposition. |
| Avoids large bitmap allocations | **Weak** | Bounds cache to 8 bands (`maxCachedBands = 8`), avoiding single huge bitmaps. However, each S24 Ultra QHD+ band (`1440×1024 ARGB_8888`) is **`5.625 MiB` (`5,898,240` bytes)**, totaling **`45.0 MiB`** peak cache, and is allocated **synchronously on the main UI thread** inside `onDraw` (`TileBitmapCache.kt:50`) and eagerly recycled (`oldValue.recycle()`). |
| Renders only visible content | **Good** | `SpatialStrokeIndex` (`512 px` bands) and `onDraw` loop (`firstBand..lastBand`) only query/draw visible bands (~28–58 µs query time regardless of total document length). |
| Handles long notebooks efficiently | **Poor (Storage/RAM)** | In-memory query is `O(visible)`, but startup calls `dao.getAllStrokes()` (`NotebookDao.kt:17-18`), loading the **entire** notebook into RAM even though a `(notebookId, minY, maxY)` Room index already exists and is completely unused. 50,000 smoothed strokes ≈ ~91 MiB blobs / ~250+ MiB heap. |
| Processes stylus events with low latency | **Partial** | Calls `requestUnbufferedDispatch(event)` and consumes `getHistorical*` samples. However, lacks motion prediction (`androidx.input:input-motionprediction`), front-buffer rendering (`GLFrontBufferedRenderer` / `CanvasFrontBufferedRenderer`), dirty-rect invalidation, and `onGenericMotionEvent` side-button handling. |
| Persistence non-blocking to input | **Good (with race flaw)** | Writes execute asynchronously on `Dispatchers.IO` under `writeMutex`, so input frames are not blocked by SQLite disk I/O. However, separate `ioScope.launch` calls break FIFO ordering (Defect #6). |

---

## 7. Persistence & Data Integrity Audit

- **Offline Operation:** Verified via `aapt2 dump permissions` — zero network permissions declared.
- **Database Configuration:** Room `NotesDatabase` uses `JournalMode.WRITE_AHEAD_LOGGING` (`NotesDatabase.kt:27`), `exportSchema = false` (migration history disabled — risky for future multi-notebook upgrades).
- **Verified via `QaDefectAndPersistenceAuditTest` (Fake DAO):**
  - Stroke coordinates (`x`, `y`), `pressure`, `tilt`, `colorArgb`, `baseWidthPx`, bounding boxes, `contentHeightPx`, and `scrollOffsetY` survive save → load round-trip without loss.
  - Partial-erase `replaceStrokesAsync` atomically replaces parent stroke with split strokes and updates viewport state.
  - `deleteAllStrokesAsync` clears all strokes and resets `scrollOffsetY` to `0f`.
- **Integrity Risks Found in Code Review:**
  - Startup race deletes strokes drawn before DB load completes (Defect #2).
  - Non-FIFO async write queue can resurrect deleted strokes (Defect #6).
  - `deleteStrokesByIds` breaks on `>999` IDs on SQLite < 3.32 (API 29–30) and all DB failures are silently swallowed (Defect #4).
  - In-progress stroke is dropped if `onPause()` interrupts writing; `persistViewportOnPause()` is fire-and-forget without blocking flush/WorkManager (Defect #18).
  - Toolbar preferences (`activeTool`, `pencilColorArgb`, `customColorArgb`, `pencilWidthPx`, `eraserMode`, `eraserRadiusPx`, `isToolbarPinned`) persist via DataStore Preferences, but slider drags trigger rapid write storms (Defect #14).

---

## 8. UI/UX Review (vs. Samsung Notes Screen Off Memo)

- **Strengths:** Clean white sheet-of-paper aesthetic, zero headers, zero note titles, zero bottom toolbar, zero ads, instant launch directly into canvas, clear icon-based tool layout with subtle active tinting (`#1A73E8`), popover selectors rather than bulky modal dialogs, and a subtle pill badge for temporary S Pen erasing.
- **Screen-Space Utilization & Top Cutout Issue:**
  - Toolbar height is `44 dp` + `6 dp * 2` vertical padding = **`56 dp` total height** (compact, ~6–7% of S24 Ultra portrait height). However, **the Galaxy S24 Ultra's centered top camera punch-hole** sits directly inside the top edge (`shortEdges` cutout mode in `themes.xml:8`), and `CompactTopToolbar` applies **no `displayCutoutPadding()`** (`CompactTopToolbar.kt:105-117, 326-346`). When pinned, the camera hole overlaps the center tools (`Eraser` / `Eraser mode`); when unpinned, it overlaps the collapsed expand arrow (`padding(top = 4.dp)`).
- **Horizontal Scroll Math:**
  - Fixed toolbar chrome: `16 dp` outer padding + `4 dp` inner padding + `36 dp` left chevron + `36 dp` right chevron = **`92 dp`**.
  - Scrollable tools row: 10 items × `36 dp` + 9 gaps × `2 dp` = **`378 dp`** content width.
  - On S24 Ultra portrait (`~411–412 dp` effective width), viewport width for tools is **`~320 dp`** → ~1.6 icons (`Erase all`, `Pin/Unpin`) are pushed off-screen/clipped behind the right arrow, requiring scrolling just to reach `Pin`. Compared to Screen Off Memo (which surfaces the most critical tools immediately without hiding pin/clear), tightening padding or using a slightly wider pill/smaller chevrons warrants review.
- **Usability & Accessibility:**
  - Stroke presets (`2.5–18 px`) and eraser presets (`18–84 px`) use raw pixels instead of `dp`, appearing tiny on S24 Ultra (`0.060–0.181 mm` fine strokes; `3.42 mm` medium eraser).
  - Touch targets are smaller than Material's `48×48 dp` guideline: toolbar buttons are `36 dp`, color swatches in the popover are `28 dp`, and the collapsed arrow is `~24 dp` tall.
  - Custom color picker (`CompactTopToolbar.kt:469-486`) does not show a selected checkmark or preview swatch for the saved `customColorArgb` once applied.
  - Adjusting eraser mode or radius unexpectedly switches the active tool away from Pencil (`NotesViewModel.kt:167-179`), hindering users configuring the S Pen side button while keeping Pencil active.

---

## 9. Architecture & Code Review — Classified Defect Register

### P0 — Critical

| # | Defect | Location | Impact & Details | Recommended Fix |
|---|---|---|---|---|
| 1 | **Palm-before-stylus / multi-pointer input broken** | `HandwritingView.kt:292-390` | `onTouchEvent` inspects only `event.actionIndex`; `handleStylusEvent` ignores `ACTION_POINTER_DOWN`/`ACTION_POINTER_UP` and reads `event.x`/`event.y` (always pointer 0). If palm touches before S Pen, S Pen cannot start a stroke; if palm touches during writing and S Pen lifts first, `isStylusDown` sticks `true` and the stroke is lost. | Track active stylus by `pointerId`, handle `ACTION_POINTER_DOWN`/`ACTION_POINTER_UP`, use `getX(idx)`/`getY(idx)`/`getPressure(idx)`, and cancel only finger pointers when stylus arrives. |
| 2 | **Startup race wipes early strokes & clamps scroll before layout** | `MainActivity.kt:89-99`, `HandwritingView.kt:130-144` | Async Room load completes *after* canvas is interactive; `loadNotebookState` calls `spatialIndex.clear()`, wiping any strokes written right after launch. If `view.height == 0`, `minHeight` falls back to `1f`, miscomputing `contentHeightPx` and clamping `scrollOffsetY`. | Merge loaded strokes with any newly drawn strokes (by ID/timestamp) or gate first frame/input, and defer initial scroll clamping until `onSizeChanged` / layout pass completes. |
| 3 | **Unbounded eager load of entire notebook + SQLite `CursorWindow` risk** | `NotebookDao.kt:17-18`, `NotebookRepository.kt:31` | `getAllStrokes()` loads and decodes every stroke in the notebook at startup, ignoring the unused `(notebookId, minY, maxY)` index. Stress test shows 50k raw strokes = `30.9 MiB` (`15.5× CursorWindow`), ~`91 MiB` smoothed (~`45× CursorWindow`), causing slow cold starts and OOM risk on long notebooks. | Implement viewport-based lazy chunk queries (`WHERE notebookId = :id AND maxY >= :top AND minY <= :bottom`) with an LRU in-memory chunk cache and bounded pre-fetch buffer. |
| 4 | **`SQLITE_MAX_VARIABLE_NUMBER` (>999) crash + silent DB error swallowing** | `NotebookDao.kt:26-27`, `NotebookRepository.kt:53-55, 82-84, 105-107, 128-130` | `DELETE FROM strokes WHERE id IN (:strokeIds)` exceeds SQLite's 999 bind-parameter limit on API 29–30 when undoing/redoing large erase batches. `runCatching` logs and swallows every DB error with no UI feedback, silently desyncing memory from disk. | Chunk `deleteStrokesByIds` into batches of `<= 900` IDs inside `@Transaction`; expose a persistence error `StateFlow` / non-intrusive toast/banner and retry queue. |

### P1 — High

| # | Defect | Location | Impact & Details | Recommended Fix |
|---|---|---|---|---|
| 5 | **Single `pendingMutation` slot drops rapid Undo/Redo operations** | `NotesViewModel.kt:44, 243-289`, `MainActivity.kt:102-119` | `StateFlow<NotesUiState>` holds only one `pendingMutation`. Rapid taps overwrite the previous unconsumed mutation before `LaunchedEffect` runs, leaving ghost strokes on screen while history and DB advanced. | Replace single nullable state with a `Channel<CanvasMutation>(Channel.UNLIMITED)` (or `SharedFlow` with buffer) collected sequentially. |
| 6 | **Non-FIFO async DB write ordering race** | `NotebookRepository.kt:23, 40-133` | Each persistence call spawns a separate `ioScope.launch` on multi-threaded `Dispatchers.IO`; coroutine scheduling before `writeMutex.withLock` is not FIFO. Quick draw → undo can execute `DELETE` before `INSERT`, resurrecting deleted strokes on restart. | Replace `ioScope.launch` + `Mutex` with a single sequential command `Channel` consumed by one coroutine (or `Dispatchers.IO.limitedParallelism(1)`). |
| 7 | **Synchronous 5.6 MiB `Bitmap.createBitmap` + full-band redraw + unsafe `recycle()` on UI thread** | `TileBitmapCache.kt:20-29, 50-62, 65-74`, `HandwritingView.kt:533, 595, 604, 613` | Each stroke lift and each eraser step recycles and synchronously allocates/re-rasterizes entire `1440×1024 ARGB_8888` bands (`5.625 MiB` each) on the UI thread, causing 120 Hz frame drops. Calling `bitmap.recycle()` while HWUI `RenderThread` still references it can throw `Canvas: trying to use a recycled bitmap`. | Drop manual `recycle()` (let ART/GC handle it or recycle after `onFrameDraw`/RenderThread fence), pool/reuse bitmaps (`inBitmap` / dirty-rect repaint instead of reallocating), and rasterize off-thread if needed. |
| 8 | **S24 Ultra display cutout overlaps centered toolbar & collapsed expand arrow** | `themes.xml:8`, `CompactTopToolbar.kt:105-117, 326-346` | `windowLayoutInDisplayCutoutMode = shortEdges` without `Modifier.displayCutoutPadding()` places the top camera punch-hole directly over center toolbar icons and the unpinned expand arrow. | Apply `Modifier.displayCutoutPadding()` (or `WindowInsets.displayCutout` top inset) on `CompactTopToolbar`'s root `Column` while letting the white canvas draw edge-to-edge behind it. |
| 9 | **S Pen side button lacks `onGenericMotionEvent` & hardware fallback** | `HandwritingView.kt:259-290, 651-655` | Pressing/releasing the side button while hovering stationary does not fire `ACTION_HOVER_MOVE` in all cases; missing `onGenericMotionEvent` (`ACTION_BUTTON_PRESS`/`ACTION_BUTTON_RELEASE`). No fallback toggle/logging if One UI intercepts stylus button events. | Override `onGenericMotionEvent` for stylus button transitions, add diagnostic flag/logging for physical verification, and document/provide an optional quick-toggle fallback if One UI suppresses events. |
| 10 | **`commitEraserGesture` calls `spatialIndex.allStrokes()` on UI thread** | `HandwritingView.kt:633` | Iterates and TimSorts the entire notebook (`O(N log N)`) and allocates a full list copy just to retrieve split strokes matching `gesturePartialCurrentIds` (`~1.7–2.2 ms` desktop JVM at 10k–50k, worse under ART GC / unsorted `createdAt`). | Add `getById(id): Stroke?` to `SpatialStrokeIndex` and look up only `gesturePartialCurrentIds` (`O(k)`). |
| 11 | **Active stroke redraws all raw points unsmoothed, then snaps on `ACTION_UP`** | `HandwritingView.kt:237-245, 501-543` | Redraws the entire raw polyline every `ACTION_MOVE` with full-screen `invalidate()` and no smoothing, causing visible geometry shift when `StrokeGeometry.smoothAndInterpolate` runs on `ACTION_UP`. | Incrementally smooth/render live segments (or use `CanvasFrontBufferedRenderer` / dirty-rect invalidation) and cache wet-ink path segments so live ink matches committed ink seamlessly. |
| 12 | **`PartialEraserEngine` deletes entire sparse/2-point strokes instead of splitting** | `PartialEraserEngine.kt:53-74` | Confirmed by `defectProof_partialEraserDeletesEntireSparseTwoPointStroke`: erasing the center of a 2-point stroke `(0,100)→(200,100)` discards both endpoints (`added=0`) because segments with `size == 1` are dropped without computing circle-segment intersection points. | Compute analytic ray/segment-circle intersection points so surviving segments keep proper cut endpoints and `size >= 2`. |

### P2 — Medium

| # | Defect | Location | Impact & Details | Recommended Fix |
|---|---|---|---|---|
| 13 | **Raw `px` used instead of `dp` for pencil & eraser presets** | `ToolModels.kt:22-35`, `CompactTopToolbar.kt:588, 694` | At S24 Ultra `505 ppi` (`19.88 px/mm`), `EXTRA_FINE` min width = `0.060 mm` (`1.20 px`), `FINE` mid = `0.181 mm` (`3.60 px`), `MEDIUM` eraser = `3.42 mm` diameter — ultra-thin and inconsistent across screen resolution changes (FHD+ vs QHD+). | Store canonical sizes in `dp` (or normalized `mm`) and convert using `resources.displayMetrics.density` when rendering and hit-testing. |
| 14 | **DataStore disk write storm during slider drags** | `CompactTopToolbar.kt:594-597, 700-703`, `NotesViewModel.kt:160-179` | Every slider drag frame fires two `dataStore.edit` disk writes (`setPencilWidth` + `setActiveTool` / `setEraserRadius` + `setActiveTool`). | Update in-memory preview state during `onValueChange` and persist once in `onValueChangeFinished`. |
| 15 | **56 MiB debug APK bloat from `material-icons-extended`** | `app/build.gradle.kts:65` | Bundles `14.2 MiB` / `23,529` DEX methods (`105×` larger than app code) for only 14 icons, inflating install time and debug cold-start DEX loading. | Replace `material-icons-extended` with 14 lightweight vector drawables in `res/drawable/` (or `material-icons-core` + a few custom vectors). |
| 16 | **Unnecessary `HandwritingView.invalidate()` on every recomposition** | `MainActivity.kt:135-144`, `HandwritingView.kt:115-128` | `updateToolConfig` unconditionally calls `invalidate()`, redrawing the full canvas even when tool properties did not change (e.g., Undo/Redo badge or dialog state change). | Short-circuit `updateToolConfig` when all 5 parameters match current values; only invalidate when cursor/tool visibility actually changes. |
| 17 | **Toolbar re-pin flicker & dead boolean expression** | `NotesViewModel.kt:181-190` | `isToolbarTemporarilyExpanded = !nextPinned && false` (always `false`) collapses toolbar for one frame before DataStore emits `isToolbarPinned = true` when re-pinning from temporarily expanded state. | Simplify to `false` only when unpinning, or optimistically update `isToolbarPinned` in state until DataStore confirms. |
| 18 | **In-progress stroke lost on `onPause()` + fire-and-forget viewport save** | `MainActivity.kt:58-66` | If Android backgrounds/interrupts the activity mid-stroke, `activeRawPoints` are never committed. Viewport persistence launches an unjoined coroutine that can be killed before completing. | Commit any active non-empty stroke on `onPause()`, and synchronously flush pending writes with a short bounded timeout or lifecycle-safe application scope. |
| 19 | **Missing performance monitor & empirical Ink API evaluation** | Architecture (`app/src/main/**`), `README.md:27-29` | Original §14 requested a performance monitoring component and §4 requested evaluating Jetpack Ink API vs Native Canvas; no perf-monitoring module exists in source, and Ink API evaluation is prose-only without benchmark comparison. | Add optional debug-only frame/latency monitor (`FrameMetricsAggregator` / `onFrameMetricsAvailable`) and document empirical comparison if Ink API leaves alpha/beta. |
| 20 | **Configuring eraser mode/thickness switches active tool to Eraser** | `NotesViewModel.kt:167-179` | Users trying to preset S Pen side-button eraser size/mode are forced off Pencil mode. | Remove `setActiveTool(ActiveTool.ERASER)` from `selectEraserMode`/`selectEraserRadius` (only `selectEraser` should switch the active tool). |
| 21 | **Android Lint warnings (`InlinedApi`, `ObsoleteSdkInt`, `OldTargetApi`, dependencies)** | `HandwritingView.kt:327,394`, `mipmap-anydpi-v26`, `app/build.gradle.kts:15`, `libs.versions.toml` | `MotionEvent.FLAG_CANCELED` requires API 33 (current `minSdk = 29`); `SDK_INT >= Q` check and `-v26` folder are redundant; AGP `8.5.2` warns on `compileSdk = 35`. | Gate `FLAG_CANCELED` check behind `Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU`, remove redundant `v26`/API 29 checks, and align AGP/library versions in a controlled upgrade PR. |

### P3 — Low

| # | Defect | Location | Impact & Details | Recommended Fix |
|---|---|---|---|---|
| 22 | **`PartialEraserEngine` `createdAt` z-order collision** | `PartialEraserEngine.kt:81` | Confirmed by test: split piece 2 receives `createdAt = stroke.createdAt + 1`, colliding with a neighboring stroke's timestamp and destabilizing render order. | Add an explicit `zIndex: Long` or fractional/monotonic sequence field instead of mutating `createdAt`. |
| 23 | **`StrokeEntity` inconsistent `equals`/`hashCode`** | `Entities.kt:51-69` | Confirmed by test: `equals` checks `createdAt` but omits bounds; `hashCode` omits `createdAt`, violating Java's `equals`/`hashCode` contract. | Include all persisted fields (including `createdAt` and bounds) in both `equals` and `hashCode`. |
| 24 | **Hardcoded `180 px` toolbar arrow scroll step** | `CompactTopToolbar.kt:136, 316` | Scrolls vastly different physical distances on 420 dpi vs 560 dpi displays (~1/4 icon width on QHD+). | Compute scroll step from `LocalDensity.current` (e.g., `108.dp.toPx()` = 3 icons). |
| 25 | **Custom color button lacks selected state & saved swatch preview** | `CompactTopToolbar.kt:469-486` | Palette toggle icon looks identical whether a custom color is active or not, and doesn't display the remembered `customColorArgb`. | Render `customColorArgb` swatch circle with checkmark when selected. |
| 26 | **Sub-48dp touch targets & missing `performClick` override** | `CompactTopToolbar.kt:162,395,444`, `HandwritingView.kt:292` | `28 dp` color circles, `36 dp` toolbar icons, and `~24 dp` expand arrow fall below Material 48 dp accessibility target; Lint warns `ClickableViewAccessibility` on `HandwritingView`. | Expand minimum interactive hit-slop/bounds where compact height permits, and override `performClick()` in `HandwritingView`. |
| 27 | **Latent portrait failure in `MainActivityTest.kt:24`** | `MainActivityTest.kt:24` | `tool_pin` is off-screen/clipped on portrait screens (`<= 412 dp`) without `performScrollTo()`. | Add `.performScrollTo()` before `.performClick()` on scrollable toolbar buttons in instrumentation tests. |
| 28 | **Float32 precision ceiling & orientation width clipping** | `Stroke.kt`, `HandwritingView.kt:504,510` | `Float32` maintains sub-pixel accuracy up to ~`16.7M px` (practically huge, but worth documenting); clamping `x` to `view.width` clips horizontal reach if rotating between portrait and landscape. | Document as known MVP limitation; consider `Double` origin-relative chunk coords if notebooks ever span millions of pixels, and avoid mutating strokes on rotation. |

---

## 10. Requirement-by-Requirement Verification Matrix

Allowed statuses: `PASS`, `FAIL`, `PARTIALLY IMPLEMENTED`, `NOT IMPLEMENTED`, `NOT TESTED`, `REQUIRES PHYSICAL DEVICE TESTING`.

| Requirement | Implementation Status | Test Method | Test Result | Evidence | Identified Issues | Recommended Improvements |
|---|---|---|---|---|---|---|
| Open directly into handwriting canvas (§2) | Implemented | Code Review + APK Badging | `NOT TESTED` | `MainActivity.kt` is sole launcher activity; no splash/onboarding | Startup race (Defect #2) | Fix race; verify cold launch on emulator/S24 Ultra |
| Immersive full-screen mode hiding status & nav bars (§2) | Implemented | Code Review | `NOT TESTED` | `MainActivity.kt:68-76`, `themes.xml:3-9` | Cutout overlap (Defect #8) | Add `displayCutoutPadding()`; verify transient swipe reveal |
| Full screen width, plain white canvas, no header/title/bottom bar/ads (§2) | Implemented | Code Review + Permissions | `NOT TESTED` | `MainActivity.kt:121-127`, `aapt2` (no `INTERNET`/ad SDKs) | — | Capture emulator & S24 Ultra screenshots |
| Compact top toolbar (40–48dp, pinned by default, icons, stationary) (§3) | Implemented | Code Review | `PARTIALLY IMPLEMENTED` | `CompactTopToolbar.kt:114-123` (`44 dp` + `12 dp` padding) | Cutout overlap (#8); `tool_pin` scrolled off-screen on portrait | Apply cutout padding; evaluate tightening button width/chevrons |
| All 11 toolbar controls + horizontal swipe + arrows (§3) | Implemented | Code Review | `PARTIALLY IMPLEMENTED` | `CompactTopToolbar.kt:129-320` | Hardcoded `180 px` arrow step (#24) | Convert scroll delta to `dp` |
| Pin/unpin collapses to expandable arrow; persists (§3) | Implemented | Code Review | `PARTIALLY IMPLEMENTED` | `CompactTopToolbar.kt:326-346`, `PreferencesRepository.kt:74-76` | Re-pin flicker / dead expr (#17); `MainActivityTest` scroll bug (#27) | Fix optimistic pin state & test scroll |
| Pencil colors (6 presets + custom picker, persisted) (§4) | Implemented | Code Review | `PARTIALLY IMPLEMENTED` | `ToolModels.kt:13-20`, `CompactTopToolbar.kt:412-542` | Custom swatch lacks active indicator (#25) | Show saved `customColorArgb` swatch + checkmark |
| Pencil thickness (5 presets + slider, persisted) (§4) | Implemented | Code Review + Unit Test | `FAIL` | `ToolModels.kt:22-28`; `QaDefectAndPersistenceAuditTest` | Raw `px` gives `0.060 mm` lines at 505 ppi (#13); DataStore write storm (#14) | Switch to `dp`/`mm`; save in `onValueChangeFinished` |
| Smooth continuous S Pen strokes, pressure, tilt, hover (§4) | Implemented | Unit Test + Hardware | `REQUIRES PHYSICAL DEVICE TESTING` | `StrokeRenderer.kt`, `StrokeGeometry.kt`, `HandwritingView.kt` | Active stroke snap (#11); `2.95×` point expansion | Incremental smoothing; front-buffered rendering |
| Evaluate Jetpack Ink API vs Native Canvas (§4) | Prose Only | Code Review | `PARTIALLY IMPLEMENTED` | `README.md:27-29` | No empirical benchmark comparison (#19) | Document side-by-side latency test if adopting Ink API |
| Separate S Pen vs finger vs palm; no finger drawing (§5) | Implemented | Code Review + Hardware | `FAIL` | `HandwritingView.kt:292-483` | Palm-before-stylus & multi-pointer bug (#1) | Rewrite pointer tracking by `pointerId` |
| Single-finger vertical scrolling + fling, no horiz scroll (§5) | Implemented | Code Review + Hardware | `REQUIRES PHYSICAL DEVICE TESTING` | `HandwritingView.kt:392-492` (`OverScroller` + `VelocityTracker`) | Stuck state if palm/stylus overlap (#1) | Fix Defect #1; verify 120 Hz fling on S24 Ultra |
| Robust palm rejection (§5) | Implemented | Code Review + Hardware | `FAIL` | `HandwritingView.kt:394-411` (`FLAG_CANCELED`, `touchMajor`, 220ms) | Broken palm-first case (#1); `FLAG_CANCELED` API 33 Lint (#21) | Fix multi-pointer tracking & API 33 guard |
| S Pen physical side-button temp eraser + restore (§6) | Implemented | Code Review + Hardware | `REQUIRES PHYSICAL DEVICE TESTING` | `HandwritingView.kt:266,321-365,651-655` | Missing `onGenericMotionEvent` & One UI fallback (#9) | Add `onGenericMotionEvent` + hardware test |
| Stroke eraser mode (Mode A) + undo/redo (§7) | Implemented | Unit Test + Hardware | `REQUIRES PHYSICAL DEVICE TESTING` | `HandwritingView.kt:590-597`, `HistoryManagerTest` | Rapid undo drops mutation (#5); sync bitmap rebuild (#7) | Fix mutation queue & bitmap cache |
| Partial eraser mode (Mode B, geometric split) + cursor (§7) | Implemented | Unit Test | `FAIL` | `PartialEraserEngine.kt:53-74`; `QaDefectAndPersistenceAuditTest` | Deletes 2-pt sparse strokes (#12); `createdAt` collision (#22); `allStrokes()` sort (#10) | Analytic circle-segment split; `getById()`; `zIndex` |
| Eraser thickness selector + Erase All confirm/undo/reset (§7) | Implemented | Unit Test + Code Review | `PARTIALLY IMPLEMENTED` | `CompactTopToolbar.kt:647-738`, `NotesViewModel.kt:292-320` | Raw `px` radius (`3.42 mm`) (#13); switches away from Pencil (#20); slider write storm (#14) | Use `dp`; keep active tool unchanged |
| Infinite vertical canvas (vector, auto-extend, viewport) (§8) | Implemented | Stress Benchmark | `PARTIALLY IMPLEMENTED` | `SpatialStrokeIndex.kt` (`28.7 µs` @ 50k); `TileBitmapCache.kt` | Eager DB load of all strokes (#3); sync 5.6 MiB bitmap alloc (#7) | Add lazy Room viewport paging & async/pooled tiles |
| Single continuous notebook, extensible schema (§9) | Implemented | Code Review | `PASS` | `notebookId` column in `Entities.kt`; no multi-note UI | `exportSchema = false` | Enable Room schema export for future migrations |
| Automatic async saving & offline restoration (§10) | Implemented | Unit Test + APK Perm | `FAIL` | `NotebookRepository.kt`, `aapt2` (no `INTERNET`) | Non-FIFO writes (#6); startup wipe (#2); >999 ID crash + silent errors (#4); mid-stroke `onPause` loss (#18) | Single sequential DB queue; merge on load; chunk deletes |
| Undo / Redo (>=100 ops, all op types) (§11) | Implemented | Unit Test | `PARTIALLY IMPLEMENTED` | `HistoryManager.kt` (150 cap); `QaDefectAndPersistenceAuditTest` | Rapid taps drop `pendingMutation` (#5) | Switch `pendingMutation` to buffered `Channel` |
| Performance & 120 Hz optimization (§12) | Implemented | Stress Benchmark | `PARTIALLY IMPLEMENTED` | `QaStressBenchmarkTest` (`O(visible)` index good; `2.95×` expansion) | Sync bitmap alloc/recycle (#7); full active-stroke redraw (#11); `allStrokes()` (#10); 56 MiB debug APK (#15) | Fix #7, #10, #11, #15; profile with S24 Ultra `gfxinfo` |
| Performance monitoring component (§14) | Not Implemented | Code Review | `NOT IMPLEMENTED` | No profiler/monitor class in `app/src/main/` | Missing component (#19) | Add optional debug-only frame/latency monitor |
| Excluded MVP features absent (§17) | Implemented | Code Review | `PASS` | No auth, cloud, OCR, PDF, audio, templates, dark mode, zoom, Air Actions, ads, or analytics | — | Maintain strict MVP scope |

---

## 11. Prioritised Improvement Recommendations (Pending Approval)

Before changing any application code, recommended execution order:

1. **Batch 1 — Correctness & Data Integrity (P0):**
   - Rewrite `HandwritingView` pointer state machine by `pointerId` + `ACTION_POINTER_DOWN`/`UP` (Defect #1).
   - Fix startup race by merging loaded strokes and deferring initial scroll clamp until laid out (Defect #2).
   - Replace eager `getAllStrokes()` with viewport-bounded Room queries + LRU chunk cache (Defect #3).
   - Chunk `deleteStrokesByIds` (`<= 900` IDs) and surface persistence errors via UI state (Defect #4).
2. **Batch 2 — Responsiveness, UX & S Pen Hardware (P1):**
   - Change `pendingMutation` to a buffered `Channel` (Defect #5) and serialize DB writes on a single FIFO coroutine/channel (Defect #6).
   - Eliminate UI-thread `Bitmap.createBitmap`/manual `recycle()` in `TileBitmapCache` (Defect #7) and replace `allStrokes()` with `getById()` (Defect #10).
   - Add `displayCutoutPadding()` to `CompactTopToolbar` for Galaxy S24 Ultra's punch-hole camera (Defect #8).
   - Add `onGenericMotionEvent` stylus button handling + optional diagnostic/fallback toggle (Defect #9).
   - Implement incremental wet-ink rendering (Defect #11) and analytic circle-segment splitting in `PartialEraserEngine` (Defect #12).
3. **Batch 3 — Polish, Sizing, APK Size & Quality (P2/P3):**
   - Convert pencil/eraser presets to `dp`/`mm` (Defect #13); move DataStore slider writes to `onValueChangeFinished` (Defect #14); stop eraser config popovers from overriding active Pencil tool (Defect #20).
   - Replace `material-icons-extended` with 14 vector drawables to shrink debug APK dramatically (Defect #15).
   - Guard `FLAG_CANCELED` with API 33 check, remove redundant SDK checks, fix `updateToolConfig` short-circuit, commit active stroke on `onPause()`, fix `StrokeEntity.equals/hashCode`, `createdAt` z-order, `dp` scroll step, custom color swatch, `MainActivityTest` `performScrollTo()`, and `performClick()` override.
4. **Batch 4 — Physical Device Validation:**
   - Execute Section 5.2 on your Samsung Galaxy S24 Ultra and capture `gfxinfo`, `meminfo`, screenshots, and Logcat before signing off on release readiness.

---

## 12. Known Limitations

- `exportSchema = false` on `NotesDatabase` (must be enabled with migration tests before changing schema).
- Raw `Float32` document coordinates degrade below sub-pixel precision beyond ~`16.7M px` vertical height.
- No horizontal canvas expansion when rotating between portrait and landscape (`x` clamped to current `width`).
- S Pen physical side-button delivery (`BUTTON_STYLUS_PRIMARY`/`SECONDARY`) varies across Samsung One UI firmware/Air Command settings and **cannot** be validated without physical hardware.
- Remote Linux audit environment lacks macOS Android Studio GUI, KVM/emulator, and ADB connection to your Galaxy S24 Ultra.

---

*Audit verified clean with zero mutations to application source, manifest, resources, or Gradle configuration relative to tag `qa-baseline-pre-audit` (`dd89c25`).*
