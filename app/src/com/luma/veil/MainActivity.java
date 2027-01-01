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
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;



public final class MainActivity extends Activity {

    private static final int BG = 0xFF0C1218;
    private static final int S = 0xFF141D25;
    private static final int SR = 0xFF1D2933;
    private static final int B = 0xFF2B3944;
    private static final int PT = 0xFFF0F3F2;
    private static final int ST = 0xFFA5B2B8;
    private static final int A = 0xFFE8B978;
    private static final int AT = 0xFF211B14;
    private static final int AB = 0xFFF3D09D;
    private static final int NOTIFICATION_PERMISSION_REQUEST = 1001;
    private static final String TAG = "LumaVeil";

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
            window.setStatusBarColor(BG);
            window.setNavigationBarColor(BG);
        }
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (Build.VERSION.SDK_INT >= 30) {
            Api30Insets.prepareWindow(window);
        }
        applyDarkSystemBars(window);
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
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(22), dp(20), dp(28));
        page.setBackgroundColor(BG);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(BG);
        scroll.addView(page);
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= 30) {
            Api30Insets.apply(scroll);
        }

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic);
        logo.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        logo.setContentDescription("LumaVeil logo");
        brandRow.addView(logo, new LinearLayout.LayoutParams(dp(52), dp(52)));
        brandRow.addView(spaceHorizontal(12));

        LinearLayout brandCopy = new LinearLayout(this);
        brandCopy.setOrientation(LinearLayout.VERTICAL);
        TextView eyebrow = label("NIGHT DISPLAY COMFORT", 10, A, true);
        if (Build.VERSION.SDK_INT >= 21) {
            eyebrow.setLetterSpacing(0.1f);
        }
        brandCopy.addView(eyebrow);
        brandCopy.addView(space(3));
        brandCopy.addView(label("LumaVeil", 27, PT, true));
        brandCopy.addView(space(2));
        brandCopy.addView(label(
            "A calmer screen for late-night reading.",
            13,
            ST
        ));
        brandRow.addView(brandCopy, new LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        ));
        page.addView(brandRow);
        page.addView(space(20));

        LinearLayout statusCard = card();
        statusTitle = label("Filter is off", 16, PT, true);
        statusDetail = label(
            "Choose a color and intensity, then turn the filter on.",
            13,
            ST
        );
        statusCard.addView(statusTitle);
        statusCard.addView(space(5));
        statusCard.addView(statusDetail);
        page.addView(statusCard);
        page.addView(space(12));

        permissionCard = card();
        permissionCard.addView(label("Display access needed", 15, PT, true));
        permissionCard.addView(space(4));
        permissionCard.addView(label(
            "Allow LumaVeil to appear over other apps so the screen tint can work.",
            13,
            ST
        ));
        permissionCard.addView(space(11));
        permissionCard.addView(actionButton(
            "Allow display access",
            true,
            this::openOverlayPermissionSettings
        ));
        page.addView(permissionCard);
        page.addView(space(12));

        LinearLayout settingsCard = card();
        settingsCard.addView(label("FILTER SETTINGS", 11, A, true));
        settingsCard.addView(space(14));
        settingsCard.addView(label("Color", 15, PT, true));
        settingsCard.addView(space(7));

        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        colorRow.setGravity(Gravity.CENTER_VERTICAL);

        hexInput = new EditText(this);
        hexInput.setSingleLine(true);
        hexInput.setInputType(
            InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        );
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
        hexInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        hexInput.setHint("RRGGBB");
        hexInput.setHintTextColor(Color.rgb(105, 115, 128));
        hexInput.setTextColor(PT);
        hexInput.setTextSize(15f);
        hexInput.setPadding(dp(14), dp(11), dp(14), dp(11));
        hexInput.setBackground(rounded(SR, dp(12), B));
        hexInput.setContentDescription("Paste a six-digit HEX color code");
        colorRow.addView(hexInput, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(48)
        ));

        settingsCard.addView(colorRow);
        settingsCard.addView(space(5));
        settingsCard.addView(label(
            "Paste a six-digit HEX color code, for example FF8800.",
            12,
            ST
        ));
        settingsCard.addView(divider());
        settingsCard.addView(space(13));

        LinearLayout intensityHeader = new LinearLayout(this);
        intensityHeader.setOrientation(LinearLayout.HORIZONTAL);
        intensityHeader.setGravity(Gravity.CENTER_VERTICAL);
        intensityHeader.addView(
            label("Filter strength", 15, PT, true),
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        );
        opacityValue = label("38%", 14, A, true);
        intensityHeader.addView(opacityValue);
        settingsCard.addView(intensityHeader);
        settingsCard.addView(space(3));
        settingsCard.addView(label(
            "Adjust how strongly the selected color is applied.",
            12,
            ST
        ));

        opacitySeekBar = new SeekBar(this);
        opacitySeekBar.setMax(80);
        tintSeekBar(opacitySeekBar);
        opacitySeekBar.setContentDescription("Filter intensity");
        opacitySeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                opacityValue.setText(progress + "%");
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
        settingsCard.addView(opacitySeekBar);
        page.addView(settingsCard);
        page.addView(space(14));

        filterActionButton = actionButton(
            "Turn on filter",
            true,
            this::toggleFilter
        );
        page.addView(filterActionButton, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(50)
        ));
        page.addView(space(14));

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
        opacityValue.setText(settings.opacityPercent + "%");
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
            hexInput.setError("Enter exactly six HEX digits, such as FF8800");
            return;
        }
        if (!hasOverlayPermission()) {
            Toast.makeText(this, "Allow display access first.", Toast.LENGTH_LONG).show();
            openOverlayPermissionSettings();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            pendingFilterHex = normalized;
            Toast.makeText(
                this,
                "Allow notifications to see when the filter is running.",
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
            Toast.makeText(this, "LumaVeil is starting.", Toast.LENGTH_SHORT).show();
        } catch (RuntimeException error) {
            Log.e(TAG, "Unable to request the foreground filter service.", error);
            FilterSettings.setEnabled(this, false);
            refreshUiFromSettings();
            Toast.makeText(this, "LumaVeil could not start. Check overlay access.", Toast.LENGTH_LONG).show();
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
                "Notifications are disabled. Android may show the running service only in Task Manager.",
                Toast.LENGTH_LONG
            ).show();
        }
        startFilter(normalized);
    }

    private void stopFilter() {
        FilterSettings.setEnabled(this, false);
        stopService(new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_STOP));
        refreshStatus();
        Toast.makeText(this, "Filter turned off.", Toast.LENGTH_SHORT).show();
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
            seekBar.setProgressTintList(ColorStateList.valueOf(A));
            seekBar.setThumbTintList(ColorStateList.valueOf(AB));
            seekBar.setProgressBackgroundTintList(ColorStateList.valueOf(B));
        }
    }

    private void refreshStatus() {
        boolean hasPermission = hasOverlayPermission();
        FilterSettings settings = FilterSettings.load(this);
        permissionCard.setVisibility(hasPermission ? View.GONE : View.VISIBLE);

        if (settings.enabled) {
            filterActionButton.setText("Turn off filter");
            filterActionButton.setTextColor(PT);
            filterActionButton.setBackground(rounded(SR, dp(12), B));
            filterActionButton.setContentDescription("Turn off filter");
        } else {
            filterActionButton.setText("Turn on filter");
            filterActionButton.setTextColor(AT);
            filterActionButton.setBackground(rounded(A, dp(12), A));
            filterActionButton.setContentDescription("Turn on filter");
        }

        if (!hasPermission) {
            statusTitle.setText("Filter is off");
            statusDetail.setText("Display access is unavailable. Allow display access to start the filter again.");
        } else if (!settings.enabled) {
            statusTitle.setText("Filter is off");
            statusDetail.setText("Choose a color and intensity, then turn the filter on.");
        } else {
            statusTitle.setText("Filter is on");
            statusDetail.setText("Your latest selected color is active across other apps.");
        }
    }

    private LinearLayout card() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(16), dp(16), dp(16));
        panel.setBackground(rounded(S, dp(18), B));
        return panel;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setIncludeFontPadding(false);
        if (bold) {
            text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        text.setLineSpacing(dp(2), 1f);
        return text;
    }

    private TextView label(String value, int size, int color) {
        return label(value, size, color, false);
    }

    private TextView actionButton(String title, boolean primary, Runnable action) {
        TextView button = new TextView(this);
        button.setText(title);
        button.setTextSize(13f);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(42));
        button.setPadding(dp(9), dp(10), dp(9), dp(10));
        button.setTextColor(primary ? AT : PT);
        button.setBackground(rounded(
            primary ? A : SR,
            dp(12),
            primary ? A : B
        ));
        button.setClickable(true);
        button.setFocusable(true);
        button.setContentDescription(title);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private View divider() {
        View line = new View(this);
        line.setLayoutParams(new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(1)
        ));
        line.setBackgroundColor(B);
        return line;
    }

    private GradientDrawable rounded(int color, int radius, int borderColor) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        drawable.setStroke(dp(1), borderColor);
        return drawable;
    }

    private View space(int heightDp) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(heightDp)
        ));
        return view;
    }

    private View spaceHorizontal(int widthDp) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp), 1));
        return view;
    }

    private static boolean isHexDigit(char value) {
        return (value >= 48 && value <= 57)
            || (value >= 65 && value <= 70)
            || (value >= 97 && value <= 102);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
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
                view.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,ime.bottom));
                return insets;
            });
            scroll.requestApplyInsets();
        }
    }

}
