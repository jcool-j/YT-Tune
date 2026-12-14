# WebView integration notes

## Current approach

YT Tune uses Android System WebView supplied by the device. No Chromium or GeckoView runtime is packaged in the APK.

The upstream generated extension page script is injected with AndroidX WebKit's document-start script API, restricted to YouTube origins. The upstream script contains its extension-platform adapter and stores preferences in YouTube-origin local storage.

## Known gaps in this bootstrap

- The upstream download flow creates Blob URLs and clicks an anchor. Android DownloadManager cannot consume Blob URLs, so the Android adapter awaits native saving at both upstream save sites.
- The foreground service and PiP need physical device testing. JavaScript visibility overrides do not guarantee that Android keeps the WebView renderer alive.
- Google sign-in may be blocked by embedded-WebView restrictions. This needs real-device testing and possibly an external authentication flow.
- The upstream code is designed for browser extension APIs and browser tab behavior. This milestone proves document-start injection and basic page rendering only; it does not claim full feature parity.
- The upstream attribution condition requires a prominent credit on every UI screen/window. Keep the persistent attribution banner when changing the UI.

## Security

- Only HTTPS top-level navigation to YouTube and a minimal Google sign-in host allowlist is accepted.
- JavaScript is required for YouTube. Only the four exact YouTube HTTPS origins have a WebMessage listener. Messages require the current main frame and a matching host.
- File and content access are disabled; mixed content is blocked; Safe Browsing is enabled.
- Do not add a broad JavascriptInterface to YouTube. Android documents that such bridges are exposed to all frames of remote content.

## Native UI and validation

Based on the native review patch from b8d4187. The opening overlay lasts four seconds on a fresh launch. The main banner persists through fullscreen and errors. About shows both developers and the bundled licenses. The Android layer has no separate preference store. Third-party cookies are off. Unsupported navigation stays blocked. Direct downloads require Android 10+, an approved HTTPS media origin and confirmation. No cookie or user-agent headers are copied. Redirect handling belongs to DownloadManager. Embedded login and downloads requiring credentials may fail.

Upstream commit 1ac180b16c65041f45248ac5b0a1301eed83b514, extension/main.js, Git blob cdf6d85d8a0879f9c38259ce9afc181a1f12b60f. Run python build.py in a clean upstream checkout. Compare extension/main.js and both license files before replacing the asset. src/features/download.js creates a Blob URL and clicks a temporary anchor. This remains unsupported.

## Device checklist (pending)

Record model, OS, WebView version and results for Android 8, Jelly Star Android 13 and Android 15+. Check Hebrew and English at normal and large text sizes. Cold start, time the credit, rotate, inspect About and close. Play a video, enter fullscreen, check attribution, rotate, back out, lock and return. Test offline retry, renderer exit and process restoration. Check consent, sign-in and switching accounts. Try an external link, a confirmed public HTTPS download, cancellation and a Blob. Verify no app crash or silent download.

## Android 0.2 media integration

Playback runs in the original System WebView. An active player keeps window visibility and starts a mediaPlayback foreground service. Audio focus stays with WebView. A native session supports play, pause and stop, and unplug events pause playback. Closing the activity or losing the renderer ends the session. The PiP button frames the video using temporary styles. Home from fullscreen requests system PiP. Home from normal playback leaves audio running.

The download arrow dispatches the extension download command. The native adapter does not fetch streams. It receives the resulting Blob after upstream processing. Each save requires a foreground confirmation and a fresh token. One 48 KiB block at a time is acknowledged after writing. Native size limit is 2 GiB. Upstream preparation can still exhaust WebView memory. MediaStore on API 29+ publishes after close. API 26–28 uses the system document picker. Navigation, cancellation and timeout discard partial data where the provider permits. No broad storage permission. Direct HTTPS links still use DownloadManager. Keep the app open until the save completes.

Manual checks pending: play then Home, lock/unlock, pause and resume with headset and notification, disconnect headset, test competing audio, enter/exit PiP both ways, rotate and close. Save and play MP3/M4A/MP4, cancel mid-write, check low-space behavior and duplicate filenames. Verify on Jelly Star and another device with a current Android System WebView.
