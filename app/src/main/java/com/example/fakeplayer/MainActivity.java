package com.example.fakeplayer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** UI for the Scooty Navigation Bridge. All state lives in FakePlayer. */
public class MainActivity extends Activity implements FakePlayer.Listener {

    private static final int REQ_POST_NOTIFICATIONS = 101;
    private static final String MAPS_PACKAGE = "com.google.android.apps.maps";
    private static final String MAPS_LITE_PACKAGE = "com.google.android.apps.mapslite";

    private static final int COLOR_ACTIVE = 0xFF3B82F6;
    private static final int COLOR_INACTIVE = 0xFF334155;
    private static final int COLOR_DONE = 0xFF22C55E;

    private TextView title, artist, album, activeModeLabel, bannerHint;
    private TextView heroIcon, heroTitle, heroSubtitle;
    private TextView stepListener, stepNotif, stepBattery;
    private TextView modeDot1, modeDot2, modeDot3;
    private Button playBtn;
    private LinearLayout setupRow, instructionsCard;

    private boolean allGranted = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        FakePlayer.get().initPrefs(this);
        AnalyticsTracker.trackAppOpen(this);

        title = findViewById(R.id.title);
        artist = findViewById(R.id.artist);
        album = findViewById(R.id.album);
        activeModeLabel = findViewById(R.id.active_mode_label);
        bannerHint = findViewById(R.id.banner_hint);

        heroIcon = findViewById(R.id.hero_icon);
        heroTitle = findViewById(R.id.hero_title);
        heroSubtitle = findViewById(R.id.hero_subtitle);

        setupRow = findViewById(R.id.setup_row);
        stepListener = findViewById(R.id.step_listener);
        stepNotif = findViewById(R.id.step_notif);
        stepBattery = findViewById(R.id.step_battery);

        modeDot1 = findViewById(R.id.mode_dot1);
        modeDot2 = findViewById(R.id.mode_dot2);
        modeDot3 = findViewById(R.id.mode_dot3);

        instructionsCard = findViewById(R.id.instructions_card);
        playBtn = findViewById(R.id.play);

        final FakePlayer p = FakePlayer.get();

        // Setup tiles: each one opens the matching permission screen
        stepListener.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));

        stepNotif.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_POST_NOTIFICATIONS);
            }
        });

        stepBattery.setOnClickListener(v -> {
            try {
                Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        });

        // Main action: start / stop the bridge
        playBtn.setOnClickListener(v -> {
            p.toggle();
            if (p.isPlaying()) {
                AnalyticsTracker.trackEvent(this, "bridge_started");
                startForegroundService(new Intent(this, PlayerService.class));
            }
        });

        // Mode switching (the only way to change mode)
        findViewById(R.id.next).setOnClickListener(v -> p.next());
        findViewById(R.id.prev).setOnClickListener(v -> p.previous());

        // Secondary action
        findViewById(R.id.btn_open_maps).setOnClickListener(v -> openGoogleMaps());

        // Header: help toggle and donation
        findViewById(R.id.help_btn).setOnClickListener(v -> {
            boolean showing = instructionsCard.getVisibility() == View.VISIBLE;
            instructionsCard.setVisibility(showing ? View.GONE : View.VISIBLE);
        });
        findViewById(R.id.btn_coffee_header).setOnClickListener(v -> showSupportDialog());

        refreshPermissionButtons();
        updateMode();
        updateHero();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionButtons();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_POST_NOTIFICATIONS) {
            refreshPermissionButtons();
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                startActivity(intent);
            }
        }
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

        bannerHint.setVisibility(p.isShowingModeBanner() ? View.VISIBLE : View.GONE);

        updateMode();
        updateHero();
    }

    @Override
    public void onProgress() {
        // Seek bar intentionally removed for clean dashboard UI.
    }

    /** Big status at the top: tells the rider what state they are in and what to do next. */
    private void updateHero() {
        boolean playing = FakePlayer.get().isPlaying();

        if (playing) {
            heroIcon.setText("📡");
            heroTitle.setText("Live");
            heroSubtitle.setText("Follow Google Maps");
            playBtn.setText("Stop");
            playBtn.setBackgroundResource(R.drawable.bg_btn_stop);
        } else if (!allGranted) {
            heroIcon.setText("🛠");
            heroTitle.setText("Setup");
            heroSubtitle.setText("Tap the icons below");
            playBtn.setText("Start");
            playBtn.setBackgroundResource(R.drawable.bg_btn_primary);
        } else {
            heroIcon.setText("🛵");
            heroTitle.setText("Ready");
            heroSubtitle.setText("Start, then open Maps");
            playBtn.setText("Start");
            playBtn.setBackgroundResource(R.drawable.bg_btn_primary);
        }
    }

    /** Short mode name plus three dots showing which mode is active. */
    private void updateMode() {
        int currentMode = FakePlayer.get().getMode();

        activeModeLabel.setText(shortModeName(currentMode));

        modeDot1.setTextColor(currentMode == FakePlayer.MODE_1_SMART ? COLOR_ACTIVE : COLOR_INACTIVE);
        modeDot2.setTextColor(currentMode == FakePlayer.MODE_2_CLEAN ? COLOR_ACTIVE : COLOR_INACTIVE);
        modeDot3.setTextColor(currentMode == FakePlayer.MODE_3_EXACT ? COLOR_ACTIVE : COLOR_INACTIVE);
    }

    private String shortModeName(int mode) {
        if (mode == FakePlayer.MODE_1_SMART) return "Smart";
        if (mode == FakePlayer.MODE_2_CLEAN) return "Clean";
        if (mode == FakePlayer.MODE_3_EXACT) return "Exact";
        return FakePlayer.getModeDisplayName(mode);
    }

    /** Shows each setup tile as a check mark once granted, and hides the row when all are done. */
    private void refreshPermissionButtons() {
        boolean hasListener = isNotificationListenerEnabled();
        boolean hasPostNotif = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        boolean hasBattery = isIgnoringBatteryOptimizations();

        markStep(stepListener, hasListener);
        markStep(stepNotif, hasPostNotif);
        markStep(stepBattery, hasBattery);

        allGranted = hasListener && hasPostNotif && hasBattery;
        setupRow.setVisibility(allGranted ? View.GONE : View.VISIBLE);
        updateHero();
    }

    private void markStep(TextView tile, boolean done) {
        if (done) {
            tile.setText("✓");
            tile.setTextColor(COLOR_DONE);
            tile.setTextSize(26);
            tile.setClickable(false);
        } else {
            tile.setTextColor(0xFFFFFFFF);
            tile.setClickable(true);
        }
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

    private boolean isIgnoringBatteryOptimizations() {
        PowerManager pm = getSystemService(PowerManager.class);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void openGoogleMaps() {
        PackageManager pm = getPackageManager();
        Intent launch = pm.getLaunchIntentForPackage(MAPS_PACKAGE);
        if (launch == null) {
            launch = pm.getLaunchIntentForPackage(MAPS_LITE_PACKAGE);
        }
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } else {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com")));
            } catch (Exception e) {
                Toast.makeText(this, "Google Maps is not installed", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void openCoffeeLink() {
        AnalyticsTracker.trackEvent(this, "coffee_clicked");

        Uri upiUri = new Uri.Builder()
                .scheme("upi")
                .authority("pay")
                .appendQueryParameter("pa", getString(R.string.upi_id))
                .appendQueryParameter("pn", getString(R.string.upi_name))
                .appendQueryParameter("tn", "Buy a Coffee - Ather Go")
                .appendQueryParameter("cu", "INR")
                .build();

        Intent upiIntent = new Intent(Intent.ACTION_VIEW, upiUri);
        Intent chooser = Intent.createChooser(upiIntent, "Donate via UPI");

        try {
            startActivity(chooser);
        } catch (Exception e) {
            Toast.makeText(this, "No UPI app found on this device", Toast.LENGTH_SHORT).show();
        }
    }

        /** Shows a short support message. Only opens a UPI app when the rider taps Donate. */
    private void showSupportDialog() {
        AnalyticsTracker.trackEvent(this, "support_viewed");

        new AlertDialog.Builder(this)
                .setTitle("Support Ather Go ☕")
                .setMessage("Ather Go is free to use. If it makes your rides easier, "
                        + "you can support us with a small donation.")
                .setPositiveButton("Donate", (dialog, which) -> openUpiPayment())
                .setNegativeButton("Not now", null)
                .show();
    }

    /** Opens the UPI app chooser with the donation details filled in. */
    private void openUpiPayment() {
        AnalyticsTracker.trackEvent(this, "coffee_clicked");

        Uri upiUri = new Uri.Builder()
                .scheme("upi")
                .authority("pay")
                .appendQueryParameter("pa", getString(R.string.upi_id))
                .appendQueryParameter("pn", getString(R.string.upi_name))
                .appendQueryParameter("tn", "Buy a Coffee - Ride Glance")
                .appendQueryParameter("cu", "INR")
                .build();

        Intent upiIntent = new Intent(Intent.ACTION_VIEW, upiUri);
        Intent chooser = Intent.createChooser(upiIntent, "Donate via UPI");

        try {
            startActivity(chooser);
        } catch (Exception e) {
            Toast.makeText(this, "No UPI app found on this device", Toast.LENGTH_SHORT).show();
        }
    }
}