# EZ ScreenShot

A GPL-3.0 Android screenshot app derived from Secure Snap by Sazen Labs.
See [NOTICE.md](NOTICE.md), [LICENSE](LICENSE) and the unchanged
[upstream README](docs/UPSTREAM_README.md) for attribution and history.

## Capture methods

- **Standard Android** (default): Android screen-capture consent, no Shizuku,
  root or Wireless Debugging. Screenshots only. Protected windows remain
  hidden/blank. Approval is required for each new session. The session has an
  ongoing Stop notification; no image surface remains attached while idle.
- **Built-in helper**: one-time Wireless Debugging pairing; start the helper
  again after reboot. Android 14+ for protected capture and recording.
- **Shizuku**: install/start Shizuku separately and explicitly grant this app
  access. Android 14+ for protected capture and recording. No access is granted
  automatically and switching capture methods does not stop other apps.

No mode promises DRM capture. OEM firmware may reject protected captures.
Some apps hide overlays; the Quick Settings capture tile remains available.

## Floating controls

In Settings, configure the capture method, then tap **Start** on the main screen.
Approve display-over-other-apps permission yourself when prompted.

- Drag any icon to reposition the panel. Position is remembered across sessions.
- Five equally sized controls: Camera, Video, Gallery, Settings, Close.
  Default toolbar height is 56 dp (30% less than preview 1). Large sizes are
  capped to fit the usable width; very narrow windows wrap instead of clipping buttons.
- Camera: hide the panel, wait for the configured timer (default 1 s),
  take one screenshot, then restore the panel. Cancel via its notification.
- Video camera: start an advanced recording. A fixed, half-transparent Stop
  control uses a separate SurfaceView layer at the safe top-right. On the
  Android 14-16 capture path, its SurfaceControl is passed to the helper and
  excluded with CaptureArgs.Builder.setExcludeLayers before encoding starts.
  Stop stays visible throughout recording, including if the helper is older or
  its surface is replaced. If exclusion cannot be confirmed, a warning explains
  that the control may appear in the saved video on that device. Notification
  and Quick Settings Stop remain available. No image masking, black patch or video
  postprocessing is used. Tapping Stop hides it immediately. After the helper
  acknowledges that sampling has stopped, the full toolbar returns at its saved
  position while the video finishes saving. Camera/video are disabled; Settings
  and X remain enabled. Capture buttons automatically re-enable
  after file/helper cleanup completes. Opening the app or closing controls does
  not cancel the pending save.
  Standard mode remains screenshot-only. OEM/non-public API support varies.
- Gear: open Settings directly, keeping floating mode enabled and any Standard
  capture consent intact. The full panel hides while this app is visible and
  returns when you leave; opening the app from its launcher behaves the same way.
  Only Home Stop or X turns floating mode off (capture-mode changes and system
  session termination can also end it). A running advanced recording continues,
  with its compact Stop still visible; opening Settings does not discard its video.
- Gallery: open saved images/videos directly, between Video and Settings in the
  floating panel. Like Settings, browsing does not disable floating mode.
- X: close the floating controls without opening the app. In Standard mode this
  also ends the consented screen-capture session. Dragging X moves the toolbar,
  like the other normal icons. During recording only the compact Stop remains.
- First launch opens the app. After that, launch mode is remembered without another setting. Floating X closes the
  panel and its hidden main task; the next normal launcher tap restores floating
  controls directly. App X (Home, Settings, Gallery or viewer) closes the app and
  selects normal app startup. Home Start/Stop also records the chosen mode.
  Gear/Gallery visits do not change that choice. Restoring a toolbar never takes
  a screenshot or starts video; required Android consent/setup is still shown.
  Closing app UI during active video keeps only its Stop control until recording
  ends, then closes controls rather than reopening the full panel. Recording/saving
  is not discarded. No floating controls start automatically at boot.
  App headers reserve the physical top-right corner during recording, including
  Hebrew RTL, so Stop does not cover Close/navigation actions.
- Opacity defaults to 50%, adjustable from 20–100%; icon size is configurable.
- Screenshot and recording countdowns are separately adjustable from 0–10 s. Older saved values above 10 seconds are capped at 10.
  A zero-second screenshot still briefly hides the overlay for composition.
- Settings use thin native slider tracks, round thumbs and readable +/- icon
  controls. Settings have no duplicate floating-mode toggle. Section cards use
  consistent blue backgrounds, including wallpaper-colour mode.
- Notification channels disable launcher badges. Existing channels are migrated
  while retaining importance/sound/vibration preferences. Nova-specific custom
  unread-counter behavior is not certified by the emulator test.

Controls hide on the lock screen. Screen-off cancels a pending capture;
Standard sessions stop instead of silently obtaining new permission. Nothing
starts the overlay or Standard session automatically after reboot.

## Gallery and recording

Home contains the floating Start/Stop control and Auto Capture/access status.
The Auto Capture heading stays fixed; its switch communicates the saved
choice, while the body explains readiness. A **Description** card below it contains
the mode-specific instructions, without a duplicate How it works button. Auto Capture listens for
supported normal screenshot shortcuts; floating-camera and EZ screenshot-tile
captures work independently of that switch. It does not unlock screenshots
system-wide or capture on a schedule.

There are no in-app Capture/Record start buttons. Open **Gallery**
with the image icon beside Settings. Android Back and its top-left arrow both
cancel selection first; a further Back returns Home.
All saved images/videos, selection and viewer actions live there. Media
observers/thumbnails are not created on Home. Settings section headings share
one 22sp semibold style with accessibility heading semantics; Language is first.
Viewer actions form a responsive grid: normally two rows for three or four actions,
one row on sufficiently wide windows, or full-width rows when enlarged text needs
more room. Shared button heights come from measured translated text, not a fixed
Latin-font assumption. System-bar safe areas and a bounded scroll fallback keep
actions reachable in exceptionally short windows. Compact storage labels retain
pastel backgrounds with dark green (phone gallery) or dark red (app storage) borders.
The viewer preserves the current media URI and settled page through configuration
changes and temporary empty paging results. Rename and export-copy keep it open;
private renames follow the new URI, while export keeps the original selected even
when the newer public copy shifts its position. Successful Delete returns to the grid.
Permissions & Setup
is always expanded, retaining its completion count and permission actions.
Capture Mode and Capture Delay explain each subject in separate paragraphs.
About is organized into app information, Compatibility, Licensing &
Credits and Responsible Use cards. Firmware requirements are explicit rather
than treating an Android version alone as proof of capture compatibility.

Retains the original gallery/private storage choice, viewer, zoom, paging,
sharing, multi-select, save-to-gallery and confirmed deletion. New private
screenshots are published atomically, never listed while being written.
Images and videos in either private storage or this app's phone-gallery folders
can be renamed from their viewer. Gallery cards and viewers identify **Private**
and **Phone gallery** locations. The storage setting affects future captures;
it does not move existing files. Export is enabled when the selection includes
private media; selecting only public media shows why no export is needed.

Selected images, videos or mixed selections can be shared through Android's
share sheet. Only the chosen content URIs receive temporary read grants; media
is not loaded into an in-memory batch or uploaded automatically. The continuous
lazy grid uses paged metadata and preserves selection across loaded pages.
Sharing is limited to 100 selected files to keep Android share payloads bounded.
Select all / Unselect all includes the indexed library without loading it into
memory. Its local SQLite snapshot excludes later arrivals and stale/replaced IDs;
Delete and Export process bounded batches with cancellation/progress commits.
The selection count replaces the Gallery title; one compact row holds the
Select all toggle and an action menu for Share, Delete and Export, leaving the
grid most of the screen. Long-pressing an image also enters selection mode.

Export creates a
verified phone-gallery copy and keeps the private original; duplicates and
invalid/path-like rename targets are rejected, never overwritten.

- **Phone gallery:** images in Pictures/Screenshots, videos in Movies/EZ ScreenShot.
- **App-private gallery:** Android app sandbox; not visible to ordinary gallery
  apps. This is sandbox privacy, not a promise of separately encrypted files.
  Uninstalling or clearing app data deletes private captures. Export first.
- Advanced recording: Android 14+, no audio, 15/20/30 fps, maximum 120 s.
  Stops on screen-off, low memory/storage or capture failure.
- Auto Capture for supported screenshot shortcuts, Quick Settings tiles, widget,
  themes and language selection remain available.

Captures stay local. No account, analytics or automatic upload. Diagnostics,
reports and file-log collection are removed. Existing old local logs are left
untouched rather than deleting owner data silently during an upgrade.
The app protects its own gallery window by default; this is configurable.
There is no built-in update checker, background update request or update
prompt. Install updates through EZ Apps Store. Feedback is also removed.

## Languages and Settings

English, Hebrew and Russian cover controls, help, notifications and errors.
Choose App Language in Settings or Android 13+ per-app languages. Android 12
uses the app's saved choice. Follow phone falls back to English for unsupported
languages. Brands, real filenames/paths and license identifiers are untranslated.
Hebrew uses RTL start/end alignment and mirrored navigation.

Settings explanations are in initially closed Description expanders; controls
remain visible. Storage/recording descriptions are grouped below their choices.
Capture Privacy keeps its short switch label outside the expander.
All five radio groups use the same >=48dp row, 8dp vertical label padding,
12dp marker-to-label gap and no extra inter-row spacing. Enlarged labels can
increase row height instead of overlapping or clipping.

## Gallery presentation (0.2.3)

The image/video viewer is an in-Activity Gallery route, not a separate full-screen
Dialog. It uses the actual Activity window constraints and preserves its privacy
flags, reserving system-bar and display-cutout safe areas for controls. This avoids
the configuration-height mismatch observed on the owner's OnePlus/API 37.
Rename, Export (private captures), Share and Delete use the same
measured-text button height; the image yields space to the actions.
Buttons use a compact 48dp minimum touch height, growing only when measured text
needs more room; two-line translated labels retain full words and equal heights.
Confirmation/rename/export popup actions use matching outlines and at least 8dp
between their borders, including when the native dialog wraps actions into rows.
The grid adapts to available width and real translated words (four, two or one column). The actual
header is measured first, rather than reserving an assumed fixed header height.
Labels can use two lines, breaking only between
whole words, with modest font fitting instead of trailing-letter wrapping. Extremely small
windows can scroll the footer instead of clipping its controls. Storage badges
are compact single-line pastel pills with dark matching outlines: green for Phone
gallery and red for App storage, with the full location available to accessibility services. Selection
does not change badge width or line count. Both capture delays range from 0 to
10 seconds, including previously saved larger values.

## Large-library Gallery (0.2.0)

- Continuous lazy grid with stable URI identities and restored scroll position.
  Metadata pages hold 48 items (96 initially, 192 cached maximum), not a Kotlin
  list of every capture. Grid and viewer share the same paged stream.
- A persistent index lives in app-private, backup-excluded storage. Initial
  indexing streams metadata without image decoding/private-video duration reads.
  Later entry reconciles private filenames and public IDs; metadata deltas use
  volume generations. Secondary volumes/version resets need fuller metadata
  reconciliation, still without decoding media.
- Target-sized visible/prefetched thumbnails use two decoder jobs, 8 MiB RAM
  and 32 MiB private disk cache. Off-screen jobs are cancelled. Original files
  are untouched; thumbnails/index are excluded from backup.
- Debounced row/file notifications update changed entries while Gallery is
  started. Observers stop in the background; there is no periodic scan service.
- ID-based selection survives unloaded pages. Empty/loading/error/retry states
  and failed-preview labels are provided. Rename/export/delete retain their
  existing ownership, collision and original-retention rules.

This borrows local lazy loading, not Google Photos integration/cloud features.
No cloud account, uploads, date-group headers or broad media permission is added.
Scale tests use dedicated emulator fixtures, not physical-device certification.

## Build

Requirements: JDK 17+ (verified workflow uses JDK 21), Android SDK/platform 36,
Build Tools 36.0.0, network access for the pinned Gradle/Maven dependencies.

```powershell
$env:JAVA_HOME = 'path/to/jdk'
$env:ANDROID_HOME = 'path/to/Android/Sdk'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
.\scripts\Build.ps1
```

On Linux/macOS use `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`.
Release signing is optional for source recipients: without private properties,
`assembleRelease` produces an unsigned APK to sign with your own key. The
Windows delivery script generates a separate release identity on first run,
then verifies a non-debuggable APK and creates a matching source ZIP. It never
publishes by itself. Keep `.private` backed up and never share it. Different
signers cannot update each other; export private captures before uninstalling.

The store supplies **APK** and **Source code ZIP** for the same version.
Downloading source does not require a GitHub account. See the audit entry in
AGENTS.md for actual tests and unverified device/OEM limitations.

### Repeatable emulator storage check

On a dedicated test emulator, build `:app:assembleDebugAndroidTest`, install its
test APK alongside the debug app. To test the actual signed release instead,
build `:app:assembleReleaseAndroidTest -PinstrumentedBuildType=release` and install
that matching-signer test APK alongside the release. Never distribute the test
APK. Then run:

```text
adb -s emulator-5562 shell am instrument -w -e videoName DEMO_RECORDING.mp4 com.silvershadow.ezscreenshot.test/com.silvershadow.ezscreenshot.PrivateStorageInstrumentation
```

Replace the filename with an existing demo recording created by this app in
the phone gallery. Omitting `-e videoName ...` checks images only. The runner
creates/removes its own fixtures and restores the storage preference; it does
not change the supplied recording. It also checks owned public-media rename,
collisions, byte integrity and selected-media read grants using a separate-UID
receiver installed only in the test APK. Do not run diagnostic tests against a
personal media library. The optional `-PezssTestTarget=true` build includes a
separate owned FLAG_SECURE demo app, never the delivery APK.

Use only for information you are entitled to capture. Respect privacy and
other apps' terms. No warranty; see GPL-3.0.
