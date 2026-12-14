---
type: Playbook
title: DEV automation hook
description: How device tests drive a KS ZipExtractor DEV build on Windows and macOS without pixel clicks, through command files and a state report.
tags: [testing, dev, automation, windows, macos]
---

# DEV automation hook

Compose Desktop windows are not visible to Windows UI Automation, and pixel clicks break when a window moves. A **DEV build** (`-PksVariant=dev`) therefore reads two environment variables at start; a production build ignores both.

| Variable | What it does |
|---|---|
| `ZIPEXTRACTOR_STATE_FILE` | The app writes one JSON line there on every change: active tab, entry count, `operation` (`running-extract`, `extracted`, `tested`, `created`, `failed`), `error` (`suspicious-ratio`, `wrong-password`, ...), extracted file count, `skippedUnsafe`, open prompts (`passwordPrompt`, `conflictPrompt`, `ratioPrompt` with the ratio), `language`, `theme`, `dark`, the menu bar titles (`menus`), `updateStatus` and the window size. |
| `ZIPEXTRACTOR_AUTOMATION_DIR` | The app runs every `*.cmd` file there in name order, one command per line, arguments separated by `\|`, then renames it to `*.done` and writes `*.result` (`ok` or `error: ...` per line). |

Commands call the same actions as the buttons, menus and dialogs, and every dialog still appears on screen, so a screenshot shows what a person would see. Nothing is relaxed: passwords, the decompression-bomb question, path checks and conflicts behave as with a person clicking.

`open|<archive>` · `extract-smart` · `extract-to|<folder>` · `test` · `password|<text>` · `password-cancel` · `conflict|overwrite\|skip\|rename\|cancel[\|all]` · `ratio|abort\|continue` · `dismiss` · `close-tab` · `home` · `theme|system\|light\|dark` · `language|system\|en\|hi` · `settings|open\|close` · `choice|language\|theme\|smart-extract\|preserve-mtime\|conflict\|none` (opens one Settings drop-down) · `check-updates` · `window|<width dp>|<height dp>` · `create|zip\|7z\|tar.gz|<output>|<password or empty>|<input>[|<input>...]` · `quit` · `wait|<ms>` (until nothing loads, runs or asks) · `wait-prompt|<ms>` (until a question or a result shows).

Example (PowerShell, on the test machine, DEV app started with both variables set):

```
open|C:\ks-windows-test\aiDevTest\zipextractor\bomb.zip
wait|20000
extract-to|C:\ks-windows-test\aiDevTest\zipextractor\out\bomb
wait-prompt|20000
```

Then the state file shows `"ratioPrompt":1030`; `ratio|abort` ends with `"error":"suspicious-ratio"`.

Only test values are used: test archives and test passwords in `aiDevTest` folders, never a real password. Code: `shared/src/desktopMain/kotlin/com/ks/zipextractor/desktop/DevAutomation.kt`; tests: `DevAutomationTest`.
