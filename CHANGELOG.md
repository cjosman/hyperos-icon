# Changelog

All notable changes to **HyperIcon Studio** will be documented in this file.

## [1.0.0] - 2026-12-12

### Added
- **4 iOS-Style Icon Modes:** `Varsayılan` (Default), `Koyu` (Dark), `Renkli` (Tinted), and `Otomatik` (Auto) with live wallpaper-backed preview.
- **Color-Preserving Dark Mode Engine (`ENGINE_VERSION = 2`):**
  - Preserves original brand RGB/Hue values for colorful foregrounds while lifting only achromatic black/very dark glyphs to `#F2F2F7`.
  - Uniform iOS dark graphite gradient (`#28282C` → `#161619`) with subtle 1px top glass highlight.
  - Proper adaptive icon `-25%..125%` viewport scaling and two-route legacy processing (4-edge BFS flood-fill + optical centering for flat backgrounds; full-bleed dark balance without black borders for multi-color/photographic icons).
- **Root-First HyperOS 4 Injection (`libsu`):**
  - Supports APatch, KernelSU, and Magisk with `FLAG_MOUNT_MASTER`.
  - HyperOS `IconCustomizer`-compatible `ZipEntry.STORED` theme archive packaging supporting multi-activity components (`<pkg>#<activity>.png`, `<activity>.png`, `<pkg>.png`).
  - Atomic deployment to `/data/system/theme/icons` with verified ownership (`system_theme:system_theme`), permissions (`664`), and SELinux context (`u:object_r:theme_data_file:s0`).
  - Immutable first-run backup with SHA-256 verification (`FILE_BACKED_UP` / `ORIGINAL_ABSENT` stock-theme tracking) and one-tap **Orijinali Geri Yükle / Sıfırla**.
- **iOS Translucent Bottom Sheet (`CustomizeActivity`):**
  - Translucent `windowShowWallpaper` frosted glass sheet with live 4×4 home-screen simulation, wallpaper dimming, 4 mode cards, rainbow Hue & Intensity sliders, and wallpaper palette swatches.
  - Real wallpaper **Eyedropper** (`ContentScale.Crop` coordinate sampling with 3×3 averaging and magnifying loupe).
  - Quick Settings tile (`Simge Özelleştir`) and static launcher shortcut (`Simgeleri Özelleştir`).
- **Performance, Incremental Patching & Safe-Mode:**
  - `versionCode` + `lastUpdateTime` parallel disk cache (`IconDiskCache`) with 3-style LRU eviction and cache size/clear controls in `DiagnosticsSheet`.
  - Automatic incremental theme patching (`PackageChangeReceiver` + `IncrementalThemePatcher`) for newly installed or updated apps.
  - Lightweight 25-second `SafeModeWatchdog` monitoring `com.miui.home` PID stability after injection with automatic rollback on crash loops.
- **CI/CD:** GitHub Actions workflow running unit tests, building Debug & Release (R8/ProGuard) APKs, optional keystore signing, and automated GitHub Releases on `v*` tags.
