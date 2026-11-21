package com.example.fakeplayer;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses Google Maps navigation notification text into
 * Ather dashboard compatible strings.
 *
 * Display constraints:
 * - Max 11 chars visible at a time (scrolls)
 * - Allowed: A-Z, 0-9, hyphen (-), space
 * - Uppercase only
 */
public class NavParser {

    public static class NavInfo {
        public String turnInstruction = "";
        public int distanceMeters = -1;
        public String etaTime = "";
        public String remainingDist = "";
        public String remainingTime = "";
        public String trafficAlert = "";
        public String speedCamera = "";
    }

    // Regex to extract distance: "200 m", "1.2 km", "500m", "in 200 m"
    private static final Pattern DISTANCE_PATTERN =
        Pattern.compile("(\\\\d+\\\\.?\\\\d*)\\\\s*(km|m)\\\\b", Pattern.CASE_INSENSITIVE);

    public static NavInfo parseFull(String title, String text, String subText) {
        NavInfo info = new NavInfo();
        if (title == null) title = "";
        if (text == null) text = "";
        if (subText == null) subText = "";

        info.turnInstruction = parse(title, text);
        info.distanceMeters = extractDistanceMeters(title + " " + text);

        String all = (title + " " + text + " " + subText).trim();
        info.etaTime = extractEtaTime(all);
        info.remainingDist = extractRemainingDistance(text + " " + subText);
        info.remainingTime = extractRemainingTime(text + " " + subText);
        info.trafficAlert = extractTrafficAlert(all);
        info.speedCamera = extractSpeedCameraAlert(all);

        return info;
    }

    public static String parse(String title, String text) {
        if (title == null) title = "";
        if (text == null) text = "";

        String combined = (title + " " + text).toLowerCase().trim();

        // Navigation ended
        if (combined.contains("arrived") || combined.contains("destination")) {
            if (combined.contains("left")) return "DEST-LEFT";
            if (combined.contains("right")) return "DEST-RIGHT";
            return "ARRIVED";
        }

        // Rerouting
        if (combined.contains("rerouting") || combined.contains("recalculating")) {
            return "REROUTING";
        }

        // Extract distance first
        String distance = extractDistance(combined);

        // Detect maneuver
        String maneuver = detectManeuver(combined);

        // Combine with 11-char optimization for Ather DeepView display
        if (!distance.isEmpty()) {
            return combineDistanceAndManeuver(distance, maneuver);
        }
        return maneuver;
    }

    private static String combineDistanceAndManeuver(String distance, String maneuver) {
        if (distance == null || distance.isEmpty()) return maneuver;
        if (maneuver == null || maneuver.isEmpty()) return distance;

        String formattedManeuver;
        if ("TURN-LEFT".equals(maneuver)) {
            formattedManeuver = "TURN-L";
        } else if ("TURN-RIGHT".equals(maneuver)) {
            formattedManeuver = "TURN-R";
        } else if ("KEEP-LEFT".equals(maneuver)) {
            formattedManeuver = "KEEP-L";
        } else if ("KEEP-RIGHT".equals(maneuver)) {
            formattedManeuver = "KEEP-R";
        } else if ("EXIT-LEFT".equals(maneuver)) {
            formattedManeuver = "EXIT-L";
        } else if ("EXIT-RIGHT".equals(maneuver)) {
            formattedManeuver = "EXIT-R";
        } else if ("RAMP-LEFT".equals(maneuver)) {
            formattedManeuver = "RAMP-L";
        } else if ("RAMP-RIGHT".equals(maneuver)) {
            formattedManeuver = "RAMP-R";
        } else if ("RAMP-SL".equals(maneuver)) {
            formattedManeuver = "RMP-SL";
        } else if ("RAMP-SR".equals(maneuver)) {
            formattedManeuver = "RMP-SR";
        } else if ("GO-STRAIGHT".equals(maneuver)) {
            formattedManeuver = "STRGHT";
        } else if (maneuver.startsWith("RNBT-EXIT-")) {
            formattedManeuver = "RNBT-" + maneuver.substring("RNBT-EXIT-".length());
        } else if ("RNBT-EXIT".equals(maneuver)) {
            formattedManeuver = "RNBT";
        } else if ("U-TURN-L".equals(maneuver) || "U-TURN-R".equals(maneuver)) {
            formattedManeuver = "U-TURN";
        } else if ("MERGE-L".equals(maneuver)) {
            formattedManeuver = "MRG-L";
        } else if ("MERGE-R".equals(maneuver)) {
            formattedManeuver = "MRG-R";
        } else if ("DEST-LEFT".equals(maneuver)) {
            formattedManeuver = "DEST-L";
        } else if ("DEST-RIGHT".equals(maneuver)) {
            formattedManeuver = "DEST-R";
        } else if ("TAKE-FLYVR".equals(maneuver)) {
            formattedManeuver = "FLYVR";
        } else if ("SERVICE-RD".equals(maneuver)) {
            formattedManeuver = "SRV-RD";
        } else if ("UNDERPASS".equals(maneuver)) {
            formattedManeuver = "UNDR-P";
        } else {
            formattedManeuver = maneuver;
        }

        return (distance + " " + formattedManeuver).trim();
    }

    private static String detectManeuver(String text) {

        // Flyover / Elevated Road
        if (text.contains("flyover") || text.contains("overpass")) {
            if (text.contains("service") || text.contains("below") || text.contains("under") || text.contains("avoid")) {
                return "SERVICE-RD";
            }
            return "TAKE-FLYVR";
        }

        // Service Road
        if (text.contains("service road") || text.contains("service lane")) {
            return "SERVICE-RD";
        }

        // Underpass / Subway
        if (text.contains("underpass") || text.contains("subway") || text.contains("tunnel")) {
            return "UNDERPASS";
        }

        // Ferry
        if (text.contains("ferry") && text.contains("train")) return "FERRY-TRAIN";
        if (text.contains("ferry")) return "TAKE-FERRY";

        // Roundabout
        boolean isRoundabout = text.contains("roundabout") || text.contains("rotary") || text.contains("traffic circle");
        String exitNum = extractRoundaboutExit(text);
        if (isRoundabout || (exitNum != null && text.contains("exit"))) {
            if (exitNum != null) return "RNBT-EXIT-" + exitNum;
            if (text.contains("exit")) return "RNBT-EXIT";
            if (text.contains("left")) return "RNBT-L";
            return "RNBT-R";
        }

        // U-turn
        if (text.contains("u-turn") || text.contains("uturn") || text.contains("u turn")) {
            if (text.contains("left")) return "U-TURN-L";
            return "U-TURN-R";
        }

        // Merge
        if (text.contains("merge")) {
            if (text.contains("left")) return "MERGE-L";
            return "MERGE-R";
        }

        // Exit highway
        if (text.contains("exit") && (text.contains("highway") || text.contains("freeway") || text.contains("motorway"))) {
            if (text.contains("left")) return "EXIT-LEFT";
            return "EXIT-RIGHT";
        }

        // Ramp
        if (text.contains("ramp")) {
            if (text.contains("slight left") || text.contains("keep left")) return "RAMP-SL";
            if (text.contains("slight right") || text.contains("keep right")) return "RAMP-SR";
            if (text.contains("left")) return "RAMP-LEFT";
            return "RAMP-RIGHT";
        }

        // Keep
        if (text.contains("keep left") || text.contains("stay left")) return "KEEP-LEFT";
        if (text.contains("keep right") || text.contains("stay right")) return "KEEP-RIGHT";

        // Enter highway
        if (text.contains("highway") || text.contains("freeway") || text.contains("motorway")) {
            return "ENTER-HWY";
        }

        // Sharp turns
        if (text.contains("sharp left") || text.contains("hard left")) return "TURN-HL";
        if (text.contains("sharp right") || text.contains("hard right")) return "TURN-HR";

        // Slight turns
        if (text.contains("slight left") || text.contains("bear left")) return "TURN-SL";
        if (text.contains("slight right") || text.contains("bear right")) return "TURN-SR";

        // Basic turns
        if (text.contains("turn left") || (text.contains("left") && !text.contains("right"))) return "TURN-LEFT";
        if (text.contains("turn right") || (text.contains("right") && !text.contains("left"))) return "TURN-RIGHT";

        // Straight
        if (text.contains("straight") || text.contains("continue") || text.contains("head")) {
            return "GO-STRAIGHT";
        }

        // Name change
        if (text.contains("name change") || text.contains("becomes") || text.contains("road changes")) {
            return "NAME-CHANGE";
        }

        // Depart
        if (text.contains("depart") || text.contains("start") || text.contains("head out")) {
            return "DEPART-NOW";
        }

        // Fallback: sanitize raw text
        return sanitize(text.length() > 11 ? text.substring(0, 11) : text);
    }

    private static String extractRoundaboutExit(String text) {
        if (text == null || text.isEmpty()) return null;

        // 1. Check numeric ordinal: "1st exit", "2nd exit", "3rd exit", "4th exit", "5th exit", "1 exit", etc.
        Matcher m1 = Pattern.compile("\\\\b(\\\\d+)(?:st|nd|rd|th)?\\\\s+exit\\\\b", Pattern.CASE_INSENSITIVE).matcher(text);
        if (m1.find()) {
            return m1.group(1);
        }

        // 2. Check "take the 1st", "take the 2nd", "take the 3rd", etc.
        Matcher m2 = Pattern.compile("\\\\btake\\\\s+the\\\\s+(\\\\d+)(?:st|nd|rd|th)?\\\\b", Pattern.CASE_INSENSITIVE).matcher(text);
        if (m2.find()) {
            return m2.group(1);
        }

        // 3. Check "exit 1", "exit no. 2", "exit #3"
        Matcher m3 = Pattern.compile("\\\\bexit\\\\s+(?:no\\\\.?\\\\s+|#\\\\s*)?(\\\\d+)\\\\b", Pattern.CASE_INSENSITIVE).matcher(text);
        if (m3.find()) {
            return m3.group(1);
        }

        // 4. Word numbers: "first exit", "second exit", "third exit", "fourth exit", "fifth exit", etc.
        if (text.contains("first exit")  || text.contains("1st exit") || text.contains("pehla exit")  || text.contains("take the first"))  return "1";
        if (text.contains("second exit") || text.contains("2nd exit") || text.contains("doosra exit") || text.contains("take the second")) return "2";
        if (text.contains("third exit")  || text.contains("3rd exit") || text.contains("teesra exit") || text.contains("take the third"))  return "3";
        if (text.contains("fourth exit") || text.contains("4th exit") || text.contains("chautha exit")|| text.contains("take the fourth")) return "4";
        if (text.contains("fifth exit")  || text.contains("5th exit") || text.contains("paanchva exit")|| text.contains("take the fifth")) return "5";
        if (text.contains("sixth exit")  || text.contains("6th exit") || text.contains("take the sixth"))  return "6";

        return null;
    }

    private static String extractDistance(String text) {
        Matcher m = DISTANCE_PATTERN.matcher(text);
        if (m.find()) {
            String value = m.group(1);
            String unit = m.group(2).toLowerCase();

            if (unit.equals("km")) {
                // Replace dot with hyphen: 1.2 -> 1-2
                value = value.replace(".", "-");
                return value + "KM";
            } else {
                // Meters: just number + M
                // Remove decimal if present
                if (value.contains(".")) {
                    value = value.substring(0, value.indexOf("."));
                }
                return value + "M";
            }
        }
        return "";
    }

    public static int extractDistanceMeters(String text) {
        if (text == null) return -1;
        Matcher m = DISTANCE_PATTERN.matcher(text);
        if (m.find()) {
            try {
                double val = Double.parseDouble(m.group(1));
                String unit = m.group(2).toLowerCase();
                if ("km".equals(unit)) {
                    return (int) (val * 1000);
                } else {
                    return (int) val;
                }
            } catch (Exception ignored) {}
        }
        return -1;
    }

    public static String extractEtaTime(String text) {
        if (text == null) return "";
        // Match 12-hour or 24-hour time e.g. 6:45 PM, 18:45
        Pattern p = Pattern.compile("\\\\b(\\\\d{1,2}:\\\\d{2})\\\\s*([ap]m)?\\\\b", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(text);
        if (m.find()) {
            String time = m.group(1).replace(":", "-");
            String ampm = m.group(2) != null ? m.group(2).toUpperCase() : "";
            return sanitize("ETA " + time + ampm);
        }
        return "";
    }

    public static String extractRemainingDistance(String text) {
        if (text == null) return "";
        Matcher m = DISTANCE_PATTERN.matcher(text);
        if (m.find()) {
            String val = m.group(1).replace(".", "-");
            String unit = m.group(2).toUpperCase();
            return sanitize("REM " + val + unit);
        }
        return "";
    }

    public static String extractRemainingTime(String text) {
        if (text == null) return "";
        Pattern p = Pattern.compile("(\\\\d+)\\\\s*(?:hr|h)\\\\s*(\\\\d+)?\\\\s*(?:min|m)?|(\\\\d+)\\\\s*(?:min|mins)\\\\b", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(text);
        if (m.find()) {
            if (m.group(1) != null) {
                String hr = m.group(1);
                String min = m.group(2) != null ? m.group(2) : "0";
                return sanitize("REM " + hr + "H" + min + "M");
            } else if (m.group(3) != null) {
                return sanitize("REM " + m.group(3) + "MIN");
            }
        }
        return "";
    }

    public static String extractTrafficAlert(String text) {
        if (text == null) return "";
        String lower = text.toLowerCase();

        // 1. Min slower or delay
        Pattern p = Pattern.compile("(\\\\d+)\\\\s*(?:min|mins|m)?\\\\s*(?:slower|delay)", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(text);
        if (m.find()) {
            return sanitize("JAM +" + m.group(1) + "MIN");
        }

        // 2. Accident (max 11 chars)
        if (lower.contains("accident")) {
            return "ACCIDNT-AHD";
        }

        // 3. Heavy / Slow Traffic (max 11 chars)
        if (lower.contains("heavy traffic") || lower.contains("congestion")) {
            return "HEAVY-JAM";
        }
        if (lower.contains("slow traffic")) {
            return "SLOW-JAM";
        }

        return "";
    }

    public static String extractSpeedCameraAlert(String text) {
        if (text == null) return "";
        String lower = text.toLowerCase();
        if (lower.contains("speed camera") || lower.contains("camera ahead") || lower.contains("speed trap")) {
            Matcher m = DISTANCE_PATTERN.matcher(text);
            if (m.find()) {
                String d = m.group(1).replace(".", "-") + m.group(2).toUpperCase();
                return sanitize("CAM " + d);
            }
            return "CAMERA-AHD";
        }
        return "";
    }

    /**
     * Sanitize string to only allowed characters: A-Z, 0-9, hyphen, space
     */
    public static String sanitize(String input) {
        if (input == null) return "";
        return input.toUpperCase().replaceAll("[^A-Z0-9\\\\- ]", "").trim();
    }
}
"""
with open(os.path.join(java_pkg, "NavParser.java"), "w", encoding="utf-8") as f:
    f.write(nav_parser_code)

# 2. FakePlayer.java (Fixes 3:05 auto-advance + supports Mode 1, Mode 2, Mode 3)
fake_player_code = """package com.example.fakeplayer;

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
        s = s.replaceAll("[^a-zA-Z0-9\\\\- ]", "");
        s = s.replaceAll("\\\\s+", " ").trim();
        s = s.replaceAll("\\\\s*-\\\\s*", "-");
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
        return s.replace('\\u00A0', ' ').replace('\\u202F', ' ');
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