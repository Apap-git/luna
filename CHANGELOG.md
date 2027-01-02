# LUNA Hi-Fi change log

## 1.0.33 — Jamendo and AcoustID credentials

- Fixed the Jamendo tracks API filter parameter (`type`, not `track_type`) so single tracks can be included alongside album tracks.
- Added the personal AcoustID User Key field to Settings. It is encrypted locally with Android Keystore and excluded from Android backup and cloud settings sync.
- AcoustID lookup now sends the application and user keys in the documented HTTP headers, rather than exposing them in the request URL. User keys have been required for lookups since 1 January 2027.
- Sound recognition now runs as the final fallback whenever catalogue matching does not produce a confident result, rather than only when local tags look garbled.
- Added a retry button for the automatic title / cover queue after credentials are entered.
- The AcoustID application key remains a build-time `ACOUSTID_API_KEY` setting; Jamendo `client_id` can be entered in Settings or supplied to the build.

## 1.0.29 — track menu and a second player page

- The track menu is a LUNA-style bottom sheet with cover, title and lime icons; the button is three dots in a circle.
- The rename dialog uses the player colours.
- Swipe the cover left to see “Звук под микроскопом” (decoder format); two lime dots flow with the finger.
- That card moved out of Audio Lab; the spectrum and equalizer stay there.

## 1.0.28 — sorting and lossless badges

- Sort the library by date added, title, artist, album or length; tap the arrow to reverse. The choice is remembered.
- Tracks without an artist or album go last when sorting by them.
- The format is shown only for lossless files (FLAC, WAV, DSD, ALAC, AIFF), as a lime badge.

## 1.0.27 — more room for music

- Lower header: smaller logo, tighter spacing; the tab row sits higher.
- Explanatory texts removed from the library, Discover, Settings, the equalizer and the lyrics view (Audio Lab is unchanged).
- A partial catalogue failure in Discover is one short line with the source names.
- The “перевод Google” attribution moved to the end of the translated lyrics.

## 1.0.26 — lyric colours

- The translation of a sung line keeps the chosen colour instead of turning grey.
- The next line is no longer pre-tinted: every upcoming line has the same grey.
- Fixed a brief grey flash on a line right after it was sung.
- The unsung words of the current line now fade from grey into the pale tint.

## 1.0.25 — MainActivity split into files

No behaviour or look changes: code was only moved.
- `MainActivity.kt` now holds the activity, `LunaApp` and the permission helpers.
- Screens: `LibraryScreen.kt`, `NowPlayingScreen.kt`, `EqualizerScreen.kt`, `MiniPlayer.kt`, `PlayerAmbient.kt`.
- Shared code: `LunaTheme.kt`, `CommonUi.kt`, `PlayerModels.kt`, `ScreenTransitions.kt`.
- Declarations that are now used across files changed from `private` to `internal`.

## 1.0.19 — AMOLED black and a lyric colour wheel

AMOLED black (Settings → ЭКРАН)
- New switch. The app background becomes pure `#000000` (pixels off), panels and the mini-player almost black, the cover glow on the player is switched off completely. Applies at once and is remembered; it is read before the first frame on the next launch. System bars and the window background follow.
- All background and panel colours now come from one place, `LunaPalette` in `LunaColors.kt`, instead of being repeated in eight files.

Lyric colour
- A small rainbow dot next to `Aa` (visible with lyrics on) shows the current colour. Tap it and the picker grows out of the dot on a spring; tap outside, ГОТОВО or Back to fold it away.
- Hue ring with the colour code in the middle (tap the code to copy it), saturation and brightness sliders with gradient tracks, a HEX field for typing a code, and a white reset.
- The sung words take the chosen colour, unsung words the same colour at 40%, other lines stay grey. Colours too dark to read on black are lifted just enough (`ColorMath.ensureReadable`).
- "NOW PLAYING" is hidden while lyrics are on, to make room in the top row.

Tests: `ColorMathTest` (5), `LyricStyleTest` +2.

## 1.0.18 — motion, step 6: splash screen and micro-motion

Splash (`LunaSplash.kt`)
- The LUNA mark (the same shapes as the launcher icon) assembles on launch: the letter fades and springs in, the three equaliser bars grow one after another, the name closes up from wide letter spacing, then everything dissolves into the app. About 1.7 s; tap to skip. Shown once per launch (not again after rotating the screen).

Micro-motion (`Micromotion.kt`)
- Spring press: buttons of the player, mini-player, tabs and library rows squeeze on touch and bounce back. Even a very quick tap gets a visible dip.
- Play/pause is one shape that morphs between a triangle and two bars instead of swapping icons.
- The mini-player cover spins up like a record and coasts to a stop on pause (about 1.6 s) instead of freezing. The frame loop ends when the speed reaches zero.
- Library rows cascade in the first time the list appears in a launch, and move/fade smoothly while you search (`animateItem`).

## 1.0.17 — motion, step 5: particle-cloud spectrum and wavy seek bar

Spectrum as a cloud of dots (Audio Lab)
- New `SpectrumDots.kt`. The bars are replaced by three layered, wavy ribbons of white dots. Along the width the ribbon height follows the level of the 32 spectrum bands (bass on the left, treble on the right), blended smoothly between bands so the crest is a curve, not 32 steps. Ribbons get thicker where it is louder, dots are brighter in the middle of a ribbon and sparser at its edges, and a slow constant sway keeps the cloud alive in silence.
- Speed: dot positions/sizes are random but computed once; per frame dots are sorted into 8 pre-allocated buckets (4 brightnesses x 2 sizes) and each bucket is one `drawPoints` call, with no per-dot objects.
- One knob for the load: `SPECTRUM_DOT_COUNT` (1800 by default). If it stutters, lower it first. `SPECTRUM_AS_DOTS = false` in `AudioLabScreen.kt` brings the old bars back. The dot colour is `SpectrumDotColor` (white; `LunaAccent` for lime dots).

Wavy seek bar (Now Playing)
- New `WavySeekBar.kt`, replacing the Material `Slider` on the player screen. Played part: a flowing sine wave (tapering to flat at both ends); remaining part: a straight line; thumb: a vertical pill that gets thinner while touched. While playing the wave runs; on pause or while dragging it flattens on a spring.
- The thumb moves every frame (`rememberSmoothPosition`) instead of jumping every ~450 ms. After a seek it stays where you let go until the player reports the new position, so it no longer snaps back for a moment.
- Tap-to-seek and drag work like the old Slider; a cancelled drag counts as a release, so the time label never gets stuck.
- Drawn by hand on a Canvas: stable Material 3 has no wavy slider, and the experimental Expressive components are tied to the library version, which is pinned.

## 1.0.16 — motion, step 4: big bold lyrics and the "Aa" style panel

Typography
- Lyrics are now big and heavy by default: 26 sp, weight 800, line height x1.3, aligned to the left edge (`LyricStyle` defaults). The active line grows by 6% around the edge the text is aligned to, so left-aligned text does not drift sideways.

"Aa" panel (opens from the new `Aa` button next to LYRICS while lyrics are shown)
- Size 16..40 sp, line height x1.0..1.9, letter spacing -0.02..0.08 em, weight 300..800 in steps of 100 (each button is written in its own weight, so you see what you get), alignment left / centre / right, and a reset button.
- Motion: the panel takes the place of the player controls (title, seek bar, buttons) — they fold away while the panel slides up on a spring, and swap back when you tap ГОТОВО or press Back (Back closes the panel first, then the player). The lyrics stay above it and re-centre on the active line once the list stops resizing.
- Lyrics react live and smoothly: size, weight, line height and letter spacing ease over 200 ms as you drag a slider; changing alignment cross-fades.
- Chips blend their colours when selected.
- The style is saved on the phone (`AppPreferences.lyricStyle`) and applies to every track. It is local only: it is not part of the cloud snapshot and does not touch `last_local_change`.

Code
- New: `LyricStyle.kt` (model and allowed ranges, pure Kotlin, tested). `LyricsView.kt` now has `LyricStylePanel`, `LyricLineView` takes `style`. Tests: `LyricStyleTest` (4).
- The re-centring effect now waits until the list height is stable for 3 frames instead of a fixed two frames, so it also works while the panel is animating.

## 1.0.15 — motion, step 3: word-by-word lyrics

Lyrics
- Words of the active line are filled one by one with a soft wipe (white over a pale copy of the word), driven by frame-accurate playback time. When the last word of a line is finished the highlight moves on; with real word timings it never leaves a line while its last word is still being sung (`LyricTiming.activeLine`).
- Where the word times come from:
  - LRCLIB only has a start time per line, so word times are estimated (`LyricTiming`): the line's time is shared between its words by their length, with two guards: words are never stretched across a long pause (at most 140 ms per character) and never run into the next line (they use at most 94% of the gap).
  - If an LRC contains word tags (enhanced LRC, `[00:12.00]<00:12.00>Hello <00:12.50>world <00:13.10>`), `LrcParser` reads them (`LyricWord`, `LyricLine.words`) and they are used as they are. Syllable tags are merged into words, `[offset:]` applies to word times too. No online source of word timings is wired in yet.
- All lines are drawn the same way (words in a wrapping row), so a line that becomes active does not re-wrap. The active line grows smoothly by scale instead of switching font size, neighbours are slightly dimmed, far lines more. This removes the jump the old 16sp to 21sp switch caused.
- Tapping a line seeks to it and moves the lyrics immediately, without waiting for the player's next report.

Smooth position
- `rememberSmoothPosition`: the player reports its position every ~450 ms, so a word fill would crawl in steps. Now, while playing, the position advances every screen frame from the phone clock and each player report is used to correct it (big difference: take it at once; small: pull a quarter of the way, so no visible backward jumps). It is read only inside draw code and `derivedStateOf`, so the screen is not recomposed every frame.

Code
- New files: `LyricTiming.kt` (pure Kotlin), `LyricsView.kt` (UI). `LrcParser.kt` extended; `LyricLine(timeMs, text)` still works as before (`words` defaults to empty).
- Tests: `LrcParserTest` +6, new `LyricTimingTest` (11). Existing tests unchanged.

## 1.0.14 — motion, step 2: flying cover and ambient player background

Flying cover (shared element)
- The cover in the floating mini-player and the big cover on the Now Playing screen are now one shared element (`Modifier.sharedElement`, key `luna-cover`, inside a `SharedTransitionLayout` that wraps the whole app). Opening the player makes the cover fly out of the capsule and grow, closing it flies back.
- The cover shape follows its size (`CoverMorphShape`): a circle at capsule size, a rounded square at full size, with the corner radius changing smoothly mid-flight.
- The mini-player now leaves by fading only (no slide down), so the flight starts from where the capsule really is.
- If the lyrics view is open there is no big cover, so there is nothing to fly to and the capsule just fades as before.

Ambient background of the player
- New `PlayerAmbient`: blurred cover, a soft glow in the cover's main colour that drifts very slowly, and a fade to the app background towards the bottom. Track changes cross-fade both the picture and the colour.
- The main colour is picked without any new library: the cover is shrunk to 48x48, grey and dark pixels are dropped, the rest is split into 12 hue buckets weighted by saturation * brightness, the heaviest bucket wins and is nudged into a pleasant saturation/brightness range. Grey covers get a calm neutral glow.
- The blur (`Modifier.blur`) needs Android 12+, below that only the glow is drawn. The blurred picture is a tiny 192 px copy, so it is cheap.
- The header becomes transparent over the player so the glow is one continuous background.
- The lime accent of buttons and sliders is unchanged.

## 1.0.13 — motion, step 1: accent colour and screen transitions

Colour
- The lime accent is now a single constant, `LunaAccent` in `LunaColors.kt`, and is two tones darker: `#B8F045` (was `#C7F36B`). Library, Discover, Audio Lab, Settings and the theme all read it from there.
- The launcher icon and `android:colorAccent` use the same colour (they live in XML, so they are changed by hand: `res/drawable/ic_launcher_foreground.xml`, `res/values/styles.xml`).

Motion
- Screens no longer switch with a bare if/else. `AnimatedContent` drives the change: tabs slide in from the side you are moving towards (by tab order), Now Playing rises from the bottom and sinks back. The outgoing screen fades out fast and the new one fades in a moment later, so the two never pile up.
- The tab row collapses smoothly when Now Playing opens and expands back when you return.
- Tab buttons blend their colours instead of snapping.
- Library scroll position and Discover query/results are still kept (their state lives above the transition).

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
