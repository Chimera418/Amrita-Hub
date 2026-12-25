<div align="center">

<img src="docs/media/hero-banner.png" alt="Amrita Hub — Attendance, Marks, AUMS Bengaluru CGPA & Feedback in Glass UI" width="100%" />

<br />

# Amrita Hub

**The fast, lightweight, all-in-one Android companion for Amrita students — Attendance & Bunk Calculator, Marks Aggregator, and Feedback Automater in a ~2 MB native Kotlin app.**

[![Latest Release](https://img.shields.io/github/v/release/Chimera418/Amrita-Hub?style=for-the-badge&color=39C5C8&labelColor=A90050)](https://github.com/Chimera418/Amrita-Hub/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-39C5C8?style=for-the-badge&logo=android&logoColor=white&labelColor=131C23)](https://github.com/Chimera418/Amrita-Hub/releases/latest)
[![APK Size](https://img.shields.io/badge/APK%20Size-~2.0%20MB-A90050?style=for-the-badge&labelColor=131C23)](https://github.com/Chimera418/Amrita-Hub/releases/latest)
[![Kotlin + Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20%2B%20M3-39C5C8?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=131C23)](#tech-stack--architecture)

<br />

### [**Download Latest Signed APK (v1.5.1)**](https://github.com/Chimera418/Amrita-Hub/releases/latest)

</div>

---

## Features

### 1. Attendance & Bunk Calculator
- **All-Semesters-At-Once Parallel Sync**: Sign in once via Microsoft SSO + MFA and Amrita Hub fetches **every available semester in parallel** right inside the authenticated session.
- **Instant Offline Semester Switching**: Switch between semesters with **0 ms latency** from local cache — no reopening the web portal every time you change semesters.
- **Smart Bunk / Attend Counter**: Instantly see how many classes you can safely bunk (`Go Bunk`) or need to attend (`Attend`) per subject.
- **Interactive What-If Simulator**: Expand any course card to simulate `+1 Attend` / `+1 Bunk` and watch your projected percentage and status update live.
- **Flexible Rules & Filters**:
  - Adjustable target threshold (`50%`–`99%`, default `75%`).
  - Optional **Medical Leave (ML)** toggle to count approved ML toward attendance.
  - One-tap filter chips: **All**, **Safe**, **Borderline**, and **Shortage**.

### 2. Marks Aggregator
- **Course-Grouped Breakdown**: Automatically groups raw MyAmrita assessment rows by course with aggregated percentages and color-coded performance tiers (`≥90%`, `75–89%`, `60–74%`, `<60%`).
- **Auto Midsem Scaling**: Automatically scales Midsem exams (`/50` → `/20`) for non-ADM courses.
- **Custom *"Count Out Of"* Weights**: Tap any course to customize per-assessment max marks, reset a single course, or reset all overrides anytime.
- **All-Semester Caching**: Instant offline switching across past and current terms, with graceful empty-term handling when marks aren't published yet.

### 3. Feedback Automater
- **100% On-Device Automation**: Automates **TLP**, **Course**, **Course + TLP**, and **AmritaVidya** feedbacks directly on your phone.
- **Dedicated Contextual Bottom Bar**: Clean **Single**, **Queue** (with live queued-item badge), and **Logs** (with live running indicator) tabs shown only when you're in Feedback Automater.
- **Multi-Student Queue & Batch Mode**: Run MyAmrita queues or fast `OkHttp` + `Jsoup` AmritaVidya batches with isolated in-memory cookie jars per student.
- **Background Foreground Service**: Keeps running reliably with `AutomationService`, wake lock, and live status-bar progress notifications.

### 4. Miku 01 × Amrita Theme & Customization
- **Miku 01 × Amrita (Default)**: Built around `#39C5C8` Miku Teal and `#A90050` Amrita Magenta with full Material 3 Light & Dark support, gradient drawer banner, glowing summary card borders, and custom adaptive/monochrome/notification icons.
- **Classic Amrita Crimson**: Switch live anytime in **☰ → Settings & About** with instant theme updates and zero restart.
- **Hamburger Drawer Navigation**: Clean Material 3 navigation drawer for **Attendance**, **Marks**, **Feedback Automater**, and **Settings & About**, keeping content screens spacious and uncluttered.
- **Full State Persistence**: Remembers your last open tab, selected attendance & marks semesters, filter chips, expanded courses, theme, and cached data even after closing and reopening the app.

---

## Privacy & Security

- **100% On-Device**: Connects directly to `students.amrita.edu` and `login.microsoftonline.com` from your phone — there is **no intermediate backend server**.
- **Zero Password Storage**: Microsoft SSO + MFA runs directly in the hardened in-app browser; passwords and OTPs are never saved to disk.
- **One-Tap Sign Out**: Clear all WebView cookies and cached portal data anytime from **☰ → Settings & About → Sign Out & Clear Cached Data**.

---

## Installation (Android)

1. Go to the [**Releases page**](https://github.com/Chimera418/Amrita-Hub/releases/latest) and download **`Amrita-Hub-v1.5.1.apk`** (~2.7 MB, universal APK for all Android 8.0+ devices).
2. Open the downloaded `.apk` on your phone (if prompted, allow **Install unknown apps** for your browser/file manager).
3. Launch **Amrita Hub**, tap **Fetch Attendance** or **Sign In**, complete Microsoft SSO + MFA once, and the app will automatically capture your attendance & marks across all semesters and return to the dashboard.

---

## Tech Stack & Architecture

| Layer | Technology |
| :--- | :--- |
| **Language & UI** | Kotlin, Jetpack Compose, Material 3 (`NavigationDrawer`, contextual `NavigationBar`) |
| **Portal Sync Engine** | Android `WebView` + `androidx.webkit` (`X-Requested-With` disabled, Chrome-compatible UA) + dual-delivery JS bridge (`@JavascriptInterface` + `evaluateJavascript` polling) + parallel `fetch()` / `DOMParser` all-semester scraper |
| **AmritaVidya Engine** | `OkHttp 4` + `Jsoup` with isolated per-student cookie jars |
| **Background Work** | Kotlin Coroutines (`Dispatchers.IO` / `Dispatchers.Default`) + Android Foreground Service (`AutomationService`) |
| **Optimization** | R8 full-mode minification, resource shrinking, ART startup profiles (~2.0 MB universal release APK) |

---

## Building from Source

### Prerequisites
- **Android Studio** (Ladybug or newer) with **JDK 17** and **Android SDK 35+**
- **Gradle 9.3.1+**

### Build Commands
```bash
# Debug APK
gradle assembleDebug

# Signed Release APK (requires keystore config in local.properties)
gradle assembleRelease
```

### Optional `local.properties` Configuration (Git-Ignored)
Create `local.properties` in the project root (automatically ignored by `.gitignore`):

```properties
# Android SDK path (auto-generated by Android Studio)
sdk.dir=/path/to/Android/Sdk

# Optional: Release signing keystore for `gradle assembleRelease`
RELEASE_STORE_FILE=release-keystore.jks
RELEASE_STORE_PASSWORD=your_store_password
RELEASE_KEY_ALIAS=your_key_alias
RELEASE_KEY_PASSWORD=your_key_password

# Optional: Discord webhook for anonymous usage telemetry
DISCORD_WEBHOOK_URL=
```

---

## Credits & Acknowledgements

- **Author:** [Chimera418](https://github.com/Chimera418) — Built for **Amrita Vishwa Vidyapeetham, Bengaluru**.
- **Website:** [chimera-realm.foo](https://chimera-realm.foo)
- **Open-Source Libraries:** Jetpack Compose, Material 3, AndroidX WebKit, OkHttp, and Jsoup.

---

## Disclaimer

Amrita Hub is an **unofficial, student-built companion tool** and is not affiliated with or endorsed by Amrita Vishwa Vidyapeetham. All portal data is fetched locally on the user's own device using their own authenticated session.
