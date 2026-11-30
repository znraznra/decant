<div align="center">

# Decant!

**A minimalist, 100% offline color-sorting water puzzle game for Android.**

[![Platform](https://img.shields.io/badge/Platform-Android%20(API%2024%2B)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/znraznra/decant)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://github.com/znraznra/decant)
[![RAM Budget](https://img.shields.io/badge/RAM%20Footprint-%3C%20512MB%20Devices-0EA5E9?style=flat-square)](#low-memory-architecture)
[![Offline](https://img.shields.io/badge/Network-100%25%20Offline-22C55E?style=flat-square)](#privacy--zero-permissions)
[![License: MIT](https://img.shields.io/badge/License-MIT-F59E0B?style=flat-square)](LICENSE)

</div>

---

## Official Download Notice

> **Important:** **GitHub Releases** (`https://github.com/znraznra/decant/releases`) is the **sole official download source** for **Decant!**.
> There is **no other official place** (no third-party APK mirrors, app stores, or external sites) authorized to distribute **Decant!**. Always verify releases come directly from `znraznra/decant`.

---

## About

**Decant!** is a tactile, distraction-free Water Sort logic puzzle built by **znraznra**. Pour matching liquid layers cleanly between glass tubes until every color is sorted into its own full 4-unit vessel.

Engineered from the ground up with a fast bounded Best-First Search (BFS) solvability verifier and procedural PCM audio, **Decant!** loads instantaneously and runs smoothly even on **512 MB RAM** Android devices—with **zero ads, zero analytics, zero accounts, and zero permissions required to play**.

---

## Features

- **Solver-Verified Deterministic Puzzles:** Every level is validated by a bounded Best-First Search solver using canonical tube hashing, guaranteeing solvability and non-trivial starting boards.
- **Five Progressive Tiers:**
  - **Warmup (Levels 1–3):** 3–4 colors with 2 empty tubes for quick onboarding.
  - **Classic (Levels 4–15):** 5–6 colors scaling smoothly in mix complexity.
  - **Trickster (Levels 16–39):** 7–9 colors requiring tighter empty-tube management.
  - **Master (Levels 40–89):** 10–11 colors with multi-step chain sorting (plus periodic breather waves every 15 stages).
  - **Abyssal (Levels 90+):** Dense 12-color boards for deep long-form sorting.
- **Tactical Controls:**
  - **Undo** (up to 5 per stage, refilled on restart or next stage).
  - **Restart Level** (resets cleanly to the exact starting tubes without regenerating).
  - **+1 Tube** (adds one temporary rescue tube once per stage).
- **Daily Challenge & Streaks:** One deterministic seeded board per calendar date (7–9 colors across Trickster and Master), persisted locally in Room with consecutive-day streak tracking.
- **Zero-Text Level 1 Onboarding:** Lightweight animated gesture overlay instead of walls of text.
- **Procedural PCM Audio (`SoundManager`):** Synthesized at runtime using `AudioTrack.MODE_STATIC` (< 90 KB total RAM, zero audio asset files) for tube selection, pouring, color mixing, undo, invalid moves, and level completion—paired with zero-permission tactile haptics.
- **Lifecycle-Aware Solve Timer:** Subtle tabular timer that pauses automatically when leaving the board, saving best times per level and per difficulty tier.
- **Themes & Colorblind Accessibility:** Switch or randomize between **Clean Glass**, **Cozy Pastel**, **Dark Neon**, and **Botanical Zen** bottle styles, with 12 distinct geometric colorblind symbols and patterns rendered directly inside liquid layers.
- **Adaptive Layout:** Responsive `WindowSizeClass` layout supporting phones, foldables, and tablets (bottom action dock ↔ tablet side control rail).

---

## How to Play

1. **Select a Source Tube:** Tap any non-empty tube to lift its top liquid group and highlight valid destination tubes.
2. **Pour Matching Layers:** Tap an empty tube or a tube whose top color matches and has free space (up to 4 units per tube); contiguous matching top layers pour together cleanly.
3. **Sort Every Color:** Fill each color into its own single-color 4-unit tube to clear the stage and unlock the next level.

---

## Privacy & Zero Permissions

- **Zero gameplay permissions:** No internet, storage, location, camera, or contacts permissions are required to install and play.
- **100% local persistence:** Progress, best moves, best times, and streaks live exclusively on-device in Room SQLite and DataStore.
- **Optional P2P permissions:** Nearby Wi-Fi / Bluetooth permissions are only requested if you explicitly open **Settings → Direct Bluetooth / Wi-Fi Transfer** to transfer progress to another device.

---

## Offline Progress Transfer

**Settings** includes three completely offline ways to back up or move your progress:

1. **Android OS Auto Backup:** Configured via `android:allowBackup="true"` with `backup_rules.xml` and `data_extraction_rules.xml` covering Room and DataStore.
2. **JSON Backup & Import (Zero Permissions):**
   - Tap **Backup** to export `decant-backup.json` via the Android Share Sheet.
   - Tap **Import Backup** to pick a `.json` file, inspect the confirmation summary (highest unlocked level, completed levels, completed dailies, saved active board), and atomically replace your local Room database inside a `@Transaction`.
3. **Direct Bluetooth / Local Wi-Fi Transfer:** Optional peer-to-peer sheet using Local Wi-Fi (NSD + TCP socket) or paired Bluetooth Classic RFCOMM—permissions are requested only when explicitly opened.

---

## Low-Memory Architecture

| Component | Implementation | Memory Strategy |
| :--- | :--- | :--- |
| **BFS Solver** | Bounded Best-First Search with `IntArray` board states & canonical hashing | Minimal allocations, zero external solver overhead |
| **Audio** | Procedural 22.05 kHz 16-bit mono PCM via `AudioTrack.MODE_STATIC` | < 90 KB total across all synthesized tactile cues |
| **JSON Serialization** | Compile-time `kotlinx.serialization` codec (`ProgressTransferCodec`) | Zero runtime reflection overhead |
| **Celebration** | Compose `Canvas` primitive particle burst | Zero bitmap allocations |

---

## Build from Source

### Prerequisites
- JDK 17+
- Android SDK (compileSdk 36, minSdk 24)

### Commands

```bash
# Clone the official repository
git clone https://github.com/znraznra/decant.git
cd decant

# Run JVM & Robolectric unit tests
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug
```

On Windows:

```bat
gradlew.bat :app:testDebugUnitTest
gradlew.bat :app:assembleDebug
```

---

## License

Licensed under the [MIT License](LICENSE) © 2026 **znraznra**.
