package com.luma.veil;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.Spanned;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;



public final class MainActivity extends Activity {

    private static final int NOTIFICATION_PERMISSION_REQUEST = 1001;
    private static final String TAG = "LumaVeil";

    private EditText hexInput;
    private SeekBar opacitySeekBar;
    private TextView opacityValue;
    private TextView statusTitle;
    private TextView statusDetail;
    private TextView filterActionButton;
    private View permissionCard;
    private boolean suppressControlEvents;
    private String pendingFilterHex;
    private boolean stateReceiverRegistered;

    private final BroadcastReceiver serviceStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (OverlayService.ACTION_STATE_CHANGED.equals(intent.getAction())) {
                Log.i(
                    TAG,
                    "Service broadcast: R=" + intent.getIntExtra(OverlayService.EXTRA_RUNNING, 0)
                        + ", OP=" + intent.getIntExtra(OverlayService.EXTRA_OVERLAY_PERMISSION, 0)
                );
                refreshUiFromSettings();
            }
        }
    };

    private boolean hasOverlayPermission() {
        boolean granted = OverlayCompat.hasPermission(this);
        FilterSettings.setOverlayPermission(this, granted);
        if (!granted) {
            stopService(new Intent(this, OverlayService.class));
        }
        return granted;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window window = getWindow();
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (Build.VERSION.SDK_INT >= 30) {
            Api30Insets.prepareWindow(window);
        }
        buildScreen();
        loadControls();
        refreshStatus();
        logStorageSnapshot();
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerStateReceiver();
        reconcileStateOnResume();
    }

    @Override
    protected void onPause() {
        unregisterStateReceiver();
        super.onPause();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        refreshUiFromSettings();
    }

    private void registerStateReceiver() {
        if (stateReceiverRegistered) {
            return;
        }
        IntentFilter filter = new IntentFilter(OverlayService.ACTION_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(serviceStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(serviceStateReceiver, filter);
        }
        stateReceiverRegistered = true;
    }

    private void unregisterStateReceiver() {
        if (!stateReceiverRegistered) {
            return;
        }
        try {
            unregisterReceiver(serviceStateReceiver);
        } catch (IllegalArgumentException ignored) {
        }
        stateReceiverRegistered = false;
    }

    private void reconcileStateOnResume() {
        boolean granted = OverlayCompat.hasPermission(this);
        FilterSettings.setOverlayPermission(this, granted);
        if (!granted) {
            stopService(new Intent(this, OverlayService.class));
        } else if (FilterSettings.load(this).enabled) {
            try {
                startOverlayService(OverlayService.ACTION_REFRESH);
            } catch (RuntimeException error) {
                Log.e(TAG, "Unable to restore the running filter service.", error);
                FilterSettings.setEnabled(this, false);
            }
        }
        refreshUiFromSettings();
        logStorageSnapshot();
    }

    private void refreshUiFromSettings() {
        if (statusTitle == null) {
            return;
        }
        loadControls();
        refreshStatus();
    }

    private void logStorageSnapshot() {
        File settings = new File(getFilesDir(), "luma-veil.json");
        File dataDir = getFilesDir().getParentFile();
        File cache = dataDir == null ? null : new File(dataDir, "cache");
        File codeCache = Build.VERSION.SDK_INT >= 21 && dataDir != null
            ? new File(dataDir, "code_cache")
            : null;
        Log.i(
            TAG,
            "Storage snapshot: settings=" + settings.length() + "B at " + settings.getAbsolutePath()
                + "; cacheDir=" + directorySize(cache) + "B [" + directorySummary(cache) + "]"
                + "; codeCacheDir=" + directorySize(codeCache) + "B [" + directorySummary(codeCache) + "]"
        );
    }

    private static long directorySize(File directory) {
        if (directory == null || !directory.exists()) {
            return 0L;
        }
        if (directory.isFile()) {
            return directory.length();
        }
        File[] children = directory.listFiles();
        if (children == null) {
            return 0L;
        }
        long total = 0L;
        for (File child : children) {
            total += directorySize(child);
        }
        return total;
    }

    private static String directorySummary(File directory) {
        if (directory == null || !directory.exists()) {
            return "unavailable";
        }
        File[] children = directory.listFiles();
        if (children == null || children.length == 0) {
            return "empty";
        }
        StringBuilder summary = new StringBuilder();
        int count = Math.min(children.length, 8);
        for (int i = 0; i < count; i++) {
            if (summary.length() > 0) {
                summary.append(", ");
            }
            summary.append(children[i].getName())
                .append("=")
                .append(directorySize(children[i]))
                .append("B");
        }
        if (children.length > count) {
            summary.append(", +").append(children.length - count).append(" more");
        }
        return summary.toString();
    }

    private void buildScreen() {
        setContentView(R.layout.activity_main);
        ScrollView scroll = (ScrollView) findViewById(R.id.main_scroll);
        if (Build.VERSION.SDK_INT >= 30) {
            Api30Insets.apply(scroll);
        }

        hexInput = (EditText) findViewById(R.id.hex_input);
        opacitySeekBar = (SeekBar) findViewById(R.id.opacity_seek_bar);
        opacityValue = (TextView) findViewById(R.id.opacity_value);
        statusTitle = (TextView) findViewById(R.id.status_title);
        statusDetail = (TextView) findViewById(R.id.status_detail);
        filterActionButton = (TextView) findViewById(R.id.filter_action_button);
        permissionCard = findViewById(R.id.permission_card);

        hexInput.setFilters(new InputFilter[] {
            new InputFilter.LengthFilter(6),
            new InputFilter() {
                @Override
                public CharSequence filter(
                    CharSequence source, int start, int end,
                    Spanned dest, int dstart, int dend
                ) {
                    StringBuilder output = new StringBuilder(end - start);
                    for (int i = start; i < end; i++) {
                        char value = source.charAt(i);
                        if (!isHexDigit(value)) {
                            return "";
                        }
                        output.append(Character.toUpperCase(value));
                    }
                    return output.toString();
                }
            }
        });

        findViewById(R.id.permission_action_button).setOnClickListener(
            view -> openOverlayPermissionSettings()
        );
        filterActionButton.setOnClickListener(view -> toggleFilter());

        opacitySeekBar.setMax(80);
        tintSeekBar(opacitySeekBar);
        opacitySeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                opacityValue.setText(getString(R.string.opacity_value, progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                FilterSettings current = FilterSettings.load(MainActivity.this);
                new FilterSettings(
                    current.hexColor,
                    seekBar.getProgress(),
                    current.enabled,
                    current.overlayPermissionGranted
                ).save(MainActivity.this);
                refreshRunningService();
            }
        });

        hexInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable value) {
                if (!suppressControlEvents) {
                    applyValidHexInput(value.toString());
                }
            }
        });

        hexInput.setOnFocusChangeListener((view, hasFocus) -> {
            if (!hasFocus) {
                String normalized = FilterSettings.normalizeHex(hexInput.getText().toString());
                if (normalized != null) {
                    hexInput.setError(null);
                    saveSelectedColor(normalized);
                }
            }
        });
    }

    private void loadControls() {
        FilterSettings settings = FilterSettings.load(this);
        suppressControlEvents = true;
        hexInput.setText(settings.hexColor);
        opacitySeekBar.setProgress(settings.opacityPercent);
        opacityValue.setText(getString(R.string.opacity_value, settings.opacityPercent));
        suppressControlEvents = false;
    }

    private void toggleFilter() {
        if (FilterSettings.load(this).enabled) {
            stopFilter();
        } else {
            applyFilter();
        }
    }

    private void applyFilter() {
        String normalized = FilterSettings.normalizeHex(hexInput.getText().toString());
        if (normalized == null) {
            hexInput.setError(getString(R.string.error_invalid_hex));
            return;
        }
        if (!hasOverlayPermission()) {
            Toast.makeText(this, R.string.toast_allow_display, Toast.LENGTH_LONG).show();
            openOverlayPermissionSettings();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            pendingFilterHex = normalized;
            Toast.makeText(
                this,
                R.string.toast_notifications_needed,
                Toast.LENGTH_LONG
            ).show();
            requestPermissions(
                new String[] { Manifest.permission.POST_NOTIFICATIONS },
                NOTIFICATION_PERMISSION_REQUEST
            );
            return;
        }
        startFilter(normalized);
    }

    private void startFilter(String normalized) {
        new FilterSettings(
            normalized,
            opacitySeekBar.getProgress(),
            false,
            true
        ).save(this);
        try {
            startOverlayService(OverlayService.ACTION_APPLY);
            refreshUiFromSettings();
            Toast.makeText(this, R.string.toast_starting, Toast.LENGTH_SHORT).show();
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to request the foreground filter service.", error);
            FilterSettings.setEnabled(this, false);
            refreshUiFromSettings();
            Toast.makeText(this, R.string.toast_start_failed, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(
        int requestCode,
        String[] permissions,
        int[] grantResults
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != NOTIFICATION_PERMISSION_REQUEST || pendingFilterHex == null) {
            return;
        }

        String normalized = pendingFilterHex;
        pendingFilterHex = null;
        if (grantResults.length == 0 || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(
                this,
                getString(R.string.toast_notifications_disabled),
                Toast.LENGTH_LONG
            ).show();
        }
        startFilter(normalized);
    }

    private void stopFilter() {
        FilterSettings.setEnabled(this, false);
        stopService(new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_STOP));
        refreshStatus();
        Toast.makeText(this, R.string.toast_filter_off, Toast.LENGTH_SHORT).show();
    }

    private void refreshRunningService() {
        if (FilterSettings.load(this).enabled && hasOverlayPermission()) {
            startOverlayService(OverlayService.ACTION_REFRESH);
        }
        refreshStatus();
    }

    private void startOverlayService(String action) {
        Intent intent = new Intent(this, OverlayService.class).setAction(action);
        OverlayCompat.startService(this, intent);
    }

    private void openOverlayPermissionSettings() {
        if (Build.VERSION.SDK_INT >= 23) {
            Intent intent = new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())
            );
            startActivity(intent);
        }
    }

    private void applyValidHexInput(String value) {
        String normalized = FilterSettings.normalizeHex(value);
        if (normalized == null) {
            return;
        }
        hexInput.setError(null);
        saveSelectedColor(normalized);
    }

    private void saveSelectedColor(String normalized) {
        FilterSettings current = FilterSettings.load(this);
        boolean changed = !normalized.equals(current.hexColor);
        if (changed) {
            new FilterSettings(
                normalized,
                current.opacityPercent,
                current.enabled,
                current.overlayPermissionGranted
            ).save(this);
            if (current.enabled && hasOverlayPermission()) {
                startOverlayService(OverlayService.ACTION_REFRESH);
            }
        }
    }

    private void tintSeekBar(SeekBar seekBar) {
        if (Build.VERSION.SDK_INT >= 21) {
            int accent = getResources().getColor(R.color.accent);
            int border = getResources().getColor(R.color.border);
            int accentBorder = getResources().getColor(R.color.accent_border);
            seekBar.setProgressTintList(ColorStateList.valueOf(accent));
            seekBar.setThumbTintList(ColorStateList.valueOf(accentBorder));
            seekBar.setProgressBackgroundTintList(ColorStateList.valueOf(border));
        }
    }

    private void refreshStatus() {
        boolean hasPermission = hasOverlayPermission();
        FilterSettings settings = FilterSettings.load(this);
        permissionCard.setVisibility(hasPermission ? View.GONE : View.VISIBLE);

        if (settings.enabled) {
            filterActionButton.setText(R.string.action_turn_off);
            filterActionButton.setTextColor(getResources().getColor(R.color.text_primary));
            filterActionButton.setBackgroundResource(R.drawable.bg_button_secondary);
            filterActionButton.setContentDescription(getString(R.string.action_turn_off));
        } else {
            filterActionButton.setText(R.string.action_turn_on);
            filterActionButton.setTextColor(getResources().getColor(R.color.accent_text));
            filterActionButton.setBackgroundResource(R.drawable.bg_button_primary);
            filterActionButton.setContentDescription(getString(R.string.action_turn_on));
        }

        if (!hasPermission) {
            statusTitle.setText(R.string.status_off_title);
            statusDetail.setText(R.string.status_permission_missing);
        } else if (!settings.enabled) {
            statusTitle.setText(R.string.status_off_title);
            statusDetail.setText(R.string.status_off_detail);
        } else {
            statusTitle.setText(R.string.status_on_title);
            statusDetail.setText(R.string.status_on_detail);
        }
    }

    private static boolean isHexDigit(char value) {
        return (value >= 48 && value <= 57)
            || (value >= 65 && value <= 70)
            || (value >= 97 && value <= 102);
    }

    private static final class Api30Insets {
        private static void prepareWindow(Window window) {
            window.setDecorFitsSystemWindows(false);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
        }
        private static void apply(ScrollView scroll) {
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
                android.graphics.Insets ime = insets.getInsets(android.view.WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
                return insets;
            });
            scroll.requestApplyInsets();
        }
    }

}
