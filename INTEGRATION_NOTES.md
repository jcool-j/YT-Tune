# WebView integration notes

## Current approach

YT Tune uses Android System WebView supplied by the device. No Chromium or GeckoView runtime is packaged in the APK.

The upstream generated extension page script is injected with AndroidX WebKit's document-start script API, restricted to YouTube origins. The upstream script contains its extension-platform adapter and stores preferences in YouTube-origin local storage.

## Known gaps in this bootstrap

- The upstream download flow creates Blob URLs and clicks an anchor. Android DownloadManager cannot consume Blob URLs, so native download hand-off is not implemented yet.
- Background playback and PiP still need explicit Android lifecycle, media-session and platform testing. JavaScript visibility overrides do not guarantee that Android keeps the WebView renderer alive.
- Google sign-in may be blocked by embedded-WebView restrictions. This needs real-device testing and possibly an external authentication flow.
- The upstream code is designed for browser extension APIs and browser tab behavior. This milestone proves document-start injection and basic page rendering only; it does not claim full feature parity.
- The upstream attribution condition requires a prominent credit on every UI screen/window. Keep the persistent attribution banner when changing the UI.

## Security

- Only HTTPS top-level navigation to YouTube and a minimal Google sign-in host allowlist is accepted.
- JavaScript is required for YouTube. No JavaScript-to-native bridge is exposed to remote page content.
- File and content access are disabled; mixed content is blocked; Safe Browsing is enabled.
- Do not add a broad JavascriptInterface to YouTube. Android documents that such bridges are exposed to all frames of remote content.

## Native UI and validation

Based on the native review patch from b8d4187. The opening overlay lasts four seconds on a fresh launch. The main banner persists through fullscreen and errors. About shows both developers and the bundled licenses. The Android layer has no separate preference store. Third-party cookies are off. Unsupported navigation stays blocked. Direct downloads require Android 10+, an approved HTTPS media origin and confirmation. No cookie or user-agent headers are copied. Redirect handling belongs to DownloadManager. Embedded login and downloads requiring credentials may fail.

Upstream commit 1ac180b16c65041f45248ac5b0a1301eed83b514, extension/main.js, Git blob cdf6d85d8a0879f9c38259ce9afc181a1f12b60f. Run python build.py in a clean upstream checkout. Compare extension/main.js and both license files before replacing the asset. src/features/download.js creates a Blob URL and clicks a temporary anchor. This remains unsupported.

## Device checklist (pending)

Record model, OS, WebView version and results for Android 8, Jelly Star Android 13 and Android 15+. Check Hebrew and English at normal and large text sizes. Cold start, time the credit, rotate, inspect About and close. Play a video, enter fullscreen, check attribution, rotate, back out, lock and return. Test offline retry, renderer exit and process restoration. Check consent, sign-in and switching accounts. Try an external link, a confirmed public HTTPS download, cancellation and a Blob. Verify no app crash or silent download.
