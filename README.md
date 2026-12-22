# lowfreq

personal ad-free android music player. streams audio directly from youtube music with no login, plays with the screen off, downloads tracks for airplane mode, and pulls synced lyrics from lrclib.

## what it does

- **streaming:** direct innertube audio-only hls vod streaming (`itag 234`, full 0–100% seekability) with automatic newpipeextractor fallback
- **clean audio pipeline:** native sample-rate matching (48 khz), 1-second `AudioTrack` ring buffer, and zero-allocation 12ms raised-cosine pcm fade processor
- **screen-off playback:** media3 `MediaSessionService` with wake lock, audio focus, lock-screen controls, and headphone-unplug pause
- **offline downloads:** saves complete hls aac/m4a audio locally with magic-byte verification and pre-cached lyrics for airplane mode
- **library & playlists:** local sqlite storage for liked songs, custom playlists (create, reorder, download all), and recent play history
- **synced lyrics:** lrclib `.lrc` parser with cinema spotlight scroll sync and tap-to-seek
- **native android m3 hci:** predictive back gestures, 48dp touch targets, m3 expressive connected controls, filter chips, undoable snackbars, and dual polarity (void `#0b0b0c` / archival paper `#f7f6f2`)

## stack

kotlin · jetpack compose · media3 exoplayer · okhttp · coil 3 · newpipeextractor · sqlite

## commands

```powershell
# unit tests
.\gradlew.bat testDebugUnitTest

# build debug apk
.\gradlew.bat assembleDebug

# install to connected phone over adb
adb install -r app\build\outputs\apk\debug\app-debug.apk
```
