# Instructions for coding agents

Read this file and `README.md`, `ROADMAP.md`, and `INTEGRATION_NOTES.md` before changing code.

## Mission

Build YT Tune as a small Android app focused on YouTube. The app must reuse the Android System WebView already on the device. Do not add Chromium, GeckoView, or another browser runtime. Keep the native code and dependency graph small.

## Before starting a task

1. Read the relevant roadmap section and inspect the current implementation; do not assume the roadmap's unchecked items are still accurate.
2. Check open pull requests/issues and coordinate file ownership. Do not work on the same files as another agent without explicit coordination.
3. State the exact task, expected files, risks, and acceptance criteria in the branch/PR description.
4. Identify whether the task depends on upstream `youtube-premium` behavior. Inspect the upstream source and current bundled asset rather than guessing.

## Non-negotiable constraints

- Do not bundle a browser engine.
- Do not broaden the app into a general-purpose browser.
- Treat all remote web content as untrusted.
- Do not expose an unrestricted `addJavascriptInterface` to YouTube or third-party frames.
- For native messaging, use origin-scoped AndroidX WebKit APIs where possible. Validate origin, main-frame status, schema, payload size, and authorization for every operation.
- Do not disable Safe Browsing, TLS checks, mixed-content protections, or file/content access restrictions to make a feature work.
- Do not spoof user agents or bypass Google/provider authentication policy. Use supported authentication flows.
- Do not put secrets, signing keys, tokens, or credentials in source control.
- Preserve upstream copyright/license notices and required prominent attribution on every screen/window.
- Do not claim that a feature works unless the relevant tests were run. Distinguish CI build validation from physical-device validation.

## Implementation practices

- Prefer small focused classes over adding unrelated responsibilities to `MainActivity`.
- Avoid new dependencies unless their benefit is concrete and documented, including APK-size impact.
- Keep Java/Kotlin target compatibility and SDK settings consistent with the existing project unless a deliberate migration is documented.
- Use lifecycle-aware APIs and handle Activity recreation, process death, renderer termination, and cancellation.
- Bound memory use. Do not move large media files through one base64 string or unbounded JavaScript message.
- Add tests for security-critical parsing/validation logic.
- Update `ROADMAP.md` checkboxes and `INTEGRATION_NOTES.md` when behavior, architecture, limitations, or test coverage changes.

## Build and verification

Run from repository root:

```bash
gradle --no-daemon assembleDebug
```

If tests exist, run the relevant test tasks and report their exact commands/results. Do not report a successful build if it was not executed. For device-dependent features, list the Android version, device, WebView version if known, and manual steps performed.

## Pull request requirements

Every PR should include:

- What changed and why.
- Roadmap task(s) addressed.
- Security/privacy implications, especially any WebView/native boundary changes.
- Dependencies added/removed and expected APK-size impact.
- Build/test commands and actual results.
- Device testing performed or explicitly not performed.
- Remaining limitations.

Keep PRs focused and avoid unrelated formatting/refactoring. Do not push directly to `main`.
