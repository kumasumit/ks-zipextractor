---
type: Reference
title: Issues
description: The ledger of KS ZipExtractor's issues, each with its ID, when it was found, its fix and the regression test that keeps it fixed.
tags: [issues, regression, testing]
---

# Issues

Rules: [Issue tracking and regression tests](https://github.com/kumasumit/KS-Suite/blob/main/specs/issue-tracking.md). Prefix `ZE`, newest first.

| ID | Found | Platform | Issue | Status | Fixed in | Test |
|---|---|---|---|---|---|---|
| ZE-002 | 2026-12-14 18:38 | Windows | The test of 1.0.0 saw no decompression-bomb question for a 300 MB ZIP bomb: the click on Extract could not be confirmed (no scriptable path), so the guard was unproven. Fix: tests prove it (asks once for extract and Test Integrity, abort stops before the whole bomb is written), and the DEV automation hook (`dev-automation.md`) lets the device test confirm the dialog | fixed | 1.1.0 | `SafetyAndFormatsGatewayTest` |
| ZE-001 | 2026-12-14 18:38 | Windows | Settings opened from Help, then Check for updates, scrolls straight to App updates with no visible scrollbar, so Language and Appearance, then Theme, looked missing. Fix: a visible scrollbar on the Settings dialog | fixed | 1.1.0 | `SettingsThemeLanguageTest` |
