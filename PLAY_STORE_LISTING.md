# Google Play Store Publishing Guide — Quick Notebook

This guide contains ready-to-paste metadata, policy declarations, and step-by-step instructions to publish **Quick Notebook** (`com.awanish.notebook`) on Google Play Console as a **Free download with a 30-day free trial**, followed by a **£1.00 one-time lifetime unlock** (`quick_notebook_lifetime_unlock`).

---

## 1. Release Build Artifact

Build the signed Android App Bundle (`.aab`) locally:
```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./gradlew bundleRelease
```
Output bundle to upload to Play Console:
- `app/build/outputs/bundle/release/app-release.aab`

> **CRITICAL — Back Up Your Upload Keystore:**  
> Your upload keystore is stored outside Git at `~/.android/keystores/quick-notebook-upload.jks` (with credentials in gitignored `keystore.properties`). Back up both files in an encrypted password manager or secure offline backup. Never commit them to Git.

---

## 2. Store Listing Copy (Ready to Paste)

- **App name (max 30 chars):**
  ```
  Quick Notebook
  ```
- **Short description (max 80 chars):**
  ```
  Instant, offline full-screen handwriting notebook optimised for stylus & S Pen.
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
  • 30-Day Free Trial, Then £1 One-Time Unlock — Try every feature free for 30 days with no card required. Unlock unlimited writing forever for a single £1.00 in-app purchase (no subscriptions, no ads). Existing notes always remain readable.
  • Private & Offline-First — No accounts, no ads, and no telemetry. Your notes stay exclusively on your device.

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

1. **Developer Account & Merchant Profile:**
   - Sign in to [Google Play Console](https://play.google.com/console) ($25 one-time registration).
   - Complete identity verification and configure your **UK Google Payments Merchant Profile** (bank account + tax info) under **Setup → Payments profile**.
2. **Create App:**
   - Click **Create app** → App name: `Quick Notebook`, Default language: `English (United Kingdom)`, App type: `App`, Free or paid: **`Free`** *(required for a 30-day free trial + £1.00 in-app unlock)*.
3. **Create the £1.00 One-Time In-App Product (CRITICAL — Exact Product ID):**
   - First upload `app-release.aab` to **Testing → Closed testing** (so Play Console detects the Billing Library).
   - Then go to **Monetise → Products → In-app products → Create product**:
     - **Product ID:** `quick_notebook_lifetime_unlock` *(must match `PlayBillingManager.PRODUCT_ID_LIFETIME_UNLOCK` verbatim)*
     - **Name:** `Quick Notebook — Lifetime Unlock`
     - **Description:** `Unlock unlimited handwriting and notebooks forever after your 30-day free trial. One-time purchase.`
     - **Price:** Set **`1.00` GBP** → click **Save** → click **Activate**.
4. **App Content Declarations (Policy → App content):**
   - **Privacy Policy:** Paste `https://github.com/mrkumarawanish88/SamsungNotes/blob/main/PRIVACY_POLICY.md`.
   - **Ads:** `No, my app does not contain ads`.
   - **App access:** `All functionality is available without special access`.
   - **Content rating (IARC):** Complete questionnaire (No violence, no social/UGC sharing, no location → PEGI 3 / Everyone).
   - **Target audience:** 13+ (or 18+ to keep compliance simple if you don't specifically target young children).
   - **Data safety:** `Does your app collect or share any of the required user data types?` → **`No`** (note that Google Play processes the optional in-app purchase directly; Quick Notebook itself does not collect/transmit user data).
   - **Government apps / Financial features / Health:** `No` for each.
5. **Enable Play App Signing, Test Billing & Release:**
   - Add your Gmail address under **Setup → License testing** so you can test the £1.00 Google Play checkout with test cards for free before going live.
   - For personal developer accounts, complete **Testing → Closed testing** (**12+ opted-in testers for 14 continuous days**) before applying for Production access.
   - Accept **Google Play App Signing** (your local `.jks` acts as your Upload Key).
   - Upload `app/build/outputs/bundle/release/app-release.aab`, enter release notes (`Initial release 1.0.0 — 30-day free trial + £1 lifetime unlock`), save, and submit for review!

---

## 4. Free Forever for Owner, Family & Testers (Google Play Promo Codes)

Google Play provides up to **500 free promo codes per quarter** for one-time in-app products:

1. In Play Console, open **Monetise → Promo codes → Create promo code**.
2. Choose **`quick_notebook_lifetime_unlock`** as the in-app product and generate codes.
3. On your device, either:
   - Tap **Unlock Forever — £1.00** in Quick Notebook → tap the payment method → **Redeem code**, or
   - Open **Google Play Store → Profile → Payments & subscriptions → Redeem code**, then tap **Restore Purchase** in Quick Notebook.
4. Your Google Account receives a permanent **£0.00 lifetime unlock** that syncs across devices and survives reinstalls automatically.
