---
type: Plan
title: Per-platform plan
description: How KS ZipExtractor configures, optimizes, and packages its macOS and Windows builds.
tags: [platforms, macos, windows, packaging]
---

# Per-platform plan

- **macOS (`desktop/mac`, Apple Silicon `arm64` only):**
  - Native system menu bar (`apple.laf.useScreenMenuBar = true`), `Cmd` shortcuts, native `FileDialog` file/folder pickers, Finder `Open With` (`document-types.plist` with `LSHandlerRank = Alternate` + `Desktop.setOpenFileHandler`), live `apple.awt.windowAppearance` theme follow, and signed in-place updates via `com.ks.utility.appupdate.DesktopInstaller`.
  - Bundles `com.ks:archive-engine` including compiled `libks_unrar.dylib` (`macos-arm64`).
  - DEV variant uses `com.ks.zipextractor.dev`, `"KS ZipExtractor DEV"`, and `icon-dev.icns`.

- **Windows (`desktop/windows`, `x64`; left Beta with 1.1.0 after the real-PC test of 2026-12-14):**
  - Custom themed `AppMenuBar` matching Light/Dark theme and live language changes, `Ctrl` shortcuts via `Window(onPreviewKeyEvent = ...)`, DWM immersive dark mode title bar (`DwmSetWindowAttribute`), `SHAddToRecentDocs`, `SingleInstance` loopback socket handoff, and native COM `IFileOpenDialog` / `IFileSaveDialog` pickers with Swing fallback.
  - Bundles `com.ks:archive-engine` including compiled `ks_unrar.dll` (`windows-x64`, static `/MT`).
  - PROD registers Explorer file associations; DEV uses its own `upgradeUuid`, `"KS ZipExtractor DEV"`, `icon-dev.ico`, and `scripts/msi-dev-upgrade.ps1`.
