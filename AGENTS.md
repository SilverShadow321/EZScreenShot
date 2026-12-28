# EZ ScreenShot

- Modified GPL-3.0 fork of sazenlabs/secure-snap at 14f658f539a53cff3567ac7bd9a602bb4f69a388. Preserve original copyright, LICENSE, NOTICE and dependency credits. Never push to upstream.
- Scope: Standard Android screenshots (no debugging), built-in Wireless Debugging helper and optional Shizuku. Retain advanced screen recording, automatic watching, private/phone gallery, viewer and diagnostics. Standard recording is not requested.
- Floating panel: large camera, smaller video/start or red-crossed video/stop, settings gear. Drag from any icon, remember position, 50% opacity default/configurable. Camera hides panel for timer (2 s default), captures and restores it. Independent screenshot/recording timers, size control, settings/floating switch.
- No DRM/OEM workarounds, surprise capture, silent permissions or automatic uploads. App-private means Android sandbox, not separately encrypted. Don't claim unmeasured battery life or OEM compatibility.
- Use the existing host SDK/JDK. Dedicated test emulator is EZScreenShotAPI34 on port 5562. Do not operate other projects' emulators. Do not change physical-device data/debugging without owner authorization.
- Use apply_patch for code edits. Preserve unrelated user work. No destructive Git reset/checkout. No subagents unless explicitly requested.
- Keep .private, artifacts, captures, build logs and credentials out of Git. Own package com.silvershadow.ezscreenshot and own signing identity; never reuse another app's key. Never expose passwords/tokens.
- Delivery: scripts/Build.ps1 verifies release, unit tests/lint and creates matching source archive/receipt. Audit functional/UI/lifecycle/battery/privacy/licensing results honestly; fix/retest release blockers until grade is at least 9/10. Record actual results below, distinguishing emulator from physical testing.
- Owner authorizes GitHub and EZ Apps Store publication after the audit threshold. Store must link directly to matching source ZIP beside the APK, not the owner's GitHub. Follow the catalog repository's AGENTS and Publish-App workflow. Report failed uploads/deployments separately; don't claim live publication without checking it.

## History

### 2026-12-28 — fork under development

Retained upstream implementation and README/credits; added three capture methods, floating controls, timers and release/source packaging. Physical testing has not occurred. Final audit/build/test and publication results must be recorded before declaring a release complete.

### 2026-12-28 - audit round 1 and functional retest

Initial review: 7.4/10 (not publishable). Fixed background Compose-dependent overlay/timer updates, helper cold binding latency, legacy Android foreground-service guards, late binder callbacks, private partial-file listing, overly broad diagnostic-process cleanup and overlay inset positioning. Added private image/video rename and export-copy semantics, safe filename validation, collision rejection, scoped URI validation, explicit backup exclusions, separate app identity/update feed and complete source/licence packaging. Gallery insert/cleanup failures now return failure without crashing the private export action.

Android 14 dedicated emulator functional results: Standard consented capture saved a valid 720x1560 PNG with the panel absent; screen-off cancelled countdown and stopped both Standard and floating services. Shizuku and built-in helper captured the owned FLAG_SECURE demo target. Both advanced backends recorded/stopped successfully: all 122 Shizuku frames and all 156 built-in-helper frames decoded. Built-in helper was bootstrapped using emulator ADB: in-app Wireless Debugging pairing has not been end-to-end tested. The 2 GB emulator correctly refused recording under the memory guard and cleaned the unfinished file; a 4 GB emulator completed recording. Dragging did not trigger capture, position survived service restart, landscape/portrait placement stayed inside screen/system-bar limits. Private viewer controls fit; image rename and export were exercised through the UI.

Automated checks: 12 JVM tests passed (options, names and update-feed parsing); dedicated-emulator instrumentation passed 27 storage assertions covering private PNG/MP4 listing, rename/date/bytes, traversal/collision rejection, MediaStore publication, byte-identical export, retention and deletion independence. The test recording used demo data only and was not modified. Lint has zero errors; remaining warnings are predominantly inherited private API/deprecation/style advice, not silently suppressed app-wide.

Release gate pending: signed non-debuggable final build, source/privacy validation, fresh release smoke test, then final score/publication. Battery review found no idle screenshot polling: Standard detaches its image surface, floating controls use events, timers run only on request, and caches are bounded. This is not a measured physical battery test or proof of absence of all leaks. Physical/OEM testing, prolonged endurance, DRM capture and in-app pairing remain outside the verified preview scope. Recordings can contain the movable floating controls; Standard mode has no recording.

### 2026-12-28 - final preview audit: 9.0/10

Round 2 fixed Standard-mode help/empty-gallery/compatibility copy and removed misleading inherited root/module advice. Final internal engineering self-review (equal weights): functionality 9.2, UI/accessibility 9.0, reliability/privacy 9.2, idle resource/battery design 8.6, licensing/release controls 9.0 = 9.0/10. This is a preview engineering assessment, not an independent security audit or physical-device certification. The limitations above remain explicit release notes, not claims of verified functionality.

Signed release passed clean install, normal capture/restore, private image rename, export confirmation/public gallery appearance and confirmed private deletion; its exported copy remained intact. New Standard help was verified in the installed release. The installed APK hash matched the validated delivery artifact. No app FATAL EXCEPTION appeared during these tests. Unit tests: 12 passed. Android emulator storage assertions: 27 passed for PNG and MP4. Lint: zero errors, 94 warnings and 6 hints (primarily inherited advanced API/deprecation/style advice). Repeated Standard captures reused a single consented virtual display; after each request the display was OFF and the timer foreground service stopped. Limited PSS observations are not an endurance/leak or battery benchmark.

The delivery script verified own package/code/version, release signature and non-debuggable status. Source archive verification checked 103 entries against their current files, with no mismatches, private paths, signing material, capture files or personal-mail/credential patterns. GPL/Apache/LGPL notices and exact pinned LGPL library/submodule source archives are present. Only dedicated emulator demo app data was removed for the clean-install test. No physical-device data was changed. The signed-build/source validation workflow must pass again after this audit entry is frozen, then publication may proceed. Live publication results should be recorded in a subsequent history entry.

### 2026-12-28 - publication verified

Final frozen delivery workflow passed again: version 0.1.0-preview.1/code 1, own release signer, non-debuggable APK, 12 unit tests and zero lint errors. Runtime DEX/resources/manifest were unchanged from the functionally tested signed release; final changes were VCS metadata and notice line endings. Final APK was installed successfully. Tag `v0.1.0-preview.1` points to release source commit `012ab84`; GitHub repository/release published at SilverShadow321/EZScreenShot with both APK and corresponding source ZIP. GitHub asset digests matched the validated local receipt.

- APK SHA-256: `d23c058ccf44405280cd27e388fe8b2c9c1d36d181646012e8296fb12e35ccfa`
- Original source ZIP SHA-256: `b67a440e0b9c41a6ee0af90078c70bc799d1e4e5142ea735e35a7b2eed396c7e`
- Store source ZIP SHA-256: `a4ef879f3bbb78703633a5129cc6dccd3033882a3265704d5760f4e4a67b2bb4`

Store enrollment initially stopped for a missing reviewed icon. Rendered/reviewed `art/icon-rounded.png` from the release's Android vector with its original background; no APK changes were needed. The official Publish-App workflow then verified 18 app APKs, existing repository signing identity, index hashes and public files. Catalog commit `5f5c0043d88754b97f578a629e38eb96b6041bd0` published successfully. Original Pages run 52295400880 and custom-site run 52295404292 both completed successfully. Downloaded catalog JSON, APK and source ZIP from both the canonical Pages endpoint and ezapp.store: all six live hashes matched local public artifacts. The store source export changes no original file; it only adds PUBLIC-SOURCE-NOTICE.md. Its source link is a direct ZIP download, not the owner's GitHub profile/repository.

This entry and the derived store icon are post-release publication documentation, not a new APK build. Preserve the frozen tag, APK and validated source receipt. The dedicated test emulator was closed after testing; other emulators and physical-device data were not touched. Final internal preview assessment remains 9.0/10 with the documented unverified physical/OEM/endurance/pairing limits.
