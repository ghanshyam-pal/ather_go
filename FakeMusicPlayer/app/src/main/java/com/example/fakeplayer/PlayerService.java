package com.example.fakeplayer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;

/**
 * Shows the media notification (and lock-screen / headset controls)
 * for the fake player. No audio is played.
 */
public class PlayerService extends Service implements FakePlayer.Listener {

    static final String ACTION_TOGGLE = "com.example.fakeplayer.TOGGLE";
    static final String ACTION_NEXT = "com.example.fakeplayer.NEXT";
    static final String ACTION_PREV = "com.example.fakeplayer.PREV";
    static final String ACTION_STOP = "com.example.fakeplayer.STOP";

    private static final String CHANNEL_ID = "fake_player";
    private static final int NOTIFICATION_ID = 1;

    private NotificationManager nm;
    private MediaSession session;
    private Bitmap art;
    private boolean foreground = false;

    @Override
    public void onCreate() {
        super.onCreate();
        nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(
                new NotificationChannel(CHANNEL_ID, "Playback", NotificationManager.IMPORTANCE_LOW));

        art = makeArt();

        session = new MediaSession(this, "FakePlayer");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { FakePlayer.get().play(); }
            @Override public void onPause() { FakePlayer.get().pause(); }
            @Override public void onSkipToNext() { FakePlayer.get().next(); }
            @Override public void onSkipToPrevious() { FakePlayer.get().previous(); }
            @Override public void onSeekTo(long pos) { FakePlayer.get().seekTo((int) pos); }
        });
        session.setActive(true);

        FakePlayer.get().addListener(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        // Must call startForeground quickly after startForegroundService().
        startForegroundNow(buildNotification());

        String action = intent == null ? null : intent.getAction();
        FakePlayer p = FakePlayer.get();
        if (ACTION_TOGGLE.equals(action)) {
            p.toggle();
        } else if (ACTION_NEXT.equals(action)) {
            p.next();
        } else if (ACTION_PREV.equals(action)) {
            p.previous();
        } else if (ACTION_STOP.equals(action)) {
            p.pause();
            stopForeground(true);
            foreground = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        update();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        FakePlayer.get().removeListener(this);
        session.setActive(false);
        session.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---- FakePlayer.Listener ----

    @Override
    public void onStateChanged() {
        update();
    }

    @Override
    public void onProgress() {
        // Not needed: the system extrapolates the position from PlaybackState.
    }

    // ---- notification + session ----

    private void startForegroundNow(Notification n) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIFICATION_ID, n);
        }
        foreground = true;
    }

    private void update() {
        FakePlayer p = FakePlayer.get();
        FakeTrack t = p.current();
        boolean playing = p.isPlaying();

        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, t.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, t.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, t.album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, t.durationSec * 1000L)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
                .build());

        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                        | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                        | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                        p.getPositionMs(), playing ? 1f : 0f, SystemClock.elapsedRealtime())
                .build());

        Notification n = buildNotification();
        if (playing) {
            if (!foreground) startForegroundNow(n);
            else nm.notify(NOTIFICATION_ID, n);
        } else {
            if (foreground) {
                stopForeground(false);   // keep the card, but let the user swipe it away
                foreground = false;
            }
            nm.notify(NOTIFICATION_ID, n);
        }
    }

    private Notification buildNotification() {
        FakePlayer p = FakePlayer.get();
        FakeTrack t = p.current();
        boolean playing = p.isPlaying();

        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(t.title)
                .setContentText(t.artist)
                .setSubText(t.album)
                .setLargeIcon(art)
                .setContentIntent(open)
                .setDeleteIntent(servicePi(ACTION_STOP))
                .setOngoing(playing)
                .setShowWhen(false)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .addAction(action(android.R.drawable.ic_media_previous, "Previous", ACTION_PREV))
                .addAction(action(playing ? android.R.drawable.ic_media_pause
                                          : android.R.drawable.ic_media_play,
                        playing ? "Pause" : "Play", ACTION_TOGGLE))
                .addAction(action(android.R.drawable.ic_media_next, "Next", ACTION_NEXT))
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2))
                .build();
    }

    private Notification.Action action(int iconRes, String label, String action) {
        return new Notification.Action.Builder(
                Icon.createWithResource(this, iconRes), label, servicePi(action)).build();
    }

    private PendingIntent servicePi(String action) {
        Intent i = new Intent(this, PlayerService.class).setAction(action);
        return PendingIntent.getService(this, action.hashCode(), i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Draws a grey square with a note, used as fake cover art. */
    private static Bitmap makeArt() {
        Bitmap b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(0xFFDDDDDD);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xFF888888);
        paint.setTextSize(160f);
        paint.setTextAlign(Paint.Align.CENTER);
        c.drawText("\u266A", 128, 185, paint);
        return b;
    }
}
