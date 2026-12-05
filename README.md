<p align="center">
  <img src="assets/banner.jpg" alt="SignalBooster Banner" width="100%" />
</p>

<h1 align="center">SignalBooster</h1>

<p align="center">
  <strong>Android network diagnostics, real-world quality testing, and local privacy checks</strong>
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

Signal bars on a phone only measure signal strength from the nearest tower or router. They do not tell you if a connection can actually load a page, stay stable in a crowded venue, or behave as expected.

**SignalBooster** checks whether your Wi-Fi, LTE, or 5G connection actually works, compares connection quality using small HTTP probes, and monitors unusual connection behavior locally on your device.

> [!NOTE]
> SignalBooster is strictly a diagnostic and local privacy aid. It **cannot** boost cellular tower signal physically, invent coverage where none exists, or disrupt nearby radios. See [SECURITY.md](SECURITY.md) for the full safety contract.

---

## What It Does

- **Real Connection Quality (QoE Score):** Sends lightweight HTTP `204` checks (`https://www.cloudflare.com/generate_204` by default, configurable in Settings) to measure actual round-trip latency, jitter, and packet loss.
- **Foreground Connection Stabilizer:** Runs an optional user-visible foreground service that checks connection responsiveness and detects stalls before downloads or calls fail silently.
- **Radio & Wi-Fi Diagnostics:** Displays live link details from Android's `ConnectivityManager`, `WifiManager`, and `TelephonyManager` — including LTE/5G band info, RSRP/RSRQ/RSSNR metrics, link speed, and Wi-Fi security type — while showing `Unavailable` or `Permission Required` whenever data is missing instead of guessing values.
- **Crowd Mode Recovery Advice:** Detects congested networks by pairing poor latency with strong signal bars, then recommends safe actions (such as switching Wi-Fi/mobile settings or switching LTE/5G mode when permitted).
- **Local Privacy & Interference Posture:** Evaluates sudden signal drops, disconnect bursts, and baseline deviations locally on-device using explicit evidence flags rather than black-box alerts.
- **Speaker-Only Acoustic Masking:** Plays adjustable noise or tonal patterns out of your device speaker as an optional local audio mask. Uses audio output only — `RECORD_AUDIO` is not requested in the app.
- **Capability & Shizuku Inspector:** Separately checks package visibility, running Shizuku binder state (`pingBinder()`), granted permission, Sui/Root availability, and SoC family, only enabling allowlisted actions with an explicit confirmation prompt.

---

## Ethical & Safety Commitments

| What SignalBooster Does | What SignalBooster Never Does |
| :--- | :--- |
| Measures real latency, jitter, and packet loss via allowlisted HTTP 204 probes | Never injects packets, deauthenticates clients, or interferes with RF spectrum |
| Keeps all telemetry, baselines, and audio generation strictly on-device | Never uploads location, BSSIDs, cell IDs, raw audio, or third-party MACs |
| Uses Android output audio (`AudioTrack`) with capped volume and clear UI controls | Never requests microphone access (`RECORD_AUDIO`) or locks other apps' mics |
| Restricts elevated Shizuku/Root helpers to fixed, typed, user-confirmed actions | Never accepts arbitrary shell commands from the UI or fakes failed modem changes |

---

## Screenshots

| Dashboard & QoE Probe | Radio Diagnostics | Crowd Mode Recovery |
| :---: | :---: | :---: |
| <img src="screenshots/01_dashboard_live_probe.png" alt="Dashboard and QoE Probe" width="250" /> | <img src="screenshots/02_diagnostics_telemetry.png" alt="Diagnostics Telemetry" width="250" /> | <img src="screenshots/03_crowd_mode.png" alt="Crowd Mode" width="250" /> |

| Defensive Privacy Posture | Acoustic Masking Output | Capability & Shizuku Inspector | Probe Settings |
| :---: | :---: | :---: | :---: |
| <img src="screenshots/04_privacy.png" alt="Privacy Posture" width="210" /> | <img src="screenshots/03_acoustic_masking_visualizer.png" alt="Acoustic Masking" width="210" /> | <img src="screenshots/05_capabilities_inspector.png" alt="Capabilities Inspector" width="210" /> | <img src="screenshots/05_settings.png" alt="Settings" width="210" /> |

---

## Capability Tiers

SignalBooster adapts cleanly to what your phone and permissions allow:

1. **Standard Android Tier (Default):** Works out of the box on Android 12+ (`API 31+`) using public `ConnectivityManager`, `WifiManager`, `TelephonyManager`, Settings hand-offs, and local foreground services.
2. **Optional Shizuku / Sui / Root Tier:** Uses `dev.rikka.shizuku` (`13.1.5`) with a typed AIDL user service (`ISignalPrivilegeService`) or allowlisted root invocations (`su`) for supported actions such as setting allowed cellular network types (`ALLOWED_NETWORK_TYPES_REASON_USER`) or resetting data/Wi-Fi state after confirmation. Any unsupported chipset action fails closed and tells you why.

---

## Quick Start (Build from Source)

### Prerequisites

- **JDK 17**
- **Android SDK** (`compileSdk 34`, `minSdk 31`)
- **Android Studio** (or Gradle CLI wrapper included in this repository)

### Build Commands

```bash
# Clone the repository
git clone https://github.com/Adrian463588/SignalBooster.git
cd SignalBooster

# Enable the repository pre-commit safety hook (recommended for contributors)
git config core.hooksPath .githooks

# Build the debug APK
./gradlew assembleDebug
```

On Windows PowerShell:

```powershell
.\gradlew.bat assembleDebug
```

The generated APK will be written to `app/build/outputs/apk/debug/app-debug.apk`.

---

## Verification & Testing

Run the local quality gates used by [DevSecOps CI Pipeline](.github/workflows/devsecops-ci.yml):

```bash
# Run JVM unit tests
./gradlew testDebugUnitTest

# Run Android Lint checks
./gradlew lintDebug

# Compile the debug APK
./gradlew assembleDebug
```

When a physical Android device or emulator (`API 31+`) is connected over ADB, run instrumentation checks with:

```bash
./gradlew connectedDebugAndroidTest
```

---

## Project Layout

```text
.
├── .github/workflows/           # DevSecOps CI security checks, unit tests, lint, and build
├── .githooks/                   # Local pre-commit safety hook (secret and boundary checks)
├── app/src/main/
│   ├── aidl/com/signalbooster/app/privilege/   # Typed Shizuku Binder AIDL contract
│   ├── java/com/signalbooster/app/
│   │   ├── ui/theme/            # Material 3 color palette and typography tokens
│   │   ├── presentation/        # Compose screens, ViewModels, UI states, and navigation
│   │   ├── domain/              # Pure-Kotlin models, probe allowlist, and contracts
│   │   ├── data/                # DataStore settings repository
│   │   ├── platform/            # Connectivity, Wi-Fi, Telephony, probe, and FGS adapters
│   │   ├── privacy/             # Interference classifier and speaker acoustic masking
│   │   ├── privilege/           # Shizuku/Root gateway, UserService, and radio controller
│   │   └── di/                  # Dagger Hilt bindings
│   └── res/                     # Adaptive icons, strings, and XML backup/data rules
├── app/src/test/                # JVM unit tests (QoE, classifier, ViewModels, privilege)
├── assets/banner.jpg            # Repository header banner
├── screenshots/                 # App UI captures
├── LICENSE                      # MIT License
└── SECURITY.md                  # Security policy and reporting instructions
```

---

## Author & License

- **Author:** [Adrian Syah Abidin](https://github.com/Adrian463588)
- **License:** [MIT License](LICENSE)
