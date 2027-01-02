# LUNA Hi-Fi — Android project

Native Android music player written in Kotlin, using Jetpack Compose and AndroidX Media3 / ExoPlayer.

## Product choices in this build

- **Sources:** all currently integrated catalogues enabled by default.
- **Account:** hybrid mode. The app includes Supabase email/password sign-up and login, token refresh, encrypted session storage using Android Keystore, and settings synchronization.
- **Quality:** selectable per track, FLAC when available, or best available source format.
- **Audio Lab:** enabled by default.

## Implemented

### Local player
- Android MediaStore local music library and search.
- Album art from MediaStore.
- Play/pause, previous/next, seek, shuffle and repeat.
- Background playback through `MediaSessionService`, Android media notification and headset controls.

### Open music discovery
- Adapter interface `MusicCatalogSource` for extending the catalogue without rewriting the screen.
- Jamendo search and in-app streaming. Requires a Jamendo `client_id`, entered in Settings and stored locally, or injected at build time as `JAMENDO_CLIENT_ID`.
- Optional AcoustID recognition fallback: requires the developer application key (`ACOUSTID_API_KEY`) at build time and each user's personal AcoustID User Key in Settings. The user key is encrypted locally with Android Keystore and is not included in cloud settings sync.
- Jamendo format negotiation: FLAC, OGG and MP3 VBR are requested separately and merged by track ID. The selected policy determines whether LUNA asks for a format or automatically prefers the best available variant.
- Internet Archive and Wikimedia Commons results are filtered through a conservative licence allow-list: CC BY, CC BY-SA, CC0 and the Creative Commons Public Domain Mark. CC licences with NC or ND restrictions are rejected. The licence URL is shown. Catalogue metadata is user-supplied and this filter is a technical safeguard, not a legal guarantee; review each item before reuse.
- Wikimedia Commons audio search, filtered to explicit CC BY, CC BY-SA, CC0 or public-domain metadata. Author/attribution and licence URL are shown.
- Playback occurs inside LUNA, without opening a browser.
- Downloads use Android `DownloadManager` and are saved under `Music/LUNA/` only when the selected variant exposes a download URL permitted by its source.
- The app does not claim to integrate every website on the internet. Each catalogue requires a compatible API and suitable rights to stream/download.

### Lyrics
- LRCLIB lookup using title, artist, album and duration to reduce wrong-version matches.
- Parses multi-timestamp LRC lines and highlights the active line against Media3 playback position.
- Tap a lyric line to seek to that timestamp.
- Plain lyrics are shown if synchronized LRC is unavailable.
- Retrieved lyrics are cached inside app storage (keyed by title + artist) and remain available offline after the first successful lookup. Lyrics are also fetched automatically when a track is downloaded.
- If the exact LRCLIB lookup fails, the closest-duration search result is used. `[offset:]` tags in LRC files are honoured.

### Audio Lab
- System/device Equalizer where the phone exposes a compatible audio effect. It is attached by the playback service, applied from the start of playback and its band levels are saved between sessions.
- Live FFT spectrum for the current LUNA audio session using Android `Visualizer`; callback data is marshalled to the main thread and the capture listener is detached when the screen closes.
- Decoder input format, codec, sample rate, channel count and reported bitrate when Media3 provides them.
- Android's `RECORD_AUDIO` permission is requested only when enabling the spectrum capture. This is used by `Visualizer` for the app's audio session; LUNA does not implement microphone recording.
- Format information describes the decoder input. It is not proof of bit-perfect output or the DAC's final sample rate; Android DSP, Bluetooth and device audio routing may change the signal.

### Account / settings
- Hybrid account mode selected by default.
- Local profile name, quality policy, source enable/disable switches and Jamendo client ID are persisted using app preferences. The personal AcoustID User Key is stored separately as encrypted local data and is not synced.
- Supabase Auth supports account creation, sign-in, refresh-token renewal and sign-out.
- Session tokens are encrypted with an AES/GCM key held by Android Keystore. The app stores only the public/publishable project key, not the Supabase `service_role` key.
- Cloud sync currently covers the profile name, quality policy, Audio Lab setting and catalogue switches. A timestamp-based last-write-wins rule resolves simple settings conflicts.
- Audio files, local paths, listening history and playlists are not uploaded. Playlist/favourites sync is a later feature, not claimed as implemented.
- To configure cloud: follow `backend/README.md`, paste the HTTPS Project URL and publishable/anon key into Settings, create an account/sign in, run `backend/supabase_schema.sql` in the Supabase SQL Editor and tap **СИНХРОНИЗИРОВАТЬ НАСТРОЙКИ**. Never use the `service_role` key inside the Android app.

## Not implemented yet

- Remote playlist/favourites sync and multi-device conflict resolution for playlist contents (only preference sync is implemented at this stage).
- Additional catalogue adapters beyond Jamendo, Internet Archive and Wikimedia Commons. More can be added through `MusicCatalogSource`.
- Click-through album detail pages and complete album-track navigation.
- Persistent playlist editor, tag editor and ReplayGain scanner.
- Saving sidecar `.lrc` files beside arbitrary music files. Lyrics are cached in app-private storage for offline access instead.
- Verified bit-perfect USB DAC output, forced 24-bit/192 kHz output or automatic sample-rate switching.
- Production build signing, automated device QA and Play Store packaging.

## Build an APK

Requirements: Android Studio, Android SDK Platform 36, Build-Tools and JDK 17+.

The included `gradlew` / `gradlew.bat` scripts bootstrap Gradle 8.13 into the user's Gradle cache. On a machine with internet access, run from the project root:

```bash
./gradlew assembleDebug
```

On Windows run `gradlew.bat assembleDebug`. Then open the `LunaHiFi` folder in Android Studio, allow dependency sync, and use **Build → Build Bundle(s) / APK(s) → Build APK(s)**. The debug APK should be at `app/build/outputs/apk/debug/app-debug.apk`.

There is also a GitHub Actions workflow at `.github/workflows/android-debug.yml`. After placing the project in a GitHub repository, push to `main`/`master` or manually start **Build Android debug APK** from the Actions tab; the compiled debug APK is uploaded as a workflow artifact.

## Validation status

- Source configuration: Android Gradle Plugin 8.11.1, Gradle 8.13, Kotlin 2.2.20, compile/target SDK 36, JDK 17+.
- The Activity Compose dependency is pinned to 1.11.0.
- Full builds (unit tests, lint, debug APK) run in GitHub Actions; 1.0.24 was built there.
- Unit tests cover the pure logic: LRC parser, lyric timing and style, lyricsfile, track-name fixes, colour maths and the licence policy.
- Without an Android SDK, Android-dependent files can only be checked partially, so the Actions run is the final verdict for each new version.


### API key setup for Jamendo and sound recognition

1. **Jamendo:** create an account at https://devportal.jamendo.com/, create an application and copy its `client_id`. The default read-only plan is enough for catalogue search. Enter it in LUNA under Settings → Music Sources → “Свой Jamendo client_id”. Alternatively, add a GitHub Actions repository secret named `JAMENDO_CLIENT_ID` to embed the ID at build time. The ID is still visible inside the distributed APK, so it is an application identifier, not a password.
2. **AcoustID application key:** register your LUNA application at https://acoustid.org/ and add its application key as a GitHub Actions repository secret named `ACOUSTID_API_KEY`. The workflow already passes this secret to Gradle. For local builds, provide the same name as an environment variable before running `gradle assembleDebug`.
3. **AcoustID personal user key:** sign in at https://acoustid.org/, open your API key page at https://acoustid.org/api-key, copy your personal key and paste it into Settings → “Личный AcoustID User API key” in LUNA. Do not put this user key in GitHub, source code, `build.gradle.kts` or the APK. From 1 January 2027, AcoustID requires this user key on lookup requests.
4. After entering the user key, tap “Повторить поиск по звуку”. LUNA first tries its catalogue metadata sources; if they do not produce a confident match, it generates a Chromaprint fingerprint and asks AcoustID. Low-confidence results are not silently applied.

The public AcoustID service is documented as non-commercial; confirm its terms before using it in a commercial release. It also asks applications to stay within roughly three requests per second per user.

In GitHub, add repository secrets from the repository page: **Settings → Secrets and variables → Actions → New repository secret**. Add `ACOUSTID_API_KEY`; add `JAMENDO_CLIENT_ID` only if you want to embed that ID in the APK rather than enter it on the phone.

## API references

- Jamendo tracks API: https://developer.jamendo.com/v3.0/tracks
- Internet Archive metadata/search: https://archive.org/metadata/ and https://archive.org/advancedsearch.php
- Wikimedia Commons API: https://www.mediawiki.org/wiki/API:Imageinfo and https://commons.wikimedia.org/w/api.php
- LRCLIB API: https://lrclib.net/docs
- Android Media3 `AnalyticsListener`: https://developer.android.com/reference/androidx/media3/exoplayer/analytics/AnalyticsListener
- Android `Visualizer`: https://developer.android.com/reference/android/media/audiofx/Visualizer
- Supabase password Auth: https://supabase.com/docs/guides/auth/passwords
- Supabase Row Level Security: https://supabase.com/docs/guides/database/postgres/row-level-security
- Supabase REST upsert: https://supabase.com/docs/reference/javascript/upsert

LRCLIB requests include a client-identifying User-Agent. A rate-limit response is surfaced to the user instead of silently retrying in a tight loop.
