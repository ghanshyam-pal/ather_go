# Fake Music Player

Android app that behaves like an MP3 player but plays no audio.
- 3 fake tracks (first one is "Hello World") with fake title/artist/album/duration
- Play/pause, next, previous, seek bar, elapsed/total time, auto-advance
- Media notification card (MediaStyle) with prev/play-pause/next, lock-screen and headset controls
- Keeps "playing" in the background via a foreground service
- No audio files, no storage permissions, no dependencies

## Run
1. Android Studio -> File -> Open -> select this folder
2. Wait for Gradle sync (downloads Gradle 8.7 and AGP 8.5.2)
3. Run on a phone or emulator (Android 8.0+, minSdk 26)
4. Android 13+: tap Allow on the notification permission prompt, then press Play

Edit the fake tracks in `FakePlayer`'s constructor.

Files: FakePlayer (fake engine) / PlayerService (notification + MediaSession) / MainActivity (UI)
