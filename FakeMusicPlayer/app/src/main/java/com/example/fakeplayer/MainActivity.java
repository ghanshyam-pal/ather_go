package com.example.fakeplayer;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** UI for the fake MP3 player. All state lives in FakePlayer. */
public class MainActivity extends Activity implements FakePlayer.Listener {

    private TextView title, artist, album, elapsed, total;
    private SeekBar seek;
    private Button playBtn;
    private boolean dragging = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Android 13+ will not show any notification without this permission.
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }

        // Prompt for Notification Listener access so Google Maps directions can be read.
        if (!isNotificationListenerEnabled()) {
            Toast.makeText(this, "Enable Notification Access for Fake Player to read Google Maps directions", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        }

        title = findViewById(R.id.title);
        artist = findViewById(R.id.artist);
        album = findViewById(R.id.album);
        elapsed = findViewById(R.id.elapsed);
        total = findViewById(R.id.total);
        seek = findViewById(R.id.seek);
        playBtn = findViewById(R.id.play);

        final FakePlayer p = FakePlayer.get();

        playBtn.setOnClickListener(v -> {
            p.toggle();
            if (p.isPlaying()) {
                // Starts the foreground service that shows the notification card.
                startForegroundService(new Intent(this, PlayerService.class));
            }
        });
        findViewById(R.id.next).setOnClickListener(v -> p.next());
        findViewById(R.id.prev).setOnClickListener(v -> p.previous());

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) elapsed.setText(format(progress));
            }
            @Override
            public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                p.seekTo(bar.getProgress() * 1000);
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        FakePlayer.get().addListener(this);
        onStateChanged();
    }

    @Override
    protected void onStop() {
        FakePlayer.get().removeListener(this);
        super.onStop();
    }

    @Override
    public void onStateChanged() {
        FakePlayer p = FakePlayer.get();
        FakeTrack t = p.current();
        title.setText(t.title);
        artist.setText(t.artist);
        album.setText(t.album);
        total.setText(format(t.durationSec));
        seek.setMax(t.durationSec);
        playBtn.setText(p.isPlaying() ? "\u23F8" : "\u25B6");
        onProgress();
    }

    @Override
    public void onProgress() {
        if (dragging) return;
        int sec = FakePlayer.get().getPositionMs() / 1000;
        seek.setProgress(sec);
        elapsed.setText(format(sec));
    }

    private boolean isNotificationListenerEnabled() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (TextUtils.isEmpty(flat)) return false;
        String full = new ComponentName(this, NavigationListenerService.class).flattenToString();
        String shortName = new ComponentName(this, NavigationListenerService.class).flattenToShortString();
        for (String name : flat.split(":")) {
            if (full.equals(name) || shortName.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static String format(int totalSec) {
        return String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60);
    }
}
