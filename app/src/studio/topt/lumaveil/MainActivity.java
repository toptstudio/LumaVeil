package studio.topt.lumaveil;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import studio.topt.lumaveil.data.FilterSettings;
import studio.topt.lumaveil.overlay.OverlayService;
import studio.topt.lumaveil.theme.ThemeModeDetector;

public final class MainActivity extends Activity {
    private static final int BACKGROUND = Color.rgb(4, 6, 9);
    private static final int SURFACE = Color.rgb(15, 18, 23);
    private static final int SURFACE_RAISED = Color.rgb(23, 28, 35);
    private static final int BORDER = Color.rgb(34, 40, 49);
    private static final int PRIMARY_TEXT = Color.rgb(245, 246, 248);
    private static final int SECONDARY_TEXT = Color.rgb(162, 171, 184);
    private static final int ACCENT = Color.rgb(235, 174, 104);
    private static final int ACCENT_TRACK = Color.rgb(75, 51, 30);

    private EditText hexInput;
    private SeekBar opacitySeekBar;
    private TextView opacityValue;
    private Switch autoThemeSwitch;
    private TextView statusTitle;
    private TextView statusDetail;
    private LinearLayout permissionCard;
    private boolean suppressControlEvents;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window window = getWindow();
        window.setStatusBarColor(BACKGROUND);
        window.setNavigationBarColor(BACKGROUND);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
        }
        buildScreen();
        loadControls();
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (statusTitle != null) refreshStatus();
    }

    private void buildScreen() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(22), dp(20), dp(28));
        page.setBackgroundColor(BACKGROUND);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(BACKGROUND);
        scroll.addView(page);
        setContentView(scroll);

        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsets.Type.systemBars());
                Insets ime = insets.getInsets(WindowInsets.Type.ime());
                view.setPadding(
                    systemBars.left,
                    systemBars.top,
                    systemBars.right,
                    Math.max(systemBars.bottom, ime.bottom)
                );
                return insets;
            });
            scroll.requestApplyInsets();
        }

        TextView eyebrow = label("DARK DISPLAY COMFORT", 11, ACCENT, true);
        eyebrow.setLetterSpacing(0.12f);
        page.addView(eyebrow);
        page.addView(space(6));
        page.addView(label("LumaVeil", 30, PRIMARY_TEXT, true));
        page.addView(space(3));
        page.addView(label("A softer screen for quieter evenings.", 14, SECONDARY_TEXT));
        page.addView(space(20));

        LinearLayout statusCard = card();
        statusTitle = label("Filter is off", 16, PRIMARY_TEXT, true);
        statusDetail = label(
            "Choose your tint and intensity, then turn the filter on.",
            13,
            SECONDARY_TEXT
        );
        statusCard.addView(statusTitle);
        statusCard.addView(space(5));
        statusCard.addView(statusDetail);
        page.addView(statusCard);
        page.addView(space(12));

        permissionCard = card();
        permissionCard.addView(label("Display access needed", 15, PRIMARY_TEXT, true));
        permissionCard.addView(space(4));
        permissionCard.addView(label(
            "Allow LumaVeil to appear over other apps so the screen tint can work.",
            13,
            SECONDARY_TEXT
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
        settingsCard.addView(label("FILTER SETTINGS", 11, ACCENT, true));
        settingsCard.addView(space(14));
        settingsCard.addView(label("Color", 15, PRIMARY_TEXT, true));
        settingsCard.addView(space(7));

        hexInput = new EditText(this);
        hexInput.setSingleLine(true);
        hexInput.setInputType(InputType.TYPE_CLASS_TEXT);
        hexInput.setHint("#FF8C42");
        hexInput.setHintTextColor(Color.rgb(105, 115, 128));
        hexInput.setTextColor(PRIMARY_TEXT);
        hexInput.setTextSize(15f);
        hexInput.setPadding(dp(14), dp(11), dp(14), dp(11));
        hexInput.setBackground(rounded(SURFACE_RAISED, dp(12), BORDER));
        hexInput.setContentDescription("Custom filter HEX color");
        settingsCard.addView(hexInput, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(48)
        ));
        settingsCard.addView(space(9));

        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        presetRow.setGravity(Gravity.CENTER_VERTICAL);
        presetRow.addView(actionButton("Amber", false, () -> selectPreset("#FF8C42")), weightedParams());
        presetRow.addView(spaceHorizontal(7));
        presetRow.addView(actionButton("Sepia", false, () -> selectPreset("#A87950")), weightedParams());
        presetRow.addView(spaceHorizontal(7));
        presetRow.addView(actionButton("Deep red", false, () -> selectPreset("#8B3434")), weightedParams());
        settingsCard.addView(presetRow);
        settingsCard.addView(divider());
        settingsCard.addView(space(13));

        LinearLayout intensityHeader = new LinearLayout(this);
        intensityHeader.setOrientation(LinearLayout.HORIZONTAL);
        intensityHeader.setGravity(Gravity.CENTER_VERTICAL);
        intensityHeader.addView(
            label("Intensity", 15, PRIMARY_TEXT, true),
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        );
        opacityValue = label("38%", 14, ACCENT, true);
        intensityHeader.addView(opacityValue);
        settingsCard.addView(intensityHeader);
        settingsCard.addView(space(3));
        settingsCard.addView(label(
            "Keep it gentle or make the tint stronger.",
            12,
            SECONDARY_TEXT
        ));

        opacitySeekBar = new SeekBar(this);
        opacitySeekBar.setMax(80);
        opacitySeekBar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        opacitySeekBar.setThumbTintList(ColorStateList.valueOf(Color.rgb(255, 219, 177)));
        opacitySeekBar.setProgressBackgroundTintList(ColorStateList.valueOf(BORDER));
        opacitySeekBar.setContentDescription("Filter intensity");
        opacitySeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                opacityValue.setText(progress + "%");
                if (fromUser && !suppressControlEvents) {
                    FilterSettings current = FilterSettings.load(MainActivity.this);
                    new FilterSettings(
                        current.hexColor,
                        progress,
                        current.followSystemTheme,
                        current.enabled
                    ).save(MainActivity.this);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                refreshRunningService();
            }
        });
        settingsCard.addView(opacitySeekBar);
        settingsCard.addView(divider());
        settingsCard.addView(space(11));

        LinearLayout themeRow = new LinearLayout(this);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        themeRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout themeText = new LinearLayout(this);
        themeText.setOrientation(LinearLayout.VERTICAL);
        themeText.addView(label("Respect dark theme", 14, PRIMARY_TEXT, true));
        themeText.addView(space(3));
        themeText.addView(label(
            "Pause the tint while Android dark mode is on.",
            12,
            SECONDARY_TEXT
        ));
        themeRow.addView(themeText, new LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        ));

        autoThemeSwitch = new Switch(this);
        autoThemeSwitch.setShowText(false);
        autoThemeSwitch.setTextOn("");
        autoThemeSwitch.setTextOff("");
        int[][] switchStates = new int[][] {
            new int[] { android.R.attr.state_checked },
            new int[] {}
        };
        autoThemeSwitch.setThumbTintList(new ColorStateList(
            switchStates,
            new int[] { ACCENT, Color.rgb(178, 185, 194) }
        ));
        autoThemeSwitch.setTrackTintList(new ColorStateList(
            switchStates,
            new int[] { ACCENT_TRACK, Color.rgb(54, 62, 73) }
        ));
        autoThemeSwitch.setContentDescription("Respect Android dark theme");
        autoThemeSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (suppressControlEvents) return;
            FilterSettings current = FilterSettings.load(MainActivity.this);
            new FilterSettings(
                current.hexColor,
                current.opacityPercent,
                checked,
                current.enabled
            ).save(MainActivity.this);
            refreshRunningService();
            refreshStatus();
        });
        themeRow.addView(autoThemeSwitch);
        settingsCard.addView(themeRow);
        page.addView(settingsCard);
        page.addView(space(14));

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);
        actionRow.addView(actionButton(
            "Turn on filter",
            true,
            this::applyFilter
        ), new LinearLayout.LayoutParams(0, dp(48), 1.35f));
        actionRow.addView(spaceHorizontal(9));
        actionRow.addView(actionButton(
            "Turn off",
            false,
            this::stopFilter
        ), new LinearLayout.LayoutParams(0, dp(48), 0.85f));
        page.addView(actionRow);
        page.addView(space(14));

        TextView note = label(
            "Color overlay only. Smart text and background separation is not available yet. Screen content stays on your device.",
            11,
            Color.rgb(126, 136, 150)
        );
        note.setGravity(Gravity.CENTER);
        page.addView(note);
    }

    private void loadControls() {
        FilterSettings settings = FilterSettings.load(this);
        suppressControlEvents = true;
        hexInput.setText(settings.hexColor);
        opacitySeekBar.setProgress(settings.opacityPercent);
        opacityValue.setText(settings.opacityPercent + "%");
        autoThemeSwitch.setChecked(settings.followSystemTheme);
        suppressControlEvents = false;
    }

    private void applyFilter() {
        String normalized = FilterSettings.normalizeHex(hexInput.getText().toString());
        if (normalized == null) {
            hexInput.setError("Enter a valid HEX color, such as #FF8C42");
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Allow display access first.", Toast.LENGTH_LONG).show();
            openOverlayPermissionSettings();
            return;
        }

        FilterSettings current = FilterSettings.load(this);
        new FilterSettings(
            normalized,
            opacitySeekBar.getProgress(),
            current.followSystemTheme,
            true
        ).save(this);
        startOverlayService(OverlayService.ACTION_APPLY);
        refreshStatus();
        Toast.makeText(this, "LumaVeil is on.", Toast.LENGTH_SHORT).show();
    }

    private void stopFilter() {
        FilterSettings.setEnabled(this, false);
        stopService(new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_STOP));
        refreshStatus();
        Toast.makeText(this, "Filter turned off.", Toast.LENGTH_SHORT).show();
    }

    private void refreshRunningService() {
        if (FilterSettings.load(this).enabled && Settings.canDrawOverlays(this)) {
            startOverlayService(OverlayService.ACTION_REFRESH);
        }
        refreshStatus();
    }

    private void startOverlayService(String action) {
        Intent intent = new Intent(this, OverlayService.class).setAction(action);
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(intent);
        } else {
            startService(intent);
        }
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

    private void selectPreset(String hex) {
        hexInput.setText(hex);
        Toast.makeText(this, "Color selected. Turn on the filter to apply it.", Toast.LENGTH_SHORT).show();
    }

    private void refreshStatus() {
        FilterSettings settings = FilterSettings.load(this);
        boolean hasPermission = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        permissionCard.setVisibility(hasPermission ? View.GONE : View.VISIBLE);

        if (!hasPermission) {
            statusTitle.setText("Display access needed");
            statusDetail.setText("Allow display over other apps to use the screen tint.");
        } else if (!settings.enabled) {
            statusTitle.setText("Filter is off");
            statusDetail.setText("Set your preferred color and intensity, then turn it on.");
        } else if (settings.followSystemTheme && ThemeModeDetector.isSystemDark(this)) {
            statusTitle.setText("Paused in dark mode");
            statusDetail.setText("Android dark mode is active, so the tint is paused.");
        } else {
            statusTitle.setText("Filter is on");
            statusDetail.setText("Your selected color is gently layered over other apps.");
        }
    }

    private LinearLayout card() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(16), dp(16), dp(16));
        panel.setBackground(rounded(SURFACE, dp(18), BORDER));
        return panel;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setIncludeFontPadding(false);
        if (bold) text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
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
        button.setTextColor(primary ? Color.rgb(28, 22, 16) : PRIMARY_TEXT);
        button.setBackground(rounded(
            primary ? ACCENT : SURFACE_RAISED,
            dp(12),
            primary ? ACCENT : BORDER
        ));
        button.setClickable(true);
        button.setFocusable(true);
        button.setContentDescription(title);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private View divider() {
        View line = new View(this);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(1)
        );
        params.topMargin = dp(13);
        line.setLayoutParams(params);
        line.setBackgroundColor(BORDER);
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

    private LinearLayout.LayoutParams weightedParams() {
        return new LinearLayout.LayoutParams(0, dp(42), 1f);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
