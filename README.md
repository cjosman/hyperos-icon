# HyperIcon Studio

> **Türkçe Özet:** Rootlu **HyperOS 4 (Android 14+ / 17+)** cihazlar için geliştirilmiş, iOS tarzı simge özelleştirme (Açık, Koyu, Renkli/Tinted, Otomatik) uygulamasıdır. Klasik Xposed/Launcher3 hook'ları yerine `libsu` üzerinden doğrudan `/data/system/theme/icons` sistem teması enjeksiyonu, şeffaf buzlu cam iOS alt paneli, gerçek duvar kağıdı renk damlalığı, SHA-256 doğrulamalı tek tıkla geri yükleme, artımlı yeni uygulama yaması ve 25 sn Safe-Mode başlatıcı koruması sunar.

---

## Overview

**HyperIcon Studio** brings iOS-style icon customization to rooted **HyperOS 4** devices using a clean, root-first Kotlin + Jetpack Compose architecture. Instead of fragile launcher Java/Xposed hooks, icons are rendered locally by a high-fidelity Kotlin `IconEngine` and atomically injected into HyperOS's native theme pipeline.

### Key Features

- **4 iOS Icon Modes:** `Default` (Light), `Dark`, `Tinted`, and `Auto` (follows system dark mode).
- **Color-Preserving Dark Mode (`ENGINE_VERSION = 2`):** Keeps original brand colors intact, lifts achromatic black logos to crisp light silver (`#F2F2F7`), uses BFS flood-fill for flat-background legacy icons, and renders full-bleed multi-color icons without shrinking or black frames.
- **iOS Translucent Customize Sheet:** Edge-to-edge frosted glass bottom sheet over your live wallpaper with a 4×4 preview grid, wallpaper dimming, 4 mode cards, rainbow Hue & Intensity sliders, and wallpaper palette swatches.
- **Real Wallpaper Eyedropper:** Drag a magnifying loupe directly across your actual wallpaper to sample exact Hue and Intensity values.
- **Quick Settings Tile & App Shortcut:** Open the iOS sheet directly from Control Center (`Simge Özelleştir`) or long-pressing the app icon.
- **Safe Atomic Root Injection & One-Tap Restore:** Verified `system_theme:system_theme`, `664`, `u:object_r:theme_data_file:s0` installation, immutable first-run SHA-256 backup (`FILE_BACKED_UP` / `ORIGINAL_ABSENT`), and automatic 25-second `SafeModeWatchdog` crash-loop rollback.
- **Fast Disk Cache & Incremental Patching:** `versionCode` + `lastUpdateTime` parallel disk cache (3-style LRU) and automatic single-package patching when you install or update apps.

---

## Screenshots

| Main Preview | iOS Bottom Sheet | Wallpaper Eyedropper |
| :---: | :---: | :---: |
| ![Preview](docs/screenshots/preview.png) | ![iOS Sheet](docs/screenshots/ios_sheet.png) | ![Eyedropper](docs/screenshots/eyedropper.png) |

*(Place actual device screenshots under `docs/screenshots/` as `preview.png`, `ios_sheet.png`, and `eyedropper.png`.)*

---

## Requirements

- **OS:** HyperOS 4 (Android 14+ / `minSdk = 34`, tested on Android 17 / HyperOS OS4.0)
- **Root:** APatch, KernelSU, or Magisk (root access is mandatory; powered by `com.github.topjohnwu.libsu:core`)

---

## Architecture

HyperIcon Studio intentionally avoids `Launcher3` / `com.miui.home` Java Xposed hooks:

1. **Icon Rendering (`IconEngine`):** Extracts `AdaptiveIconDrawable` layers (with `-25%..125%` safe-zone viewport scaling) or processes legacy drawables via `LegacyIconProcessor`, caching PNG payloads in `IconDiskCache`.
2. **Theme Packaging (`ThemePackager` & `IncrementalThemePatcher`):** Detects the device's stock HyperOS icon archive schema and packages `ZipEntry.STORED` archives using HyperOS `IconCustomizer` naming rules (`<pkg>#<activity>.png`, `<activity>.png`, `<pkg>.png`).
3. **Atomic Root Injection (`RootThemeInjector`):** Verifies the immutable initial backup, atomically writes `/data/system/theme/icons.new` → `chown`/`chmod`/`chcon` → `mv -f /data/system/theme/icons`, clears icon caches (`/data/system/theme_magic/customized_icons*`, `/data/user/0/com.miui.home/cache/*`) without ever touching launcher databases, restarts `com.miui.home`, and launches the 25-second `SafeModeWatchdog`.

---

## Installation & Usage

1. Download the latest APK from [GitHub Releases](../../releases) and install it on your rooted HyperOS device.
2. Launch **HyperIcon Studio** and grant root permission in APatch, KernelSU, or Magisk.
3. Preview your icons in `Varsayılan`, `Koyu`, `Renkli`, or `Otomatik` mode, or tap **iOS Paneli** to open the translucent sheet over your live wallpaper.
4. *(Optional)* Add the **Simge Özelleştir** tile from HyperOS Control Center Edit menu for instant access from anywhere.
5. Tap **Temayı Uygula / Uygula** to package and inject your theme.
6. To revert at any time, tap **Orijinali Geri Yükle / Sıfırla** to restore your exact pre-injection state (either restoring `original_icons.bak` with SHA-256 verification or removing `/data/system/theme/icons` to return to stock).

---

## Building from Source

Requires **JDK 21** and **Android SDK 36** (`minSdk = 34`, `compileSdk = 36`):

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build Debug APK (app/build/outputs/apk/debug/HyperIconStudio-v1.0.0-debug.apk)
./gradlew assembleDebug

# Build Release APK with R8/ProGuard (app/build/outputs/apk/release/HyperIconStudio-v1.0.0-release.apk)
./gradlew assembleRelease
```

### GitHub Actions Release Signing

The CI workflow (`.github/workflows/build.yml`) builds unsigned release APKs by default. To produce signed release APKs automatically on tags (`v*`) and workflow runs, configure the following repository secrets:

| Secret Name | Description |
| :--- | :--- |
| `KEYSTORE_BASE64` | Base64-encoded release `.jks` keystore file |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Signing key alias |
| `KEY_PASSWORD` | Signing key password |

---

## Disclaimer

HyperIcon Studio modifies system theme files under `/data/system/theme/` and restarts `com.miui.home` using root privileges. While it enforces immutable first-run backups, atomic file replacement, and a 25-second Safe-Mode watchdog, **you use this software at your own risk**.

## License

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see the [LICENSE](LICENSE) file for details.
