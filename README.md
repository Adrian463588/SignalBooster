<p align="center">
  <img src="assets/banner.jpg" alt="SignalBooster Banner" width="100%" />
</p>

<h1 align="center">SignalBooster</h1>

<p align="center">
  <strong>Android connectivity diagnostics, real-world quality testing, and local privacy checks</strong>
</p>

<p align="center">
  <a href="https://developer.android.com/about/versions/12"><img src="https://img.shields.io/badge/Android-12%2B%20(API%2031)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 12+" /></a>
  <a href="https://kotlinlang.org/"><img src="https://img.shields.io/badge/Kotlin-1.9.20-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 1.9.20" /></a>
  <a href="https://developer.android.com/jetpack/compose"><img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3" /></a>
  <a href="https://shizuku.rikka.app/"><img src="https://img.shields.io/badge/Shizuku-13.1.5-FF9800?style=flat-square" alt="Shizuku 13.1.5" /></a>
  <a href=".github/workflows/devsecops-ci.yml"><img src="https://github.com/Adrian463588/SignalBooster/actions/workflows/devsecops-ci.yml/badge.svg" alt="DevSecOps CI Pipeline" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" alt="MIT License" /></a>
</p>

---

Signal bars on a phone only measure signal strength from the nearest tower or router. They do not tell you whether apps can load pages, handle video calls, or hold a steady route in a crowded venue.

**SignalBooster** tests real Wi-Fi, LTE, and 5G performance with small bounded checks, logs your recent test runs in Diagnostics, and tracks unusual radio changes locally on your phone.

> [!NOTE]
> SignalBooster is strictly a diagnostic and local privacy aid. It **cannot** boost tower transmit power physically, create coverage where none exists, or jam nearby radios. See [SECURITY.md](SECURITY.md) for the full safety contract.

---

## What It Does

- **Real Connection Quality (QoE Score):** Runs lightweight DNS, TCP, HTTP `204`, gateway, and byte-capped throughput tests (`speed.cloudflare.com/__down`) to measure latency, jitter, packet loss, and loaded bufferbloat.
- **Session Probe History:** Keeps the latest 10 completed tests inside Diagnostics (with latency, jitter, loss, quality rating, and timestamp) and clears everything when you tap **Clear Probe History**.
- **Foreground Connection Stabilizer:** Runs an optional, notification-backed foreground service that checks active connectivity with adaptive intervals and stops cleanly on demand.
- **Live Radio & Wi-Fi Diagnostics:** Reads active LTE/5G signal metrics (`RSRP`, `RSRQ`, `RSSNR`) via `TelephonyCallback` and Wi-Fi link info via `ConnectivityManager.NetworkCallback` (`FLAG_INCLUDE_LOCATION_INFO`). Missing values stay blank (`"—"`) or show `Permission Required` instead of guessing.
- **Crowd Mode Recovery Advice:** Pairs poor measured latency with strong tower bars to detect crowded cells, then guides you to Android Wi-Fi/operator settings or supported LTE/5G mode actions.
- **Local Privacy & Interference Checks:** Scores abrupt drops, cross-radio contrast, and rolling baseline shifts entirely on-device with plain-language evidence and a clear non-certainty disclosure.
- **Speaker-Only Acoustic Masking:** Generates capped audio-output noise or tonal masking patterns from your speaker as an optional privacy aid. Version 1 never requests `RECORD_AUDIO` and cannot capture or lock microphones.
- **Capability & Shizuku Inspector:** Separately checks Shizuku package install, live binder state (`pingBinder()`), granted permission, Sui/Root availability, and chipset family, requiring a confirmation dialog before any allowlisted action runs.
- **One-Tap Local Data Wipe:** Deleting local data in Settings clears saved probe preferences and resets in-memory RF baselines back to neutral.

---

## Safety & Privacy Boundaries

| What SignalBooster Does | What SignalBooster Never Does |
| :--- | :--- |
| Tests connectivity via disclosed, allowlisted endpoints and user-set byte budgets | Never injects packets, deauthenticates devices, or disrupts RF frequencies |
| Keeps signal baselines, QoE scores, and audio generation strictly on-device | Never uploads precise location, BSSIDs, cell IDs, raw audio, or third-party MACs |
| Uses capped speaker playback (`AudioTrack`) with a persistent stop control | Never requests microphone access (`RECORD_AUDIO`) or runs hidden playback |
| Limits Shizuku/Root helpers to typed AIDL or fixed allowlisted commands | Never accepts shell strings from the UI or claims unsupported chipset locks worked |

---

## Screenshots

| Dashboard & QoE Probe | Radio Diagnostics | Crowd Mode Recovery |
| :---: | :---: | :---: |
| <img src="screenshots/01_dashboard_live_probe.png" alt="Dashboard and QoE Probe" width="250" /> | <img src="screenshots/02_diagnostics_telemetry.png" alt="Diagnostics Telemetry" width="250" /> | <img src="screenshots/03_crowd_mode.png" alt="Crowd Mode" width="250" /> |

| Defensive Privacy Posture | Acoustic Masking Output | Capability & Shizuku Inspector | Probe Settings |
| :---: | :---: | :---: | :---: |
| <img src="screenshots/04_privacy.png" alt="Privacy Posture" width="210" /> | <img src="screenshots/03_acoustic_masking_visualizer.png" alt="Acoustic Masking" width="210" /> | <img src="screenshots/05_capabilities_inspector.png" alt="Capabilities Inspector" width="210" /> | <img src="screenshots/05_settings.png" alt="Settings" width="210" /> |

---

## How Permissions & Capability Tiers Work

1. **Standard Android Tier (Default):** Runs on Android 12+ (`API 31+`) using public `ConnectivityManager`, `WifiManager`/`WifiInfo`, `TelephonyManager`, Android Settings hand-offs, and visible foreground services. No root or Shizuku needed.
2. **Optional Shizuku / Sui / Root Tier:** Uses `dev.rikka.shizuku` (`13.1.5`) via a typed Binder service (`ISignalPrivilegeService`) or allowlisted `su` commands for supported actions such as refreshing data/Wi-Fi or setting allowed network types (`ALLOWED_NETWORK_TYPES_REASON_USER` on API 33+). Unsupported OEM band locks fail closed cleanly.

---

## Quick Start (Build from Source)

### Requirements

- **JDK 17**
- **Android SDK** (`compileSdk 34`, `minSdk 31`)
- **Android Studio** or the Gradle wrapper in this repository

### Build Commands

```bash
# Clone the repository
git clone https://github.com/Adrian463588/SignalBooster.git
cd SignalBooster

# Enable the local safety pre-commit hook (recommended)
git config core.hooksPath .githooks

# Build the debug APK
./gradlew assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat assembleDebug
```

Output APK path: `app/build/outputs/apk/debug/app-debug.apk`.

---

## Verification & Testing

Run the local checks enforced by [DevSecOps CI Pipeline](.github/workflows/devsecops-ci.yml):

```bash
# Run JVM unit tests (QoE, classifier, ViewModels, probes, privilege gateway)
./gradlew testDebugUnitTest

# Run Android Lint checks
./gradlew lintDebug

# Compile the debug APK
./gradlew assembleDebug
```

With an Android 12+ device or emulator attached over ADB, run on-device instrumentation and Compose UI state checks (`ManifestSafetyInstrumentedTest`, `AndroidNetworkMonitorInstrumentedTest`, `ComposeScreenStateInstrumentedTest`, `SettingsIntentFactoryInstrumentedTest`):

```bash
./gradlew connectedDebugAndroidTest
```

---

## Project Layout

```text
.
├── .github/workflows/           # DevSecOps CI security, lint, unit test, and APK workflow
├── .githooks/                   # Pre-commit hook blocking secret or doc leaks
├── app/src/main/
│   ├── aidl/com/signalbooster/app/privilege/   # Typed Shizuku Binder AIDL contract
│   ├── java/com/signalbooster/app/
│   │   ├── ui/theme/            # Material 3 color tokens and typography
│   │   ├── presentation/        # Compose screens, stateless contents, ViewModels, navigation
│   │   ├── domain/              # Pure-Kotlin models, probe allowlist, and contracts
│   │   ├── data/                # DataStore settings repository
│   │   ├── platform/            # Connectivity, Wi-Fi, Telephony, probe, and FGS adapters
│   │   ├── privacy/             # Interference classifier and speaker acoustic masking
│   │   ├── privilege/           # Shizuku/Root gateway, UserService, and radio controller
│   │   └── di/                  # Dagger Hilt bindings
│   └── res/                     # Adaptive icons, strings, and XML backup/data rules
├── app/src/test/                # JVM unit tests
├── app/src/androidTest/         # On-device manifest, network callback, intent, and Compose UI tests
├── assets/banner.jpg            # Pastel repository banner
├── screenshots/                 # App screen captures
├── LICENSE                      # MIT License
└── SECURITY.md                  # Safety contract and vulnerability reporting
```

---

## Author & License

- **Author:** [Adrian Syah Abidin](https://github.com/Adrian463588)
- **License:** [MIT License](LICENSE)
