package studio.topt.lumaveil;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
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
    private EditText hexInput;
    private SeekBar opacitySeekBar;
    private TextView opacityValue;
    private Switch autoThemeSwitch;
    private TextView statusTitle;
    private TextView statusDetail;
    private boolean suppressControlEvents;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window window = getWindow();
        window.setStatusBarColor(Color.rgb(11, 14, 20));
        window.setNavigationBarColor(Color.rgb(11, 14, 20));
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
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
        page.setPadding(dp(20), dp(24), dp(20), dp(32));
        page.setBackgroundColor(Color.rgb(11, 14, 20));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(page);
        setContentView(scroll);

        page.addView(label("LumaVeil", 30, Color.WHITE, true));
        page.addView(label("A calmer display after dark.", 14, Color.rgb(164, 174, 190)));
        page.addView(space(20));

        LinearLayout statusCard = card();
        statusTitle = label("Filter is off", 17, Color.WHITE, true);
        statusDetail = label(
            "Grant display permission to place a filter over other apps.",
            13,
            Color.rgb(164, 174, 190)
        );
        statusCard.addView(statusTitle);
        statusCard.addView(space(5));
        statusCard.addView(statusDetail);
        page.addView(statusCard);
        page.addView(space(14));

        LinearLayout permissionCard = card();
        permissionCard.addView(label("Display permission", 17, Color.WHITE, true));
        permissionCard.addView(space(5));
        permissionCard.addView(label(
            "Android requires your approval before LumaVeil can draw a transparent filter over other apps.",
            13,
            Color.rgb(164, 174, 190)
        ));
        permissionCard.addView(space(12));
        permissionCard.addView(actionButton("Grant overlay permission", true, this::openOverlayPermissionSettings));
        page.addView(permissionCard);
        page.addView(space(14));

        LinearLayout colorCard = card();
        colorCard.addView(label("Filter color", 17, Color.WHITE, true));
        colorCard.addView(space(5));
        colorCard.addView(label(
            "Choose a tint or enter a custom six-digit HEX color.",
            13,
            Color.rgb(164, 174, 190)
        ));
        colorCard.addView(space(10));

        hexInput = new EditText(this);
        hexInput.setSingleLine(true);
        hexInput.setInputType(InputType.TYPE_CLASS_TEXT);
        hexInput.setHint("#FF8C42");
        hexInput.setHintTextColor(Color.rgb(112, 122, 139));
        hexInput.setTextColor(Color.WHITE);
        hexInput.setTextSize(16f);
        hexInput.setPadding(dp(14), dp(12), dp(14), dp(12));
        hexInput.setBackground(rounded(Color.rgb(27, 34, 46), dp(12)));
        colorCard.addView(hexInput, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(52)
        ));
        colorCard.addView(space(10));

        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        presetRow.setGravity(Gravity.CENTER_VERTICAL);
        presetRow.addView(actionButton("Amber", false, () -> selectPreset("#FF8C42")), weightedParams());
        presetRow.addView(spaceHorizontal(8));
        presetRow.addView(actionButton("Sepia", false, () -> selectPreset("#A87950")), weightedParams());
        presetRow.addView(spaceHorizontal(8));
        presetRow.addView(actionButton("Deep red", false, () -> selectPreset("#8B3434")), weightedParams());
        colorCard.addView(presetRow);
        page.addView(colorCard);
        page.addView(space(14));

        LinearLayout opacityCard = card();
        LinearLayout opacityHeader = new LinearLayout(this);
        opacityHeader.setOrientation(LinearLayout.HORIZONTAL);
        opacityHeader.setGravity(Gravity.CENTER_VERTICAL);
        opacityHeader.addView(
            label("Filter intensity", 17, Color.WHITE, true),
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        );
        opacityValue = label("38%", 15, Color.rgb(240, 180, 107), true);
        opacityHeader.addView(opacityValue);
        opacityCard.addView(opacityHeader);
        opacityCard.addView(space(5));
        opacityCard.addView(label(
            "Adjust the overlay strength. The maximum is limited to preserve reliable touch-through behavior.",
            13,
            Color.rgb(164, 174, 190)
        ));
        opacityCard.addView(space(8));

        opacitySeekBar = new SeekBar(this);
        opacitySeekBar.setMax(80);
        opacitySeekBar.setProgressTintList(ColorStateList.valueOf(Color.rgb(240, 180, 107)));
        opacitySeekBar.setThumbTintList(ColorStateList.valueOf(Color.rgb(255, 213, 157)));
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
        opacityCard.addView(opacitySeekBar);
        page.addView(opacityCard);
        page.addView(space(14));

        LinearLayout behaviorCard = card();
        behaviorCard.addView(label("Automatic theme awareness", 17, Color.WHITE, true));
        behaviorCard.addView(space(5));
        behaviorCard.addView(label(
            "Pause the tint when Android itself is using dark mode. This version follows the system theme, not each app's individual appearance.",
            13,
            Color.rgb(164, 174, 190)
        ));
        behaviorCard.addView(space(8));

        autoThemeSwitch = new Switch(this);
        autoThemeSwitch.setText("Follow Android system theme");
        autoThemeSwitch.setTextColor(Color.WHITE);
        autoThemeSwitch.setTextSize(14f);
        autoThemeSwitch.setThumbTintList(ColorStateList.valueOf(Color.rgb(240, 180, 107)));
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
        behaviorCard.addView(autoThemeSwitch);
        page.addView(behaviorCard);
        page.addView(space(14));

        LinearLayout actionsCard = card();
        actionsCard.addView(label("Quick controls", 17, Color.WHITE, true));
        actionsCard.addView(space(10));
        actionsCard.addView(actionButton("Apply and enable filter", true, this::applyFilter));
        actionsCard.addView(space(8));
        actionsCard.addView(actionButton("Turn off filter", false, this::stopFilter));
        page.addView(actionsCard);
        page.addView(space(14));

        LinearLayout noteCard = card();
        noteCard.addView(label("About smart filtering", 16, Color.WHITE, true));
        noteCard.addView(space(5));
        noteCard.addView(label(
            "This starter applies a transparent color layer. Text-aware background replacement and per-app visual detection are planned separately and will require an explicit screen-capture flow. LumaVeil does not upload screen contents.",
            13,
            Color.rgb(164, 174, 190)
        ));
        page.addView(noteCard);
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
            Toast.makeText(this, "Grant display permission first.", Toast.LENGTH_LONG).show();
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
        Toast.makeText(this, "LumaVeil filter enabled.", Toast.LENGTH_SHORT).show();
    }

    private void stopFilter() {
        FilterSettings.setEnabled(this, false);
        stopService(new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_STOP));
        refreshStatus();
        Toast.makeText(this, "LumaVeil filter turned off.", Toast.LENGTH_SHORT).show();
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
        Toast.makeText(this, "Preset selected. Tap Apply to enable it.", Toast.LENGTH_SHORT).show();
    }

    private void refreshStatus() {
        FilterSettings settings = FilterSettings.load(this);
        boolean hasPermission = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        if (!hasPermission) {
            statusTitle.setText("Permission required");
            statusDetail.setText("Allow display over other apps to use the floating filter.");
        } else if (!settings.enabled) {
            statusTitle.setText("Filter is off");
            statusDetail.setText("Choose a color and intensity, then apply the filter.");
        } else if (settings.followSystemTheme && ThemeModeDetector.isSystemDark(this)) {
            statusTitle.setText("Standby · system dark mode");
            statusDetail.setText("The color layer is paused because Android is already in dark mode. The floating L control remains available.");
        } else {
            statusTitle.setText("Filter is active");
            statusDetail.setText("Your selected color layer is displayed over other apps.");
        }
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(rounded(Color.rgb(20, 26, 37), dp(18)));
        return card;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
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
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), dp(12), dp(10), dp(12));
        button.setTextColor(primary ? Color.rgb(26, 25, 29) : Color.rgb(242, 220, 192));
        button.setBackground(rounded(
            primary ? Color.rgb(240, 180, 107) : Color.rgb(39, 47, 61),
            dp(12)
        ));
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private View space(int heightDp) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(heightDp)));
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
