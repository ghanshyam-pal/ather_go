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

    public static final int MODE_1_SMART = 1;
    public static final int MODE_2_CLEAN = 2;
    public static final int MODE_3_EXACT = 3;

    private static final String PREFS_NAME = "fake_player_prefs";
    private static final String KEY_MODE = "display_mode";
    private static final long MODE_BANNER_DURATION_MS = 1500L;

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

    private int mode = MODE_1_SMART;
    private boolean prefsLoaded = false;
    private Context appContext = null;

    private boolean hasActiveNav = false;
    private String lastRawTitle = "";
    private String lastRawText = "";
    private String lastRawBigText = "";

    private boolean showingModeBanner = false;
    private final Runnable hideModeBannerRunnable = new Runnable() {
        @Override
        public void run() {
            showingModeBanner = false;
            fireState();
        }
    };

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
        playlist.add(new FakeTrack("Hello World", "Scooty Nav", "Live Directions", 185));
        playlist.add(new FakeTrack("Second Fake Song", "Imaginary Band", "Not Real Vol. 2", 212));
        playlist.add(new FakeTrack("Third Fake Song", "Nobody", "Not Real Vol. 3", 164));
    }

    public void initPrefs(Context context) {
        if (context == null) return;
        appContext = context.getApplicationContext();
        if (prefsLoaded) return;
        prefsLoaded = true;
        int saved = appContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getInt(KEY_MODE, MODE_1_SMART);
        if (saved == MODE_1_SMART || saved == MODE_2_CLEAN || saved == MODE_3_EXACT) {
            mode = saved;
        }
    }

    public int getMode() {
        return mode;
    }

    /** Human-readable name for UI display. */
    public static String getModeDisplayName(int m) {
        if (m == MODE_1_SMART) return "Mode 1: Smart Dash";
        if (m == MODE_2_CLEAN) return "Mode 2: Clean Text";
        return "Mode 3: Exact Maps";
    }

    /** Short uppercase banner shown on scooter segment display for 1.5s on mode change. */
    public static String getModeBannerText(int m) {
        if (m == MODE_1_SMART) return "MODE1 SMART";
        if (m == MODE_2_CLEAN) return "MODE2 CLEAN";
        return "MODE3 EXACT";
    }

    public boolean isShowingModeBanner() {
        return showingModeBanner;
    }

    public void setMode(Context context, int newMode) {
        if (newMode != MODE_1_SMART && newMode != MODE_2_CLEAN && newMode != MODE_3_EXACT) return;
        if (context != null) {
            appContext = context.getApplicationContext();
        }
        mode = newMode;
        if (appContext != null) {
            prefsLoaded = true;
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_MODE, mode)
                    .apply();
        }

        // Update the underlying track title for the new mode
        if (hasActiveNav) {
            applyFormattedNavigationTitle(false);
        }

        // Temporarily show the mode name for 1.5 seconds, then revert to regular direction
        showingModeBanner = true;
        handler.removeCallbacks(hideModeBannerRunnable);
        handler.postDelayed(hideModeBannerRunnable, MODE_BANNER_DURATION_MS);
        fireState();
    }

    public void addListener(Listener l) { listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }

    public FakeTrack current() {
        FakeTrack base = playlist.get(index);
        if (showingModeBanner) {
            return new FakeTrack(getModeBannerText(mode), base.artist, base.album, base.durationSec);
        }
        return base;
    }

    public boolean isPlaying() { return playing; }
    public int getPositionMs() { return positionMs; }

    /** Receives raw Google Maps notification fields and formats according to active mode. */
    public void onNavigationNotification(String rawTitle, String rawText, String rawBigText) {
        lastRawTitle = rawTitle == null ? "" : rawTitle;
        lastRawText = rawText == null ? "" : rawText;
        lastRawBigText = rawBigText == null ? "" : rawBigText;
        hasActiveNav = true;
        applyFormattedNavigationTitle(true);
    }

    /** Clears active navigation when Google Maps notification is dismissed. */
    public void clearNavigation() {
        hasActiveNav = false;
        lastRawTitle = "";
        lastRawText = "";
        lastRawBigText = "";
        updateTitle("Hello World");
    }

    private void applyFormattedNavigationTitle(boolean notifyListeners) {
        String formatted;
        if (mode == MODE_1_SMART) {
            formatted = formatMode1(lastRawTitle, lastRawText, lastRawBigText);
        } else if (mode == MODE_2_CLEAN) {
            formatted = formatMode2(lastRawTitle, lastRawText, lastRawBigText);
        } else {
            formatted = formatMode3(lastRawTitle, lastRawText, lastRawBigText);
        }
        if (formatted != null && !formatted.trim().isEmpty()) {
            updateTitleInternal(formatted, notifyListeners);
        } else if (notifyListeners) {
            fireState();
        }
    }

    /** Mode 1 (Smart Dash): Ather segment-display parser via NavParser. */
    private static String formatMode1(String title, String text, String bigText) {
        String effectiveText = (text != null && !text.isEmpty()) ? text : bigText;
        String cleanTitle = normalizeSpaces(title);
        String cleanText = normalizeSpaces(effectiveText);
        return NavParser.parse(cleanTitle, cleanText);
    }

    /**
     * Mode 2 (Clean Text):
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

    /** Mode 3 (Exact Maps): Exact notification text from Google Maps without adding or removing anything. */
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
        return s.replace(' ', ' ').replace(' ', ' ');
    }

    /** Replaces the default track title with live Google Maps navigation text. */
    public void updateTitle(String newTitle) {
        updateTitleInternal(newTitle, true);
    }

    private void updateTitleInternal(String newTitle, boolean notifyListeners) {
        if (newTitle == null || newTitle.trim().isEmpty()) return;
        FakeTrack first = playlist.get(0);
        String value = (mode == MODE_3_EXACT && hasActiveNav) ? newTitle : newTitle.trim();
        if (index == 0 && value.equals(first.title)) {
            if (notifyListeners) fireState();
            return;
        }
        playlist.set(0, new FakeTrack(value, first.artist, first.album, first.durationSec));
        if (index != 0) {
            index = 0;
            positionMs = 0;
        }
        if (notifyListeners) {
            fireState();
        }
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

    /** Next button cycles forward through Modes 1 -> 2 -> 3 -> 1. */
    public void next() {
        int nextMode = (mode % 3) + 1;
        setMode(appContext, nextMode);
    }

    /** Previous button cycles backward through Modes 1 -> 3 -> 2 -> 1. */
    public void previous() {
        int prevMode = (mode == 1) ? 3 : (mode - 1);
        setMode(appContext, prevMode);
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
