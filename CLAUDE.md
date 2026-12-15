<!-- ks-suite:managed:start -->
<!-- Auto-synced from KS-Suite. Read ../AGENTS.md (suite root) for universal rules and .claude/targets.json (this repo) for the target workers of ks-zipextractor. -->
<!-- Wrap builds with ../scripts/quiet-build.sh (16 GB RAM build lock) and keep tests XML/ARIA-first. -->
<!-- ks-suite:managed:end -->

# ks-zipextractor

Fast, local-first archive extractor and creator for macOS (Apple silicon) and Windows.

## Specs
- All specs for this project live in `specs/` in the repository root, as an Open Knowledge Format (OKF) v0.2 bundle. Never create spec files anywhere else. Start at `specs/index.md`.
- One topic per file. Every file except `index.md` and `log.md` starts with YAML frontmatter: `type` (required: `Specification`, `Policy`, `Plan`, `Playbook` or `Reference`), `title`, `description` (one sentence), `tags`.
- When a spec is added: list it in `specs/index.md` with its description. When a spec is added or changed: add a line under today's date (`# YYYY-MM-DD`, newest first) in `specs/log.md`.
- Link between specs with relative markdown links (`[Dependencies](dependencies.md)`), so they also work on GitHub.

## Stack
- Kotlin Multiplatform + Compose Multiplatform (Desktop JVM target, JDK 17)
- Archive engine: `com.ks:archive-engine` (`ks-utility/kotlin/archive-engine`), supporting ZIP/ZIP64 (clean-room + WinZip AES-256), RAR4/RAR5 (official RARLAB UnRAR JNI bridge with streaming callbacks), 7z (AES-256 & split `.7z.001`), TAR/TAR.GZ/TAR.BZ2/TAR.XZ, and single-file `.gz`/`.bz2`/`.xz`.
- Package root: `com.ks.zipextractor`
- Storage classification: **Class C** (`java.util.prefs` node `com/ks/zipextractor` PROD, `com/ks/zipextractor-dev` DEV). Passwords are **never** persisted to disk.

## Module layout
| Gradle project | Folder | Purpose |
|---|---|---|
| `:shared` | `shared/src/commonMain` | UI, state, multi-tab browser, dialogs, settings, translations |
| | `shared/src/desktopMain` | `ArchiveEngine` gateway, `java.util.prefs`, `DropTarget`, responsive window bounds & full-screen memory, `AppMenuBar`, updater & theme wiring |
| `:desktop:mac` | `desktop/mac/` | macOS entry point (`setOpenFileHandler`, system menu bar), `.dmg` (Apple silicon `arm64`), `document-types.plist` (`Alternate`) |
| `:desktop:windows` | `desktop/windows/` | Windows entry point (`SingleInstance`, `WindowsIntegration` DWM theme, native COM pickers), `.msi` |

## Platform folders
- Every KS-Suite app repo keeps all five platform folders: `tv/google-tv/`, `desktop/mac/`, `desktop/windows/`, `mobile/android/` and `mobile/ios/`.
- This app targets `desktop/mac` and `desktop/windows`; `mobile/android`, `mobile/ios`, and `tv/google-tv` carry `.gitkeep` placeholders.

## Commands
```bash
./gradlew :shared:desktopTest :shared:check       # tests, release version rules, and language-file check
./gradlew :desktop:mac:run                       # run on macOS
./gradlew :desktop:mac:packageReleaseDmg         # .dmg (on macOS)
./gradlew :desktop:windows:packageReleaseMsi     # .msi (on Windows)
./gradlew -PksVariant=dev <task>                 # DEV build side by side with PROD
```

## Shared code (`ks-utility`)
- `ks-utility` is wired as a git submodule at `ks-utility/` and included via `includeBuild("ks-utility/kotlin")` and `includeBuild("ks-utility/kotlin/archive-engine")`.
- Never edit files under `ks-utility/` from this repo.
- Run `scripts/prepush.sh` before every push.

## graphify

This project has a knowledge graph at graphify-out/ with god nodes, community structure, and cross-file relationships.

Rules:
- When graphify-out/graph.json exists, run `graphify query "<question>"` before your first grep, search or source-file read for a codebase question, and put this rule in every subagent prompt that explores code. Read raw files only for lines the graph or an earlier read already located. Use `graphify path "<A>" "<B>"` for relationships and `graphify explain "<concept>"` for focused concepts. When the answer is under a Markdown heading, `graphify section "<heading>"` prints that section's text, so the .md need not be opened. These return a scoped subgraph, usually much smaller than GRAPH_REPORT
- If graphify-out/wiki/index.md exists, use it for broad navigation instead of raw source browsing.
- Read graphify-out/GRAPH_REPORT.md only for broad architecture review or when query/path/explain do not surface enough context.
- After modifying code, run `graphify update .` to keep the graph current (AST-only, no API cost).
- `graphify-out/` is generated and git-ignored: never commit it.
