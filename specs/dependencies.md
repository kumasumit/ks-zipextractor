---
type: Policy
title: Dependencies
description: Third-party dependencies are kept to the minimum; every library KS ZipExtractor uses and how ks-utility is wired.
tags: [dependencies, gradle, policy]
---

# Dependencies

Third-party dependencies are kept to the minimum:

- **First-party (`ks-utility` submodule at `ks-utility/`):**
  - `com.ks:utility`, `com.ks:utility-app-update`, `com.ks:utility-lang`, `com.ks:utility-theme` via `includeBuild("ks-utility/kotlin")`.
  - `com.ks:archive-engine` via `includeBuild("ks-utility/kotlin/archive-engine")`, which brings Apache Commons Compress (`org.apache.commons:commons-compress`, Apache-2.0), Tukaani XZ (`org.tukaani:xz`, Public Domain), and the pinned official RARLAB UnRAR 7.3.2 JNI bridge compiled per host OS (see `ks-utility/specs/archive-engine.md` and `ks-utility/specs/archive-licences.md`).
- **Compose Multiplatform & Kotlin Coroutines:** `runtime`, `foundation`, `ui`, `material3`, `components.resources`, `kotlinx-coroutines-core`, `kotlinx-coroutines-swing` (Apache-2.0).
- **JNA (`net.java.dev.jna:jna:5.19.1`, Apache-2.0):** Windows DWM title bar dark/light integration, `SHAddToRecentDocs`, and native COM `IFileOpenDialog` / `IFileSaveDialog` pickers without extra native DLLs.
- **No analytics, crash-reporting, or ad SDKs.**
