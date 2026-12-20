package com.kima.independent;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

public final class HomeActivity extends Activity {
    private static final int CAMERA_REQUEST = 1;
    private static final int[] INTERVALS = { 350, 1000, 2000, 3000 };
    private static final int BACKGROUND = 0xFF111412;
    private static final int CARD = 0xFF1B211D;
    private static final int BORDER = 0xFF333E35;
    private static final int TEXT = 0xFFF2F7F2;
    private static final int MUTED = 0xFFBAC7BC;
    private static final int ACCENT = 0xFFBBF58B;
    private static final int INK = 0xFF162012;

    private TextView status;
    private TextView hint;
    private Button trackingAction;
    private Spinner mode;
    private SeekBar distance;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);

        SharedPreferences settings = getSharedPreferences("scroll", MODE_PRIVATE);
        LinearLayout viewport = column();
        viewport.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        viewport.setPadding(dp(20), dp(28), dp(20), dp(24));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BACKGROUND);
        scroll.setFillViewport(true);
        scroll.addView(viewport);
        setContentView(scroll);
        LinearLayout content = column();
        viewport.addView(content, new LinearLayout.LayoutParams(
                Math.min(getResources().getDisplayMetrics().widthPixels - dp(40), dp(520)),
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = text(getString(R.string.app_name), 40, TEXT, true);
        title.setLetterSpacing(-0.035f);
        add(content, title, 0);
        add(content, text("Hands-free scrolling", 16, MUTED, false), 4);

        LinearLayout trackingCard = card(content, 24);
        status = text("", 14, ACCENT, true);
        add(trackingCard, status, 0);
        add(trackingCard, text("Head tracking", 24, TEXT, true), 8);
        hint = text("", 15, MUTED, false);
        hint.setLineSpacing(dp(3), 1f);
        add(trackingCard, hint, 6);

        trackingAction = new Button(this);
        trackingAction.setAllCaps(false);
        trackingAction.setTextColor(INK);
        trackingAction.setTextSize(16);
        trackingAction.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        trackingAction.setMinHeight(dp(52));
        trackingAction.setPadding(dp(16), dp(12), dp(16), dp(12));
        trackingAction.setStateListAnimator(null);
        trackingAction.setBackground(new RippleDrawable(ColorStateList.valueOf(0x30162012),
                rounded(ACCENT, 16, ACCENT), null));
        trackingAction.setOnClickListener(view -> handleTrackingAction());
        add(trackingCard, trackingAction, 18);

        LinearLayout scrollCard = card(content, 12);
        add(scrollCard, text("Scrolling", 19, TEXT, true), 0);
        TextView intervalLabel = text("Interval", 15, MUTED, false);
        add(scrollCard, intervalLabel, 14);
        mode = new Spinner(this, Spinner.MODE_DROPDOWN);
        mode.setId(View.generateViewId());
        intervalLabel.setLabelFor(mode.getId());
        ArrayAdapter<String> choices = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                new String[] { "Continuous", "Every second", "Every 2 seconds", "Every 3 seconds" });
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        mode.setAdapter(choices);
        mode.setSelection(settings.getInt("mode", 0));
        mode.setMinimumHeight(dp(48));
        mode.setPopupBackgroundDrawable(rounded(CARD, 12, BORDER));
        add(scrollCard, mode, 2);

        View divider = new View(this);
        divider.setBackgroundColor(BORDER);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        dividerParams.topMargin = dp(6);
        scrollCard.addView(divider, dividerParams);

        LinearLayout distanceRow = new LinearLayout(this);
        distanceRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView distanceLabel = text("Distance", 15, MUTED, false);
        distanceRow.addView(distanceLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView percent = text("", 15, TEXT, true);
        distanceRow.addView(percent);
        add(scrollCard, distanceRow, 14);

        distance = new SeekBar(this);
        distance.setId(View.generateViewId());
        distanceLabel.setLabelFor(distance.getId());
        distance.setMax(24);
        distance.setMinHeight(dp(48));
        distance.setProgressTintList(ColorStateList.valueOf(ACCENT));
        distance.setThumbTintList(ColorStateList.valueOf(ACCENT));
        distance.setProgressBackgroundTintList(ColorStateList.valueOf(BORDER));
        distance.setProgress(settings.getInt("distance", 8));
        updateDistanceLabel(percent, distance.getProgress());
        distance.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                updateDistanceLabel(percent, value);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) { }

            @Override
            public void onStopTrackingTouch(SeekBar bar) { }
        });
        add(scrollCard, distance, 2);

        Button settingsLink = new Button(this, null, android.R.attr.borderlessButtonStyle);
        settingsLink.setText("Accessibility settings");
        settingsLink.setAllCaps(false);
        settingsLink.setTextColor(MUTED);
        settingsLink.setTextSize(14);
        settingsLink.setMinHeight(dp(48));
        settingsLink.setOnClickListener(view -> openAccessibilitySettings());
        add(content, settingsLink, 8);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        HeadScrollService.stateChanged = this::refreshStatus;
    }

    @Override
    protected void onPause() {
        HeadScrollService.stateChanged = null;
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == CAMERA_REQUEST && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            beginTracking();
        } else if (request == CAMERA_REQUEST) {
            hint.setText("Allow camera access to track head movement.");
        }
    }

    private void handleTrackingAction() {
        HeadScrollService service = HeadScrollService.connected;
        if (service == null) {
            openAccessibilitySettings();
        } else if (service.hasSession()) {
            service.stopTracking();
        } else if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.CAMERA }, CAMERA_REQUEST);
        } else {
            beginTracking();
        }
    }

    private void beginTracking() {
        HeadScrollService service = HeadScrollService.connected;
        if (service == null) {
            refreshStatus();
            return;
        }
        int selection = mode.getSelectedItemPosition();
        int amount = distance.getProgress();
        getSharedPreferences("scroll", MODE_PRIVATE).edit()
                .putInt("mode", selection).putInt("distance", amount).apply();
        if (!service.startTracking(INTERVALS[selection], (6 + amount) / 100f)) {
            hint.setText("Couldn’t open the camera. Close other camera apps and try again.");
        }
    }

    private void refreshStatus() {
        HeadScrollService service = HeadScrollService.connected;
        boolean sessionActive = service != null && service.hasSession();
        boolean tracking = sessionActive && service.isTracking();
        if (service == null) {
            status.setText("Setup needed");
            hint.setText("Enable KIMA in Android’s accessibility settings to get started.");
            trackingAction.setText("Set up KIMA");
        } else if (tracking) {
            boolean calibrating = service.isCalibrating();
            status.setText(calibrating ? "Calibrating…" : "Tracking on");
            hint.setText(calibrating ? "Face the camera and hold your head level."
                    : "Tilt to scroll. Use the floating button to pause.");
            trackingAction.setText("Stop tracking");
        } else if (sessionActive) {
            status.setText("Paused");
            hint.setText("Use the floating button to resume.");
            trackingAction.setText("Stop tracking");
        } else {
            status.setText("Tracking off");
            hint.setText("Tilt your head up or down to scroll. Start with your head level.");
            trackingAction.setText("Start tracking");
        }
        status.setTextColor(tracking ? ACCENT : MUTED);
        mode.setEnabled(!sessionActive);
        distance.setEnabled(!sessionActive);
    }

    private void openAccessibilitySettings() {
        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void updateDistanceLabel(TextView label, int value) {
        label.setText(getString(R.string.distance_percent, 6 + value));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout card(LinearLayout parent, int margin) {
        LinearLayout layout = column();
        layout.setPadding(dp(18), dp(16), dp(18), dp(16));
        layout.setBackground(rounded(CARD, 20, BORDER));
        add(parent, layout, margin);
        return layout;
    }

    private GradientDrawable rounded(int color, int radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        if (bold) {
            text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        return text;
    }

    private void add(LinearLayout parent, View child, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(margin);
        parent.addView(child, params);
    }
}
