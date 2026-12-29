# EZ ScreenShot notices

Copyright (C) 2026 Sazen Labs — original Secure Snap.
Copyright (C) 2026 Silver Shadow — EZ ScreenShot modifications.

This is a modified version of Secure Snap, not an official Sazen Labs release.
Original revision: `14f658f539a53cff3567ac7bd9a602bb4f69a388` from
https://github.com/sazenlabs/secure-snap . The original README is retained in
`docs/UPSTREAM_README.md`. GPL version 3 is included in `LICENSE`.

Modified 28 December 2026: separate app/signing identity and branding;
standard consented Android screenshot backend alongside the original built-in
helper and Shizuku backends; draggable icon-only floating controls with settings
return and recording start/stop; configurable countdowns, size and opacity;
capture serialization, cancellation, lifecycle and private-thumbnail fixes;
private image/video rename, confirmed deletion and copy-to-gallery export;
preview 2: compact equal controls, recording Stop mode, Home Start/Stop,
one-second screenshot default, consistent section styling and badge-free channels;
preview 3: direct X close control without opening the app;
0.1.0: separate Gallery, simplified Home, uniform Settings headings and
app-owned recording-layer exclusion with fail-closed hidden-control fallback;
0.1.1: streamlined Settings, Auto Capture terminology, removed in-app updater
and Feedback section, and non-blocking diagnostic log-stop action;
0.2.0: English/Hebrew/Russian localization and RTL layout, folded Settings
descriptions, removed diagnostics, indexed/paged lazy Gallery and bounded
private thumbnail caching;
0.2.3: in-Activity responsive viewer, compact outlined popup actions, disk-backed
Select all, compact selection toolbar, consistent radio rows and always-visible
recording Stop with a warning when video-layer exclusion cannot be confirmed;
separate release/source packaging, tests and update-feed isolation. See source
and the audit results for the precise tested behavior and limitations.

EZ ScreenShot is distributed under GPL-3.0. Recipients may use, modify and
redistribute it under that licence. There is no warranty. Matching buildable
source is offered beside each distributed APK, with no extra charge. Signing
keys and credentials are not included and are not required to build your own
independently signed version. Nothing restricts replacing this app with your
own build; Android requires uninstalling a differently signed installed copy
first, which deletes its app-private captures unless exported beforehand.

## Third-party credits

- Shizuku API/provider 13.1.5, RikkaApps, Apache-2.0:
  https://github.com/RikkaApps/Shizuku-API . Shizuku itself is a separate optional
  app and is not bundled. Its user-service model informed the built-in helper.
- libadb-android, MuntashirAkon (GPL-3.0-or-later or Apache-2.0), reference for
  upstream pairing code: https://github.com/MuntashirAkon/libadb-android .
- spake2-java / spake2-android 2.2.1, MuntashirAkon, LGPL-3.0:
  https://github.com/MuntashirAkon/spake2-java/tree/2.2.1 . Native library source
  and build files are available there. The library can be rebuilt/replaced in
  an independently built APK. No reverse-engineering restriction is imposed.
  The exact tagged source (revision 7615ddd680b990e14513ebb66eac4cb0dbf82464)
  is also bundled in `third_party/spake2-java-2.2.1-source.zip`; LGPL text is
  included in app assets alongside GPL-3.0 and Apache-2.0 texts.
  Its pinned native submodule source is bundled in `third_party/spake2-c-0d15933-source.zip`
  (revision 0d15933e5ba3e662cb01245a7ac0dc9fca3eac31); extract its contents into
  the Java source archive's `android/src/main/cpp/spake2-c` directory to rebuild
  that library. The native LGPL licence is also included in app assets.
- Conscrypt Android 2.5.3, The Conscrypt Project Authors, Apache-2.0:
  https://github.com/google/conscrypt/tree/2.5.3 .
- AndroidX / Jetpack Compose / Material 3 / Paging, The Android Open Source Project,
  Apache-2.0: https://android.googlesource.com/platform/frameworks/support/ .
- Kotlin / kotlinx.coroutines, JetBrains contributors, Apache-2.0:
  https://github.com/JetBrains/kotlin and https://github.com/Kotlin/kotlinx.coroutines .

Pinned dependency coordinates and versions are in `app/build.gradle.kts`.
Their packaged licences/notices remain included by Android packaging. The
original GPL text is not modified. This app does not capture DRM-protected
video and does not promise support on every OEM firmware.
