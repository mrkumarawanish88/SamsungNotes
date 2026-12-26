# Google Play Store Publishing Guide — Quick Notebook

This guide contains ready-to-paste metadata, policy declarations, and step-by-step instructions to publish **Quick Notebook** (`com.awanish.notebook`) on Google Play Console as a **100% Free, Non-Trader, Offline-Only** app (no payments, no ads, no merchant profile, and no public home address disclosure).

---

## 1. Release Build Artifact

Build the signed Android App Bundle (`.aab`) locally:
```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./gradlew bundleRelease
```
Output bundle to upload to Play Console:
- `app/build/outputs/bundle/release/app-release.aab`

> **Upload Keystore Backup:**  
> Your local upload keystore lives outside Git at `~/.android/keystores/quick-notebook-upload.jks` (with credentials in gitignored `keystore.properties`). Keep your encrypted backup safe in Google Drive + Google Password Manager.

---

## 2. Store Listing Copy (Ready to Paste)

- **App name (max 30 chars):**
  ```
  Quick Notebook
  ```
- **Short description (max 80 chars):**
  ```
  Instant, free offline full-screen handwriting notebook for stylus & S Pen.
  ```
- **Full description (max 4000 chars):**
  ```
  Quick Notebook opens straight into a clean, full-screen white canvas so you can start writing immediately with zero clutter, zero accounts, and zero ads.

  Designed for stylus and S Pen devices, Quick Notebook pairs a low-latency native handwriting engine with a compact single-row toolbar that stays out of your way.

  KEY FEATURES
  • Instant Full-Screen Canvas — Launches directly into your last open notebook in immersive mode for maximum writing space.
  • Low-Latency Stylus Engine — Unbuffered stylus input, pressure and tilt sensitivity, and smooth vector strokes.
  • Reliable Palm Rejection — Rest your hand naturally on the screen while writing; single-finger vertical scrolling and fling never leave stray ink.
  • Stylus Side-Button Eraser — Hold your stylus side button to temporarily erase (supports both Stroke Eraser and geometric Partial Eraser) and release to keep writing.
  • Streamlined 8-Icon Toolbar — Notebooks, Pencil (with non-blocking inline colour strip + custom HSV picker), Eraser (with quick full-reset), Undo/Redo (150 steps), Pen thickness, unified Eraser settings, and Pin/Unpin collapse.
  • Multiple Notebooks — Create, rename, switch, and delete notebooks with automatic local saving and infinite vertical scrolling.
  • 100% Free, Offline & Private — No internet permission, no sign-in, no ads, no in-app purchases, and no telemetry. Your notes stay exclusively on your device.

  Note: Quick Notebook is an independent app and is not affiliated with Samsung Electronics.
  ```
- **Category:** Productivity
- **Tags:** Notes, Handwriting, Stylus, Productivity, Offline
- **Privacy Policy URL:**
  ```
  https://github.com/mrkumarawanish88/SamsungNotes/blob/main/PRIVACY_POLICY.md
  ```
- **Store Graphics (`play_store_assets/`):**
  - App icon (`512×512` PNG): `play_store_assets/icon_512.png`
  - Feature graphic (`1024×500` PNG): `play_store_assets/feature_graphic_1024x500.png`
  - Phone screenshots: `play_store_assets/screenshot_*.png`

---

## 3. Google Play Console Checklist (Step-by-Step)

1. **Developer Account (Non-Trader Personal Account):**
   - Sign in to [Google Play Console](https://play.google.com/console) ($25 one-time registration) and complete identity verification.
   - **No Payments / Merchant Profile required** (since the app is 100% free with no ads or in-app purchases).
   - Under EU DSA status, declare **Non-trader** (personal non-commercial app — your home address and phone number are not published publicly).
2. **Create App:**
   - Click **Create app** → App name: `Quick Notebook`, Default language: `English (United Kingdom)`, App type: `App`, Free or paid: **`Free`**.
3. **App Content Declarations (Policy → App content):**
   - **Privacy Policy:** Paste `https://github.com/mrkumarawanish88/SamsungNotes/blob/main/PRIVACY_POLICY.md`.
   - **Ads:** `No, my app does not contain ads`.
   - **App access:** `All functionality is available without special access`.
   - **Content rating (IARC):** Complete questionnaire (No violence, no social/UGC sharing, no location, no purchases → PEGI 3 / Everyone).
   - **Target audience:** 13+ (or 18+ to keep compliance simple).
   - **Data safety:** `Does your app collect or share any of the required user data types?` → **`No`**.
   - **Government apps / Financial features / Health:** `No` for each.
4. **Enable Play App Signing & Upload `.aab`:**
   - Go to **Testing → Closed testing** (required for personal developer accounts: **12+ opted-in testers for 14 continuous days** before applying for Production access).
   - Accept **Google Play App Signing** (your local `.jks` acts as your Upload Key).
   - Upload `app/build/outputs/bundle/release/app-release.aab`, enter release notes (`Initial release 1.0.0`), save, and submit for review!
