---
type: Plan
title: Progress
description: KS ZipExtractor's checkpoint: phase, work done, pending tasks, blockers and the next action.
tags: [plan, progress, checkpoint]
---

# Progress

Updated 2026-12-14.

- **1.1.0 ready for release (2026-12-14, owner approval D43 at 20:05 IST; stop at the `production` gate):**
  - **Windows hands-on pass: 2026-12-14** (full automated test on the owner's real Windows 11 laptop `Sumit-PC`, DEV run `49314260827`, `1.1.0-dev+5009e93`, ks-utility v0.30.0): 37/37 checks PASS. These covered:
    - the DEV MSI installed next to PROD 1.0.0 and a clean uninstall (PROD exe unchanged);
    - every format against reference hashes, including RAR4/5, solid, multi-volume, AES ZIP/7z, encrypted and header-encrypted RAR/7z;
    - path traversal and illegal names;
    - the bomb guard on Extract and Test Integrity;
    - created ZIP/7z/tar.gz read back, and the ZIP/tar.gz also checked on the Mac;
    - the Settings drop-downs in English and Hindi, Light and Dark: changes apply at once and a restart remembers them;
    - Check for updates reports a DEV build;
    - the 480x360 window.
    Windows leaves Beta with 1.1.0 (`beta-platforms: ""`).
  - **macOS (CI DMG pass, 2026-12-14 22:15 IST):** `ks-zipextractor-dev-1.1.0-dev+dd8da36-macos-arm64.dmg` (DEV run `49330823681`, SHA-256 `07f165eafe2f9b1e3ea216e90908692d8c6a9f3077e2143190c1287f3ad6b7b9`, `ks-utility v0.30.0`, installed to `~/Applications/aiDevTest/` via `KS-Suite/scripts/install-dev-mac.sh`): **38/38 PASS**, including RAR4/5, solid, multi-volume, encrypted and header-encrypted RAR (KU-046), AES ZIP/7z, header-encrypted 7z, bomb guard, 480x360 window, Dark + Hindi persistence, and identical output hashes to Windows (`win3`). Supporting local pass (`38/38`) retained.
  - **Fixed for 1.1.0:**
    - ZE-001: Settings scrollbar.
    - ZE-002: bomb guard proven.
    - ZE-003: ZIP Unix modes (ks-utility KU-043).
    - ZE-004: real 7z name encryption (KU-044).
    - ZE-005: Retina minimum window.
    - ZE-006: RAR refused in every packaged macOS build, PROD 1.0.0 included (KU-046), now guarded by `checkPackagedNatives`.
  - **Settings choices** (suite rule, owner 2026-12-14): every choice is a drop-down showing its current value.
  - **Device tests:** the DEV-only automation hook ([DEV automation](dev-automation.md)) drives them without pixel clicks.

- **Verified DEV device pass (`1.0.0-dev+a78e43c`, run `49203345972`, 2026-12-14 09:03 IST):**
  - **macOS (`arm64`):** `KS ZipExtractor DEV.app` (`60357785` B `.dmg`) verified `CFBundleIdentifier=com.ks.zipextractor.dev`, `CFBundleShortVersionString=1.0.0`, `LSHandlerRank=Alternate`, and opened `sample.zip` (`tabCount: 1`, `960x720`).
  - **Windows hands-on pass: 2026-12-14** (`Sumit-PC` via `ssh win-test`): `ks-zipextractor-dev-1.0.0-dev+a78e43c-windows-x64.msi` (`50507776` B) passed silent `msiexec /qn` install (`ExitCode=0`), same-version DEV MSI upgrade reinstall (`ExitCode=0`), Uninstall registry entry `KS ZipExtractor DEV (1.0.0)`, interactive Session 1 screenshots archived in `ks-suite-private` (Home Dark EN, Browser Dark EN, Browser Light HI with Devanagari `AppMenuBar`, toolbar, tree & table), and clean MSI uninstall (`ExitCode=0`, `KS StreamFlix Server` untouched).
- **Phase 3 & 4 local scaffold complete (2026-12-13):**
  - Initialized repository on `dev` with `ks-utility` pinned to `933577e` (`archive-engine` Phase 1+2).
  - Implemented `shared/` (`com.ks.zipextractor`) backed by `com.ks.utility.archive.ArchiveEngine`, Class C `java.util.prefs` storage (zero password persistence), Home/Dropzone (`DropTarget`), single-window multi-tab Archive Browser, Progress/Password/Conflict/Ratio-Warning/Create-Archive dialogs, Settings (Language EN/HI, Appearance → Theme via `com.ks:utility-theme`, Extraction defaults, App updates via `com.ks:utility-app-update`), responsive window & `AppMenuBar`.
  - Configured `desktop/mac` (Apple silicon `.dmg`, `document-types.plist` with `LSHandlerRank = Alternate`, `setOpenFileHandler`, ProGuard) and `desktop/windows` (`.msi`, `createReleaseDistributable` dependency, `msi-dev-upgrade.ps1`, PROD `fileAssociation`, `SingleInstance`, `WindowsIntegration`, `IFileOpenDialog`, ProGuard).
  - Configured `.github/workflows/{ci.yml,release.yml,ks-utility-bump.yml}`, `scripts/{prepush.sh,prepush.config.sh,dev-loop.sh,msi-dev-upgrade.ps1}`.
  - Added integration, state, settings/updater, window/menu-bar/packaging, and responsive Compose UI tests (`desktopTest`) plus macOS ProGuard release bundle (`createReleaseDistributable`) verification.
- **Storage class:** Class C (`java.util.prefs`: `com/ks/zipextractor` PROD, `com/ks/zipextractor-dev` DEV; passwords never persisted).
- **Pending Phase 4 / 5:**
  - Create GitHub repository `kumasumit/ks-zipextractor` (`dev` + `main`), configure `production` environment (owner reviewer) + `KS_UPDATE_KEY` secret, register `ZE` prefix in `KS-Suite/specs/issue-tracking.md`.
  - Run CI DEV build (`workflow_dispatch` on `dev`) and record installer byte sizes in `specs/budgets.json`.
  - Real-device verification on macOS (`arm64`) and Windows 11 (`Sumit-PC` via `ssh win-test`) to record `Windows hands-on pass: YYYY-MM-DD` before removing `windows` from `beta-platforms`.
  - Tag `ks-utility` release first, move pin from `dev` commit to tag and `@main` in `release.yml`, merge `dev` → `main` with owner approval, and ship `v1.0.0`.
