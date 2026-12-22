# lowfreq

personal ad-free android music player. streams audio directly from youtube music with no login, plays with the screen off, downloads tracks for airplane mode, and pulls synced lyrics from lrclib.

## what it does

- **streaming:** direct innertube client with automatic newpipeextractor fallback
- **screen-off playback:** media3 `MediaSessionService` with wake lock, audio focus, lock-screen controls, and headphone-unplug pause
- **offline downloads:** saves opus/m4a audio locally and pre-caches lyrics so tracks play without internet
- **library & playlists:** local sqlite storage for liked songs, custom playlists (create, reorder, download all), and recent play history
- **synced lyrics:** lrclib `.lrc` parser with live scroll sync and tap-to-seek
- **dual polarity:** one-tap switch between matte void (`#0b0b0c`) and archival paper (`#f7f6f2`)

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
