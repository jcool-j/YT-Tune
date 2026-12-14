# YT Tune

**A lightweight Android YouTube client that adds the `youtube-premium` extension experience to YouTube without bundling a browser engine.**

YT Tune is an Android application built around the **Android System WebView already installed on the device**. It loads YouTube and injects the upstream `tsoolgee/youtube-premium` extension bundle at document start. The project deliberately avoids embedding Chromium, GeckoView, or a second browser runtime so the APK and maintenance burden stay small.

> **Project status: early prototype / integration work in progress.** The current branch contains the first WebView shell and script-injection bootstrap. It is not yet a complete replacement for the upstream browser-extension experience.

## Goals

- Provide a focused Android app for YouTube, rather than a general-purpose browser.
- Reuse Android System WebView; do not package another browser engine.
- Integrate upstream `youtube-premium` functionality while keeping its attribution and license requirements.
- Keep the native layer small and expose as little privileged functionality to web content as possible.
- Make builds reproducible through GitHub Actions.
- Track remaining work as small, testable tasks that can be assigned to independent coding agents.

## Non-goals

- Building or maintaining a browser engine.
- Supporting arbitrary websites or general-purpose tab browsing.
- Reimplementing upstream extension features without first checking whether the upstream project already provides them.
- Adding large dependencies unless a concrete requirement justifies their APK-size and maintenance cost.

## Current implementation

| Area | Current state |
|---|---|
| Android shell | Hebrew/English toolbar, retry panel, four-second launch credits, About with both developers and licenses |
| Web runtime | Android System WebView; no bundled browser engine |
| Start page | `https://m.youtube.com/` |
| Upstream integration | Bundled generated script injected at document start when supported |
| Navigation | HTTPS allowlist for YouTube and selected Google sign-in hosts |
| Media | Basic WebView media playback and fullscreen custom-view handling |
| Downloads | Confirmed HTTPS downloads from approved media hosts via DownloadManager on Android 10+, without forwarded cookies |
| Blob/data downloads | MP4, M4A, MP3 and WebM via user-confirmed chunked saves |
| Background playback | Media foreground service and notification controls, device validation pending |
| Picture-in-Picture | Toolbar button or Home from fullscreen when playing on supported devices |
| Sign-in | Needs real-device validation; embedded WebView OAuth restrictions may apply |
| Settings UI | Not implemented |
| Automated tests | Run gradle testDebugUnitTest for navigation and download policy tests |

See [INTEGRATION_NOTES.md](INTEGRATION_NOTES.md) for implementation constraints and [ROADMAP.md](ROADMAP.md) for prioritized work.

## Build

### Requirements

- Android Studio with Android SDK Platform 35, or
- JDK 17 and Gradle 8.11.1, with Android SDK Platform 35 and Build Tools installed.

### Debug APK

From the repository root:

```bash
gradle --no-daemon assembleDebug
```

Output:

```
app/build/outputs/apk/debug/app-debug.apk
```

The GitHub Actions workflow builds this APK for pushes to `main` and `feature/**`, pull requests, and manual dispatch. CI artifacts are test builds, not signed production releases.

## Repository map

```
app/
  src/main/
    assets/youtube-premium.js     # Upstream generated extension bundle
    java/.../MainActivity.kt      # Native WebView shell and platform integration
    AndroidManifest.xml
third_party/youtube-premium/     # Upstream license files
.github/workflows/android.yml    # Debug build CI
INTEGRATION_NOTES.md             # Architecture, security and known gaps
ROADMAP.md                       # Prioritized implementation plan
AGENTS.md                        # Instructions for coding agents
THIRD_PARTY_NOTICES.md           # Third-party attribution and license notices
```

## Working with the upstream project

The integrated script originates from [tsoolgee/youtube-premium](https://github.com/tsoolgee/youtube-premium). Review its upstream source and license before changing, regenerating, or replacing the bundled asset. Preserve all required notices and the prominent attribution in every app screen/window. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## Security model

The WebView displays remote, mutable web content. Treat all content and messages originating from it as untrusted.

- Keep top-level navigation restricted to the minimum required HTTPS hosts.
- Do not expose a broad `addJavascriptInterface` bridge to YouTube pages.
- If native messaging is required, prefer AndroidX WebKit's origin-scoped web message APIs; validate source origin, main-frame status, message schema, size, and operation authorization.
- Keep file/content access disabled and mixed content blocked unless a documented feature requires a narrowly scoped exception.
- Never put secrets, tokens, or privileged operations in injected JavaScript.
- Security-sensitive changes require tests and an explanation in the PR.

## How to contribute

1. Read [AGENTS.md](AGENTS.md) before making changes.
2. Read the relevant section of [ROADMAP.md](ROADMAP.md) and claim one task in its GitHub issue/PR discussion before editing overlapping files.
3. Work on a dedicated branch; do not push directly to `main`.
4. Keep changes focused. Avoid combining unrelated roadmap items in one PR.
5. Run the debug build and relevant tests; report exactly what was and was not tested.
6. Update the roadmap and integration notes when implementation status or architecture changes.
7. Preserve upstream licensing and attribution requirements.

## License

The repository's own licensing and third-party components are documented in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and the relevant license files. Do not assume the upstream bundle has the same license as the native Android code.

## Android 0.2.0 debug build

[Download the tested build archive from GitHub Actions](https://github.com/jcool-j/YT-Tune/actions/runs/49390448439/artifacts/16808567761) while retained by GitHub. Extract `app-debug.apk` before installing. The APK from commit `4addeef` has SHA-256 `8380c87f7b723b9035f072cd3c222fc36a06195d398e93c0f43d6468b78c5ede`. CI debug signing keys can differ between builds.

### Media adapter checks

Run from the repository root using Node.js 22 or newer. No npm install is needed.

```sh
node tools/tests/picture-in-picture.cjs
node tools/tests/media-transfer.cjs
```

The checks simulate video selection, floating layout cleanup, frame isolation, playback commands, chunk acknowledgements and cancellation. For physical device checks see [the integration notes](INTEGRATION_NOTES.md).
