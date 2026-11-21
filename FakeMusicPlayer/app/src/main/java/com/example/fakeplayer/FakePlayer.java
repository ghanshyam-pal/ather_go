package com.example.fakeplayer;

import android.content.Context;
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

    public static final int MODE_1_ATHER = 1;
    public static final int MODE_2_CLEAN = 2;
    public static final int MODE_3_RAW = 3;

    private static final String PREFS_NAME = "fake_player_prefs";
    private static final String KEY_MODE = "display_mode";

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

    private int mode = MODE_1_ATHER;
    private boolean prefsLoaded = false;

    private boolean hasActiveNav = false;
    private String lastRawTitle = "";
    private String lastRawText = "";
    private String lastRawBigText = "";

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!playing) return;
            positionMs += TICK_MS;
            if (positionMs >= current().durationSec * 1000) {
                if (index == 0) {
                    // Loop track 0 so it never switches to "Second Fake Song" after 3:05
                    positionMs = 0;
                    fireState();
                } else {
                    changeTrack(index + 1);          // auto-advance
                }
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

    public void initPrefs(Context context) {
        if (prefsLoaded || context == null) return;
        prefsLoaded = true;
        int saved = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_MODE, MODE_1_ATHER);
        if (saved == MODE_1_ATHER || saved == MODE_2_CLEAN || saved == MODE_3_RAW) {
            mode = saved;
        }
    }

    public int getMode() {
        return mode;
    }

    public void setMode(Context context, int newMode) {
        if (newMode != MODE_1_ATHER && newMode != MODE_2_CLEAN && newMode != MODE_3_RAW) return;
        mode = newMode;
        if (context != null) {
            prefsLoaded = true;
            context.getApplicationContext()
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_MODE, mode)
                    .apply();
        }
        if (hasActiveNav) {
            applyFormattedNavigationTitle();
        } else {
            fireState();
        }
    }

    public void addListener(Listener l) { listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }

    public FakeTrack current() { return playlist.get(index); }
    public boolean isPlaying() { return playing; }
    public int getPositionMs() { return positionMs; }

    /** Receives raw Google Maps notification fields and formats according to active mode. */
    public void onNavigationNotification(String rawTitle, String rawText, String rawBigText) {
        lastRawTitle = rawTitle == null ? "" : rawTitle;
        lastRawText = rawText == null ? "" : rawText;
        lastRawBigText = rawBigText == null ? "" : rawBigText;
        hasActiveNav = true;
        applyFormattedNavigationTitle();
    }

    /** Clears active navigation when Google Maps notification is dismissed. */
    public void clearNavigation() {
        hasActiveNav = false;
        lastRawTitle = "";
        lastRawText = "";
        lastRawBigText = "";
        updateTitle("Hello World");
    }

    private void applyFormattedNavigationTitle() {
        String formatted;
        if (mode == MODE_1_ATHER) {
            formatted = formatMode1(lastRawTitle, lastRawText, lastRawBigText);
        } else if (mode == MODE_2_CLEAN) {
            formatted = formatMode2(lastRawTitle, lastRawText, lastRawBigText);
        } else {
            formatted = formatMode3(lastRawTitle, lastRawText, lastRawBigText);
        }
        if (formatted != null && !formatted.trim().isEmpty()) {
            updateTitle(formatted);
        }
    }

    /** Mode 1: Ather dashboard parser via NavParser. */
    private static String formatMode1(String title, String text, String bigText) {
        String effectiveText = (text != null && !text.isEmpty()) ? text : bigText;
        String cleanTitle = normalizeSpaces(title);
        String cleanText = normalizeSpaces(effectiveText);
        return NavParser.parse(cleanTitle, cleanText);
    }

    /**
     * Mode 2:
     * - Replace '.' with '-'
     * - Strip special symbols (allow only letters, digits, '-', and space)
     * - Collapse multiple spaces into a single space
     * - Remove spaces before and after '-'
     */
    private static String formatMode2(String title, String text, String bigText) {
        String effectiveText = (text != null && !text.isEmpty()) ? text : bigText;
        String combined;
        if (title == null || title.isEmpty()) {
            combined = effectiveText != null ? effectiveText : "";
        } else if (title.length() <= 12 && effectiveText != null && !effectiveText.isEmpty()) {
            combined = title + " " + effectiveText;
        } else {
            combined = title;
        }

        String s = normalizeSpaces(combined);
        s = s.replace(".", "-");
        s = s.replaceAll("[^a-zA-Z0-9\\- ]", "");
        s = s.replaceAll("\\s+", " ").trim();
        s = s.replaceAll("\\s*-\\s*", "-");
        return s;
    }

    /** Mode 3: Exact notification text from Google Maps without adding or removing anything. */
    private static String formatMode3(String title, String text, String bigText) {
        String effectiveText = (text != null && !text.isEmpty()) ? text : bigText;
        if (title == null || title.isEmpty()) {
            return effectiveText != null ? effectiveText : "";
        }
        if (title.length() <= 12 && effectiveText != null && !effectiveText.isEmpty()) {
            return title + " " + effectiveText;
        }
        return title;
    }

    private static String normalizeSpaces(String s) {
        if (s == null) return "";
        return s.replace('\u00A0', ' ').replace('\u202F', ' ');
    }

    /** Replaces the default track title with live Google Maps navigation text. */
    public void updateTitle(String newTitle) {
        if (newTitle == null || newTitle.trim().isEmpty()) return;
        FakeTrack first = playlist.get(0);
        String value = (mode == MODE_3_RAW && hasActiveNav) ? newTitle : newTitle.trim();
        if (index == 0 && value.equals(first.title)) return;
        playlist.set(0, new FakeTrack(value, first.artist, first.album, first.durationSec));
        if (index != 0) {
            index = 0;
            positionMs = 0;
        }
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
