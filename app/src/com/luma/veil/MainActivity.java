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
import android.text.TextWatcher;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final int NOTIFICATION_PERMISSION_REQUEST = 1001;

    private EditText hexInput;
    private SeekBar opacitySeekBar;
    private TextView opacityValue;
    private TextView statusTitle;
    private TextView statusDetail;
    private TextView filterActionButton;
    private LinearLayout permissionCard;
    private boolean suppressControlEvents;
    private String pendingFilterHex;
    private boolean stateReceiverRegistered;

    private final BroadcastReceiver serviceStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (OverlayService.ACTION_STATE_CHANGED.equals(intent.getAction())) {
                refreshUiFromSettings();
            }
        }
    };

    private FilterSettings readCurrentSettings() {
        boolean granted = OverlayCompat.hasPermission(this);
        FilterSettings settings = FilterSettings.setOverlayPermission(this, granted);
        if (!granted) {
            stopService(new Intent(this, OverlayService.class));
        }
        return settings;
    }

    private boolean hasOverlayPermission() {
        return readCurrentSettings().overlayPermissionGranted;
    }

    private void applyDarkSystemBars(Window window) {
        int flags = window.getDecorView().getSystemUiVisibility();
        flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        window.getDecorView().setSystemUiVisibility(flags);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 21) {
            int systemBarColor = getResources().getColor(R.color.screen_background);
            window.setStatusBarColor(systemBarColor);
            window.setNavigationBarColor(systemBarColor);
        }
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (Build.VERSION.SDK_INT >= 30) {
            Api30Insets.prepareWindow(window);
        }
        applyDarkSystemBars(window);
        bindViews();
        refreshUiFromSettings();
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
        syncRunningState(true);
    }

    private void refreshUiFromSettings() {
        if (statusTitle == null) {
            return;
        }
        FilterSettings settings = readCurrentSettings();
        loadControls(settings);
        refreshStatus(settings);
    }

    private void bindViews() {
        setContentView(R.layout.activity_main);
        ScrollView scroll = findViewById(R.id.main_scroll);
        hexInput = findViewById(R.id.hex_input);
        opacitySeekBar = findViewById(R.id.opacity_seek_bar);
        opacityValue = findViewById(R.id.opacity_value);
        statusTitle = findViewById(R.id.status_title);
        statusDetail = findViewById(R.id.status_detail);
        filterActionButton = findViewById(R.id.filter_action_button);
        permissionCard = findViewById(R.id.permission_card);

        findViewById(R.id.permission_action_button).setOnClickListener(
            view -> openOverlayPermissionSettings()
        );
        filterActionButton.setOnClickListener(view -> toggleFilter());

        if (Build.VERSION.SDK_INT >= 30) {
            Api30Insets.apply(scroll);
        }
        tintSeekBar(opacitySeekBar);

        InputFilter[] existingFilters = hexInput.getFilters();
        InputFilter[] colorFilters = new InputFilter[existingFilters.length + 1];
        System.arraycopy(existingFilters, 0, colorFilters, 0, existingFilters.length);
        colorFilters[existingFilters.length] = new InputFilter() {
            @Override
            public CharSequence filter(
                CharSequence source, int start, int end,
                Spanned dest, int dstart, int dend
            ) {
                StringBuilder output = new StringBuilder(end - start);
                for (int i = start; i < end; i++) {
                    char value = source.charAt(i);
                    if (!FilterSettings.isHexDigit(value)) {
                        return "";
                    }
                    output.append(Character.toUpperCase(value));
                }
                return output.toString();
            }
        };
        hexInput.setFilters(colorFilters);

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
                String normalized = currentHexColor();
                if (normalized != null) {
                    hexInput.setError(null);
                    saveSelectedColor(normalized);
                }
            }
        });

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
                FilterSettings current = readCurrentSettings();
                int opacity = seekBar.getProgress();
                if (current.opacityPercent == opacity) {
                    refreshStatus(current);
                    return;
                }
                FilterSettings next = new FilterSettings(
                    current.hexColor,
                    opacity,
                    current.enabled,
                    current.overlayPermissionGranted
                );
                next.save(MainActivity.this);
                refreshRunningService(next);
            }
        });
    }

    private void loadControls(FilterSettings settings) {
        suppressControlEvents = true;
        try {
            hexInput.setText(settings.hexColor);
            opacitySeekBar.setProgress(settings.opacityPercent);
            opacityValue.setText(getString(R.string.opacity_value, settings.opacityPercent));
        } finally {
            suppressControlEvents = false;
        }
    }

    private void toggleFilter() {
        if (readCurrentSettings().enabled) {
            stopFilter();
        } else {
            applyFilter();
        }
    }

    private void applyFilter() {
        String normalized = currentHexColor();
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
            Toast.makeText(this, R.string.toast_notifications_needed, Toast.LENGTH_LONG).show();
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
                R.string.toast_notifications_disabled,
                Toast.LENGTH_LONG
            ).show();
        }
        startFilter(normalized);
    }

    private void stopFilter() {
        FilterSettings settings = FilterSettings.setEnabled(this, false);
        stopService(new Intent(this, OverlayService.class));
        loadControls(settings);
        refreshStatus(settings);
        Toast.makeText(this, R.string.toast_filter_off, Toast.LENGTH_SHORT).show();
    }

    private void refreshRunningService(FilterSettings settings) {
        if (settings.enabled) {
            try {
                startOverlayService(OverlayService.ACTION_REFRESH);
            } catch (RuntimeException error) {
                settings = settings.withEnabled(false);
                settings.save(this);
            }
        }
        refreshStatus(settings);
    }

    private void syncRunningState(boolean reloadControls) {
        FilterSettings settings = readCurrentSettings();
        if (settings.enabled) {
            try {
                startOverlayService(OverlayService.ACTION_REFRESH);
            } catch (RuntimeException error) {
                settings = settings.withEnabled(false);
                settings.save(this);
            }
        }
        if (reloadControls) {
            loadControls(settings);
        }
        refreshStatus(settings);
    }

    private String currentHexColor() {
        return FilterSettings.normalizeHex(hexInput.getText().toString());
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
        FilterSettings current = readCurrentSettings();
        boolean changed = !normalized.equals(current.hexColor);
        if (changed) {
            FilterSettings next = new FilterSettings(
                normalized,
                current.opacityPercent,
                current.enabled,
                current.overlayPermissionGranted
            );
            next.save(this);
            if (current.enabled) {
                refreshRunningService(next);
            }
        }
    }

    private void tintSeekBar(SeekBar seekBar) {
        if (Build.VERSION.SDK_INT >= 21) {
            seekBar.setProgressTintList(
                ColorStateList.valueOf(getResources().getColor(R.color.accent))
            );
            seekBar.setThumbTintList(
                ColorStateList.valueOf(getResources().getColor(R.color.accent_border))
            );
            seekBar.setProgressBackgroundTintList(
                ColorStateList.valueOf(getResources().getColor(R.color.border))
            );
        }
    }

    private void refreshStatus(FilterSettings settings) {
        boolean hasPermission = settings.overlayPermissionGranted;
        permissionCard.setVisibility(hasPermission ? View.GONE : View.VISIBLE);

        boolean enabled = hasPermission && settings.enabled;
        if (enabled) {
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

        statusTitle.setText(
            enabled ? R.string.status_on_title : R.string.status_off_title
        );
        int detail = enabled
            ? R.string.status_on_detail
            : hasPermission ? R.string.status_off_detail : R.string.status_permission_missing;
        statusDetail.setText(detail);
    }

    private static final class Api30Insets {
        private static void prepareWindow(Window window) {
            window.setDecorFitsSystemWindows(false);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.setNavigationBarContrastEnforced(false);
        }

        private static void apply(ScrollView scroll) {
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars =
                    insets.getInsets(android.view.WindowInsets.Type.systemBars());
                android.graphics.Insets ime =
                    insets.getInsets(android.view.WindowInsets.Type.ime());
                view.setPadding(
                    bars.left,
                    bars.top,
                    bars.right,
                    Math.max(bars.bottom, ime.bottom)
                );
                return insets;
            });
            scroll.requestApplyInsets();
        }
    }
}
