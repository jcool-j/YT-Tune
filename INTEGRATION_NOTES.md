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
