package com.example.fakeplayer;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Build;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.WeekFields;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Privacy-friendly Aptabase analytics client for https://eu.aptabase.com
 * Tracks daily sessions plus unique total, weekly, and monthly active users.
 */
public final class AnalyticsTracker {

    private static final String APTABASE_ENDPOINT = "https://eu.aptabase.com/api/v0/event";
    private static final String APP_KEY = "A-EU-9650595975";

    private static final String PREFS_NAME = "scooty_nav_analytics";
    private static final String KEY_TOTAL_TRACKED = "tracked_total_user";
    private static final String KEY_LAST_WEEK = "last_tracked_week";
    private static final String KEY_LAST_MONTH = "last_tracked_month";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final String SESSION_ID = generateSessionId();
    private static boolean sessionStarted = false;

    private AnalyticsTracker() {}

    /** Call once from MainActivity.onCreate() */
    public static void trackAppOpen(Context context) {
        if (context == null) return;
        final Context appCtx = context.getApplicationContext();

        EXECUTOR.execute(() -> {
            SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            LocalDate today = LocalDate.now(ZoneOffset.UTC);

            // 1. Session open (gives Daily Active Users & Sessions in Aptabase)
            if (!sessionStarted) {
                if (sendEventSync(appCtx, "app_opened", null, null)) {
                    sessionStarted = true;
                }
            }

            // 2. All-Time Unique User (fires once per install)
            if (!prefs.getBoolean(KEY_TOTAL_TRACKED, false)) {
                if (sendEventSync(appCtx, "total_unique_user", "period", "all_time")) {
                    prefs.edit().putBoolean(KEY_TOTAL_TRACKED, true).apply();
                }
            }

            // 3. Weekly Unique User (fires once per ISO week, e.g. "2026-W47")
            int weekYear = today.get(WeekFields.ISO.weekBasedYear());
            int weekNum = today.get(WeekFields.ISO.weekOfWeekBasedYear());
            String currentWeek = String.format(Locale.US, "%d-W%02d", weekYear, weekNum);
            if (!currentWeek.equals(prefs.getString(KEY_LAST_WEEK, ""))) {
                if (sendEventSync(appCtx, "weekly_unique_user", "week", currentWeek)) {
                    prefs.edit().putString(KEY_LAST_WEEK, currentWeek).apply();
                }
            }

            // 4. Monthly Unique User (fires once per calendar month, e.g. "2026-11")
            String currentMonth = String.format(Locale.US, "%d-%02d", today.getYear(), today.getMonthValue());
            if (!currentMonth.equals(prefs.getString(KEY_LAST_MONTH, ""))) {
                if (sendEventSync(appCtx, "monthly_unique_user", "month", currentMonth)) {
                    prefs.edit().putString(KEY_LAST_MONTH, currentMonth).apply();
                }
            }
        });
    }

    /** Optional: Track custom actions like "bridge_started" */
    public static void trackEvent(Context context, String eventName) {
        if (context == null || eventName == null) return;
        final Context appCtx = context.getApplicationContext();
        EXECUTOR.execute(() -> sendEventSync(appCtx, eventName, null, null));
    }

    private static boolean sendEventSync(Context ctx, String eventName, String propKey, String propValue) {
        HttpURLConnection conn = null;
        try {
            boolean isDebug = (ctx.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;

            JSONObject systemProps = new JSONObject();
            systemProps.put("isDebug", isDebug);
            systemProps.put("osName", "Android");
            systemProps.put("osVersion", Build.VERSION.RELEASE != null ? Build.VERSION.RELEASE : "unknown");
            systemProps.put("deviceModel", Build.MODEL != null ? Build.MODEL : "unknown");
            systemProps.put("appVersion", getAppVersion(ctx));
            systemProps.put("locale", Locale.getDefault().toLanguageTag());
            systemProps.put("sdkVersion", "aptabase-android-java@1.0.0");

            JSONObject payload = new JSONObject();
            payload.put("timestamp", DateTimeFormatter.ISO_INSTANT.format(Instant.now()));
            payload.put("sessionId", SESSION_ID);
            payload.put("eventName", eventName);
            payload.put("systemProps", systemProps);

            if (propKey != null && propValue != null) {
                JSONObject props = new JSONObject();
                props.put(propKey, propValue);
                payload.put("props", props);
            }

            URL url = new URL(APTABASE_ENDPOINT);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("App-Key", APP_KEY);

            byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body);
            }

            int code = conn.getResponseCode();
            return code >= 200 && code < 300;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String getAppVersion(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName != null ? pi.versionName : "1.0";
        } catch (Exception e) {
            return "1.0";
        }
    }

    private static String generateSessionId() {
        long epochSeconds = Instant.now().getEpochSecond();
        int random8Digits = new Random().nextInt(100_000_000);
        return String.format(Locale.US, "%d%08d", epochSeconds, random8Digits);
    }
}