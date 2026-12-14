# YT Tune — implementation roadmap

This roadmap is the source of truth for project sequencing. Tasks are ordered by dependency and risk, not by visual appeal. Keep each task small enough for a separate agent/PR where possible. Update status and acceptance criteria when work lands.

## Product constraints

1. **No bundled browser engine.** Use Android System WebView provided by the OS.
2. **YouTube-focused.** Do not turn this into a general browser.
3. **Small native layer.** Add dependencies only when required.
4. **Security first.** Remote YouTube content is untrusted; do not grant it unrestricted native access.
5. **Upstream-first.** Reuse upstream extension behavior where practical; do not silently fork or strip licensing/attribution.
6. **Test claims precisely.** CI build success is not proof of runtime behavior. Physical-device tests must name the device/Android version.

## Status legend

- `[x]` Implemented in the current bootstrap (not necessarily fully validated)
- `[~]` Partially implemented or requires validation
- `[ ]` Not implemented
- `[?]` Requires investigation/decision

## Phase 0 — baseline and project hygiene

- [x] Establish Android project and basic WebView Activity.
- [x] Add upstream generated script and license notices.
- [x] Add GitHub Actions debug build.
- [x] Document architecture, constraints, and agent workflow.
- [ ] Add Gradle Wrapper and pin wrapper distribution/checksum.
- [ ] Verify CI build from a clean checkout; fix warnings/errors.
- [x] Add basic unit/instrumentation test scaffolding where it provides real value.

**Exit criteria:** clean checkout builds reproducibly in CI; repository instructions and licensing are clear.

## Phase 1 — make the core YouTube experience reliable

### 1.1 WebView lifecycle and navigation
- [~] Preserve WebView state across Activity recreation.
- [~] Audit host allowlist and redirect behavior; keep only hosts demonstrably needed by YouTube/sign-in/consent.
- [ ] Handle external intents safely (open only explicitly approved schemes/hosts, with user-visible behavior).
- [x] Handle renderer crash/recovery without leaving a dead or blank Activity.
- [ ] Verify orientation changes, process recreation, back navigation, and fullscreen exit.

### 1.2 Upstream script integration
- [~] Inject the generated upstream bundle at document start on supported WebView versions.
- [ ] Verify injection on supported Android System WebView versions and fail visibly/diagnostically when unsupported.
- [ ] Document exact upstream revision, source path, generated build command, and update procedure.
- [ ] Add a repeatable script-sync process that does not overwrite license notices or local integration patches.
- [ ] Check upstream feature settings and storage behavior; avoid inventing a parallel settings system until the integration model is understood.

### 1.3 Login and consent
- [ ] Test Google login on a physical Android device.
- [ ] Document whether embedded WebView authentication is blocked for the current flow.
- [ ] If blocked, implement the smallest supported external-auth/custom-tab handoff and safe return path; do not spoof browser identity to bypass provider policy.
- [ ] Test consent screens and account switching.

**Exit criteria:** YouTube loads consistently, upstream code executes as intended, login/consent behavior is understood, and navigation cannot escape the app's intended scope.

## Phase 2 — native media capabilities

### 2.1 Fullscreen and orientation
- [~] Basic WebChromeClient custom-view handling exists.
- [ ] Test fullscreen video entry/exit, system bars, rotation, and back behavior on Android 13.
- [ ] Handle lifecycle interruptions (incoming call, app switch, screen lock).

### 2.2 Background playback
- [~] Investigate WebView media-session behavior and Android background execution requirements.
- [ ] Design a compliant media-session/foreground-service integration only if WebView's built-in behavior is insufficient.
- [~] Implement notification controls and audio-focus handling if required.
- [ ] Test screen-off, app switch, audio focus loss, Bluetooth headset controls, and process recreation.

### 2.3 Picture-in-Picture
- [~] Check platform/API requirements and YouTube/WebView compatibility.
- [~] Add PiP only after verifying lifecycle and playback callbacks.
- [ ] Test entry/exit, aspect ratio, controls, and behavior on Android 13.

**Exit criteria:** media behavior is stable across lifecycle transitions; no claim of background playback or PiP until tested on-device.

## Phase 3 — downloads and native integration

### 3.1 Regular HTTPS downloads
- [x] Hand off HTTPS downloads to Android DownloadManager.
- [ ] Verify cookies, user-agent, filenames, duplicate names, and failure notifications on device.
- [x] Ensure download URLs and headers cannot be abused to leak session cookies to untrusted hosts.

### 3.2 Blob/data downloads
- [x] Trace the upstream download code path and message payload requirements.
- [x] Implement origin-scoped AndroidX WebKit messaging (not unrestricted JavascriptInterface).
- [~] Validate source origin, main-frame status, message schema, payload size, MIME type, and filename.
- [x] Transfer data in bounded chunks or another memory-safe streaming design; do not base64-copy arbitrarily large files into one JS message.
- [~] Write through MediaStore / supported Android storage APIs and report progress/errors to the UI.
- [ ] Test large files, cancellation, low storage, malformed messages, and hostile cross-origin frames.

**Exit criteria:** both ordinary and Blob download flows work without exposing general native file access to remote content.

## Phase 4 — app UX and settings

- [ ] Define a minimal settings model based on actual upstream capabilities.
- [ ] Add a native settings screen only for settings that cannot be configured reliably in the upstream UI.
- [ ] Persist native preferences using Android DataStore or the smallest suitable platform mechanism; avoid duplicate sources of truth.
- [ ] Decide how native preferences synchronize with YouTube-origin localStorage.
- [x] Add clear error states for unsupported WebView features, network failures, and unavailable downloads.
- [ ] Verify required upstream attribution remains prominent on every screen/window, including settings and dialogs.

**Exit criteria:** users can understand and configure supported behavior without adding unnecessary UI or duplicating upstream functionality.

## Phase 5 — hardening, QA, and release

- [~] Add automated tests for host validation, download message validation, and other security-critical pure logic.
- [x] Add a documented manual QA checklist for Android 8+ baseline and current Android versions.
- [ ] Test on the target device: Unihertz Jelly Star, Android 13.
- [ ] Measure APK size and startup/memory overhead; remove unnecessary dependencies/assets.
- [ ] Review permissions, exported components, cleartext traffic, WebView settings, and release shrinker behavior.
- [ ] Decide release signing and secret handling; never commit keystores or passwords.
- [ ] Add versioning, changelog, and release workflow after debug CI is stable.
- [ ] Publish a clear known-limitations list.

**Release gate:** all security-critical tests pass; core playback/login/download behavior is validated on-device; third-party notices are correct; release artifact is signed reproducibly without committing credentials.

## Suggested independent work packages

To reduce merge conflicts, agents should take one package at a time and coordinate file ownership:

| Work package | Suggested owner files | Depends on |
|---|---|---|
| Gradle wrapper + CI cleanup | `gradle/**`, wrapper files, `.github/workflows/**` | None |
| WebView navigation/lifecycle audit | `MainActivity.kt`, focused tests, integration notes | None |
| Upstream provenance/sync tooling | `tools/**`, `third_party/**`, integration notes | Upstream revision identified |
| Blob download bridge | dedicated download bridge classes, JS adapter, tests | Security design agreed |
| Background media/PiP | dedicated media/lifecycle classes, manifest | Core WebView lifecycle stable |
| Settings UX | dedicated settings classes/resources | Upstream settings audit |

Do not have two agents edit `MainActivity.kt` concurrently. Extract platform features into focused classes before parallelizing work that would otherwise touch that file.

## Decision log

- **Runtime:** Android System WebView, not a bundled engine, to minimize APK size and avoid maintaining a browser runtime.
- **Initial URL:** YouTube mobile site.
- **Native bridge:** no broad `addJavascriptInterface`; use origin-scoped messaging with strict validation if a native bridge becomes necessary.
- **Authentication:** do not bypass Google's embedded-WebView restrictions; use a supported external flow if required.
- **Current milestone:** bootstrap only. Full upstream extension compatibility has not yet been demonstrated.
