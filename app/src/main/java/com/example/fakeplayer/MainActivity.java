package com.example.fakeplayer;

import android.Manifest;
import android.app.Activity;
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

    private TextView title, artist, album, statusBadge, activeModeLabel, bannerHint;
    private TextView mode1Title, mode2Title, mode3Title;
    private Button playBtn, btnPermListener, btnPermNotifications, btnPermBattery;
    private LinearLayout permissionsCard, mode1Card, mode2Card, mode3Card;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        FakePlayer.get().initPrefs(this);
        AnalyticsTracker.trackAppOpen(this);

        title = findViewById(R.id.title);
        artist = findViewById(R.id.artist);
        album = findViewById(R.id.album);
        statusBadge = findViewById(R.id.status_badge);
        activeModeLabel = findViewById(R.id.active_mode_label);
        bannerHint = findViewById(R.id.banner_hint);
        playBtn = findViewById(R.id.play);

        permissionsCard = findViewById(R.id.permissions_card);
        btnPermListener = findViewById(R.id.btn_perm_listener);
        btnPermNotifications = findViewById(R.id.btn_perm_notifications);
        btnPermBattery = findViewById(R.id.btn_perm_battery);

        mode1Card = findViewById(R.id.mode1);
        mode2Card = findViewById(R.id.mode2);
        mode3Card = findViewById(R.id.mode3);
        mode1Title = findViewById(R.id.mode1_title);
        mode2Title = findViewById(R.id.mode2_title);
        mode3Title = findViewById(R.id.mode3_title);

        final FakePlayer p = FakePlayer.get();

        // Permission action buttons
        btnPermListener.setOnClickListener(v -> {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        });

        btnPermNotifications.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_POST_NOTIFICATIONS);
            }
        });

        btnPermBattery.setOnClickListener(v -> {
            try {
                Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        });

        // Bridge Start / Stop + Next / Prev Mode controls
        playBtn.setOnClickListener(v -> {
            p.toggle();
            if (p.isPlaying()) {
                AnalyticsTracker.trackEvent(this, "bridge_started");
                startForegroundService(new Intent(this, PlayerService.class));
            }
        });
        findViewById(R.id.next).setOnClickListener(v -> p.next());
        findViewById(R.id.prev).setOnClickListener(v -> p.previous());

        // Direct Google Maps launch button
        findViewById(R.id.btn_open_maps).setOnClickListener(v -> openGoogleMaps());

        // Buy Me a Coffee donation buttons (Header pill + Bottom card button)
        View.OnClickListener coffeeClick = v -> openCoffeeLink();
        findViewById(R.id.btn_coffee_header).setOnClickListener(coffeeClick);
        findViewById(R.id.btn_buy_coffee).setOnClickListener(coffeeClick);

        // Direct Mode cards
        mode1Card.setOnClickListener(v -> p.setMode(this, FakePlayer.MODE_1_SMART));
        mode2Card.setOnClickListener(v -> p.setMode(this, FakePlayer.MODE_2_CLEAN));
        mode3Card.setOnClickListener(v -> p.setMode(this, FakePlayer.MODE_3_EXACT));

        refreshPermissionButtons();
        updateModeCards();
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
        boolean playing = p.isPlaying();

        title.setText(t.title);
        artist.setText(t.artist);
        album.setText(t.album);

        bannerHint.setVisibility(p.isShowingModeBanner() ? View.VISIBLE : View.GONE);

        if (playing) {
            playBtn.setText("Stop Bridge");
            playBtn.setBackgroundResource(R.drawable.bg_btn_stop);
            statusBadge.setText("LIVE");
            statusBadge.setTextColor(0xFF15803D);
            statusBadge.setBackgroundResource(R.drawable.bg_badge_active);
        } else {
            playBtn.setText("Start Bridge");
            playBtn.setBackgroundResource(R.drawable.bg_btn_primary);
            statusBadge.setText("STOPPED");
            statusBadge.setTextColor(0xFF475569);
            statusBadge.setBackgroundResource(R.drawable.bg_badge_idle);
        }

        updateModeCards();
    }

    @Override
    public void onProgress() {
        // Seek bar intentionally removed for clean dashboard UI.
    }

    private void updateModeCards() {
        int currentMode = FakePlayer.get().getMode();
        activeModeLabel.setText(FakePlayer.getModeDisplayName(currentMode));

        styleModeCard(mode1Card, mode1Title, "Mode 1: Smart Dash", currentMode == FakePlayer.MODE_1_SMART);
        styleModeCard(mode2Card, mode2Title, "Mode 2: Clean Text", currentMode == FakePlayer.MODE_2_CLEAN);
        styleModeCard(mode3Card, mode3Title, "Mode 3: Exact Maps", currentMode == FakePlayer.MODE_3_EXACT);
    }

    private static void styleModeCard(LinearLayout card, TextView labelView, String baseLabel, boolean active) {
        card.setBackgroundResource(active ? R.drawable.bg_mode_active : R.drawable.bg_mode_inactive);
        labelView.setText((active ? "●  " : "○  ") + baseLabel);
        labelView.setTextColor(active ? 0xFF1565C0 : 0xFF1E293B);
    }

    private void refreshPermissionButtons() {
        boolean hasListener = isNotificationListenerEnabled();
        boolean hasPostNotif = Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        boolean hasBattery = isIgnoringBatteryOptimizations();

        btnPermListener.setVisibility(hasListener ? View.GONE : View.VISIBLE);
        btnPermNotifications.setVisibility(hasPostNotif ? View.GONE : View.VISIBLE);
        btnPermBattery.setVisibility(hasBattery ? View.GONE : View.VISIBLE);

        boolean allGranted = hasListener && hasPostNotif && hasBattery;
        permissionsCard.setVisibility(allGranted ? View.GONE : View.VISIBLE);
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

    // private void openCoffeeLink() {
    //     AnalyticsTracker.trackEvent(this, "coffee_clicked");
    //     String url = getString(R.string.coffee_url);
    //     try {
    //         startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    //     } catch (Exception e) {
    //         Toast.makeText(this, "Unable to open donation link", Toast.LENGTH_SHORT).show();
    //     }
    // }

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
}
