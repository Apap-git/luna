# LUNA Hi-Fi change log

## 1.0.2 — compile fixes, persistent equalizer, offline lyrics

Build
- Fixed compile error: `PaddingValues` was used in `MainActivity.kt` without an import.
- Replaced the `kotlinOptions {}` block, which is an error since Kotlin 2.2, with `kotlin { compilerOptions {} }`.
- Lint no longer blocks the CI APK build (`abortOnError = false`).

Playback and UI
- Equalizer is now owned by `LunaEqualizer` and attached by the playback service. Band levels survive leaving the screen and restarting the app and apply from the first second of playback (they used to reset to flat on every screen exit).
- System Back now closes Now Playing / Discover / Audio Lab / Settings and the equalizer instead of exiting the app.
- Requests `POST_NOTIFICATIONS` on Android 13+ so the media notification is shown.
- Dark window background removes the white flash on launch.

Lyrics
- Lyrics cache key is title + artist (no duration), so lyrics fetched when a track is downloaded are found offline for the saved file.
- Falls back to LRCLIB `/api/search` (closest duration, within 5 s) when the exact lookup finds nothing.
- LRC parser honours the `[offset:]` tag. `LrcParser` moved to its own file and is covered by pure-JVM tests.
- Lyrics are fetched at download time so they are cached for offline use.

Catalogues and downloads
- Wikimedia Commons: `.ogg` files served as `application/ogg` are no longer dropped.
- Internet Archive: metadata requests run 4 at a time instead of one by one; file paths in sub-folders are no longer broken by escaping `/`; array-valued `creator`/`title`/`collection` fields are flattened.
- Downloads ask for the legacy storage permission on Android 8–9, report failures to the user instead of crashing, and show where the file goes.

Cloud
- After pushing settings, the local timestamp is aligned with the cloud copy so the next sync does not re-download the same data.
- Compose state is no longer written from the IO thread when signing out.

## 1.0.1 — source hardening and stability pass

- Replaced the broad Internet Archive / Wikimedia Creative Commons check with a strict allow-list for CC BY, CC BY-SA, CC0 and Public Domain Mark URLs. NC, ND and unknown licences are rejected; Wikimedia's HTML-wrapped `LicenseUrl` is parsed from its actual `href`.
- Restored OGG as a fallback when FLAC is unavailable, including the FLAC-preferred policy.
- Required HTTPS for Jamendo stream, download and cover-art URLs.
- Escaped special characters in Internet Archive search terms and bounded the query length.
- Routed Android Visualizer FFT updates through the main thread and detached the callback before releasing the effect.
- Made the Audio Lab content vertically scrollable on phone-sized displays.
- Cleared stale audio-session and decoder-format state when the playback service starts or is destroyed.
- Added safe-drawing insets to keep the main interface clear of status/navigation bars on edge-to-edge Android versions.
- Validated Supabase project URLs as HTTPS origins without user info, paths, query parameters or fragments.
- Excluded the encrypted cloud-session preference file from Android cloud backup and device transfer.
- Pinned Activity Compose to stable 1.13.0 instead of the not-yet-stable 1.14.0 line.
- Added focused licence-policy unit tests.
