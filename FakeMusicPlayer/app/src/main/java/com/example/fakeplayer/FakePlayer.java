package com.example.fakeplayer;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The whole fake "audio engine". Holds the playlist and pretends to play by
 * advancing a position counter. Shared by the Activity and the notification service.
 */
public final class FakePlayer {

    public interface Listener {
        /** Play/pause, track change or seek. */
        void onStateChanged();
        /** Position moved forward (called every tick while playing). */
        void onProgress();
    }

    private static final FakePlayer INSTANCE = new FakePlayer();
    private static final int TICK_MS = 500;

    public static FakePlayer get() {
        return INSTANCE;
    }

    private final List<FakeTrack> playlist = new ArrayList<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private int index = 0;
    private int positionMs = 0;
    private boolean playing = false;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!playing) return;
            positionMs += TICK_MS;
            if (positionMs >= current().durationSec * 1000) {
                changeTrack(index + 1);          // auto-advance
            } else {
                for (Listener l : listeners) l.onProgress();
            }
            handler.postDelayed(this, TICK_MS);
        }
    };

    private FakePlayer() {
        playlist.add(new FakeTrack("Hello World", "Fake Artist", "Fake Album", 185));
        playlist.add(new FakeTrack("Second Fake Song", "Imaginary Band", "Not Real Vol. 2", 212));
        playlist.add(new FakeTrack("Third Fake Song", "Nobody", "Not Real Vol. 3", 164));
    }

    public void addListener(Listener l) { listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }

    public FakeTrack current() { return playlist.get(index); }
    public boolean isPlaying() { return playing; }
    public int getPositionMs() { return positionMs; }

    /** Replaces the default track title with live Google Maps navigation text. */
    public void updateTitle(String newTitle) {
        if (newTitle == null || newTitle.trim().isEmpty()) return;
        FakeTrack first = playlist.get(0);
        String trimmed = newTitle.trim();
        if (index == 0 && trimmed.equals(first.title)) return;
        playlist.set(0, new FakeTrack(trimmed, first.artist, first.album, first.durationSec));
        index = 0;
        fireState();
    }

    public void play() {
        if (playing) return;
        playing = true;
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, TICK_MS);
        fireState();
    }

    public void pause() {
        if (!playing) return;
        playing = false;
        handler.removeCallbacks(ticker);
        fireState();
    }

    public void toggle() {
        if (playing) pause(); else play();
    }

    public void next() {
        changeTrack(index + 1);
    }

    public void previous() {
        if (positionMs > 3000) {          // like real players: restart first
            positionMs = 0;
            fireState();
        } else {
            changeTrack(index - 1);
        }
    }

    public void seekTo(int ms) {
        positionMs = Math.max(0, Math.min(ms, current().durationSec * 1000));
        fireState();
    }

    private void changeTrack(int newIndex) {
        int n = playlist.size();
        index = ((newIndex % n) + n) % n;  // wrap around
        positionMs = 0;
        fireState();
    }

    private void fireState() {
        for (Listener l : listeners) l.onStateChanged();
    }
}
