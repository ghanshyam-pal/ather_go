package com.example.fakeplayer;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * Listens for Google Maps turn-by-turn navigation notifications and updates
 * FakePlayer's track title so MediaSession metadata displays live directions.
 */
public class NavigationListenerService extends NotificationListenerService {

    private static final String MAPS_PACKAGE = "com.google.android.apps.maps";
    private static final String MAPS_LITE_PACKAGE = "com.google.android.apps.mapslite";

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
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

        FakePlayer.get().updateTitle("Hello World");
    }

    private void handleNotification(StatusBarNotification sbn) {
        if (sbn == null || !isGoogleMaps(sbn.getPackageName())) return;

        Notification notification = sbn.getNotification();
        if (notification == null || notification.extras == null) return;
        if ((notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;

        Bundle extras = notification.extras;
        String title = getExtraString(extras, Notification.EXTRA_TITLE);
        String text = getExtraString(extras, Notification.EXTRA_TEXT);

        if (title == null || title.isEmpty()) {
            title = getExtraString(extras, Notification.EXTRA_BIG_TEXT);
        }
        if (title == null || title.isEmpty()) {
            title = text;
        } else if (title.length() <= 12 && text != null && !text.isEmpty()) {
            // If title is only a short distance (e.g. "200 m"), include the turn instruction.
            title = title + " · " + text;
        }

        if (title != null && !title.isEmpty()) {
            FakePlayer.get().updateTitle(title);
        }
    }

    private static boolean isGoogleMaps(String pkg) {
        return MAPS_PACKAGE.equals(pkg) || MAPS_LITE_PACKAGE.equals(pkg);
    }

    private static String getExtraString(Bundle extras, String key) {
        CharSequence cs = extras.getCharSequence(key);
        return cs == null ? null : cs.toString().trim();
    }
}
