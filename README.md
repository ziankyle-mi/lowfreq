# lowfreq

personal ad-free android music player. streams audio directly from youtube music with no login, tunes quick picks to your local listening history, saves tracks for airplane mode, and pulls synced lyrics from lrclib.

live site & apk download: https://lowfreq-mi.pages.dev

## what it does

- streams audio-only hls vod directly through innertube (`itag 234`, full 0–100% seekability) with automatic newpipeextractor fallback
- matches native 48 khz audio output through a 1-second `AudioTrack` ring buffer and a zero-allocation 12ms raised-cosine pcm fade processor
- builds a 12-track quick picks feed locally from sqlite play history, likes, playlists, and plain-text listening modes (`all`, `relax`, `commute`, `workout`, `late`, `coding`, `reading`), pulling parallel song radios, dropping generic mixes, and blending your current artist with same-feel artists
- keeps playing with the screen off via media3 `MediaSessionService` with wake lock, audio focus, lock-screen controls, and headphone-unplug pause
- saves full aac/m4a tracks locally with magic-byte verification and pre-cached lyrics for offline listening
- pulls synced `.lrc` lyrics from lrclib with spotlight scroll sync and tap-to-seek
- stores liked tracks, custom reorderable playlists, and recent plays in local sqlite
- uses a quiet dual-polarity interface (void `#0b0b0c` and archival paper `#f7f6f2`) with predictive back gestures, 48dp touch targets, and undoable snackbars

## stack

kotlin · jetpack compose · media3 exoplayer · okhttp · coil 3 · newpipeextractor · sqlite

## commands

```powershell
# unit tests
.\gradlew.bat testDebugUnitTest

# build debug apk
.\gradlew.bat assembleDebug

# install to a connected phone over adb
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
