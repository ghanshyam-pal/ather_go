package com.example.fakeplayer;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * Listens for Google Maps turn-by-turn navigation notifications and passes
 * the raw notification text to FakePlayer for formatting based on the active mode.
 */
public class NavigationListenerService extends NotificationListenerService {

    private static final String MAPS_PACKAGE = "com.google.android.apps.maps";
    private static final String MAPS_LITE_PACKAGE = "com.google.android.apps.mapslite";

    @Override
    public void onCreate() {
        super.onCreate();
        FakePlayer.get().initPrefs(this);
    }

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        FakePlayer.get().initPrefs(this);
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) {
                for (StatusBarNotification sbn : active) {
                    handleNotification(sbn);
                }
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        handleNotification(sbn);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null || !isGoogleMaps(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        if (n != null && (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;

        FakePlayer.get().clearNavigation();
    }

    private void handleNotification(StatusBarNotification sbn) {
        if (sbn == null || !isGoogleMaps(sbn.getPackageName())) return;

        Notification notification = sbn.getNotification();
        if (notification == null || notification.extras == null) return;
        if ((notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;

        Bundle extras = notification.extras;
        String title = getExtraString(extras, Notification.EXTRA_TITLE);
        String text = getExtraString(extras, Notification.EXTRA_TEXT);
        String bigText = getExtraString(extras, Notification.EXTRA_BIG_TEXT);

        if ((title != null && !title.isEmpty())
                || (text != null && !text.isEmpty())
                || (bigText != null && !bigText.isEmpty())) {
            FakePlayer.get().onNavigationNotification(title, text, bigText);
        }
    }

    private static boolean isGoogleMaps(String pkg) {
        return MAPS_PACKAGE.equals(pkg) || MAPS_LITE_PACKAGE.equals(pkg);
    }

    private static String getExtraString(Bundle extras, String key) {
        CharSequence cs = extras.getCharSequence(key);
        return cs == null ? null : cs.toString();
    }
}
