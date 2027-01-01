package studio.topt.lumaveil;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

import studio.topt.lumaveil.data.FilterSettings;
import studio.topt.lumaveil.overlay.OverlayService;

public final class MainActivity extends Activity {
    private static final String DEFAULT_HEX_COLOR = "#000000";

    private int BACKGROUND;
    private int SURFACE;
    private int SURFACE_RAISED;
    private int BORDER;
    private int PRIMARY_TEXT;
    private int SECONDARY_TEXT;
    private int ACCENT;
    private int ACCENT_TEXT;
    private int ACCENT_THUMB;
    private int NOTE_TEXT;

    private EditText hexInput;
    private View colorPreview;
    private SeekBar opacitySeekBar;
    private TextView opacityValue;
    private TextView statusTitle;
    private TextView statusDetail;
    private TextView filterActionButton;
    private LinearLayout permissionCard;
    private boolean suppressControlEvents;

    private void loadPalette() {
        BACKGROUND = getColor(R.color.lv_background);
        SURFACE = getColor(R.color.lv_surface);
        SURFACE_RAISED = getColor(R.color.lv_surface_raised);
        BORDER = getColor(R.color.lv_border);
        PRIMARY_TEXT = getColor(R.color.lv_primary_text);
        SECONDARY_TEXT = getColor(R.color.lv_secondary_text);
        ACCENT = getColor(R.color.lv_accent);
        ACCENT_TEXT = getColor(R.color.lv_accent_text);
        ACCENT_THUMB = getColor(R.color.lv_accent_thumb);
        NOTE_TEXT = getColor(R.color.lv_note_text);
    }

    private void applySystemBarAppearance(Window window) {
        boolean lightAppearance = (getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES;
        int flags = window.getDecorView().getSystemUiVisibility();
        int lightBarFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) {
            lightBarFlags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        if (lightAppearance) {
            flags |= lightBarFlags;
        } else {
            flags &= ~lightBarFlags;
        }
        window.getDecorView().setSystemUiVisibility(flags);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loadPalette();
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
        applySystemBarAppearance(window);
        buildScreen();
        loadControls();
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (statusTitle != null) {
            refreshStatus();
        }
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

        LinearLayout brandRow = new LinearLayout(this);
        brandRow.setOrientation(LinearLayout.HORIZONTAL);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_lumaveil);
        logo.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        logo.setContentDescription("LumaVeil logo");
        brandRow.addView(logo, new LinearLayout.LayoutParams(dp(52), dp(52)));
        brandRow.addView(spaceHorizontal(12));

        LinearLayout brandCopy = new LinearLayout(this);
        brandCopy.setOrientation(LinearLayout.VERTICAL);
        TextView eyebrow = label("NIGHT DISPLAY COMFORT", 10, ACCENT, true);
        eyebrow.setLetterSpacing(0.1f);
        brandCopy.addView(eyebrow);
        brandCopy.addView(space(3));
        brandCopy.addView(label("LumaVeil", 27, PRIMARY_TEXT, true));
        brandCopy.addView(space(2));
        brandCopy.addView(label(
            "A calmer screen for late-night reading.",
            13,
            SECONDARY_TEXT
        ));
        brandRow.addView(brandCopy, new LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        ));
        page.addView(brandRow);
        page.addView(space(20));

        LinearLayout statusCard = card();
        statusTitle = label("Filter is off", 16, PRIMARY_TEXT, true);
        statusDetail = label(
            "Choose a color and intensity, then turn the filter on.",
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
        hexInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        hexInput.setHint(DEFAULT_HEX_COLOR);
        hexInput.setHintTextColor(Color.rgb(105, 115, 128));
        hexInput.setTextColor(PRIMARY_TEXT);
        hexInput.setTextSize(15f);
        hexInput.setPadding(dp(14), dp(11), dp(14), dp(11));
        hexInput.setBackground(rounded(SURFACE_RAISED, dp(12), BORDER));
        hexInput.setContentDescription("Filter color HEX value");
        colorRow.addView(hexInput, new LinearLayout.LayoutParams(
            0,
            dp(48),
            1f
        ));

        colorRow.addView(spaceHorizontal(7));
        colorPreview = new View(this);
        colorPreview.setContentDescription("Selected filter color preview");
        colorPreview.setBackground(rounded(Color.BLACK, dp(12), BORDER));
        colorPreview.setClickable(true);
        colorPreview.setFocusable(true);
        colorPreview.setOnClickListener(view -> showColorPicker());
        colorRow.addView(colorPreview, new LinearLayout.LayoutParams(dp(42), dp(42)));

        colorRow.addView(spaceHorizontal(7));
        colorRow.addView(actionButton(
            "Choose",
            false,
            this::showColorPicker
        ), new LinearLayout.LayoutParams(dp(82), dp(48)));

        settingsCard.addView(colorRow);
        settingsCard.addView(space(5));
        settingsCard.addView(label(
            "Black helps dim the display. A warmer HEX tint shifts away from blue; keep it subtle for clear text.",
            12,
            SECONDARY_TEXT
        ));
        settingsCard.addView(divider());
        settingsCard.addView(space(13));

        LinearLayout intensityHeader = new LinearLayout(this);
        intensityHeader.setOrientation(LinearLayout.HORIZONTAL);
        intensityHeader.setGravity(Gravity.CENTER_VERTICAL);
        intensityHeader.addView(
            label("Filter strength", 15, PRIMARY_TEXT, true),
            new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        );
        opacityValue = label("38%", 14, ACCENT, true);
        intensityHeader.addView(opacityValue);
        settingsCard.addView(intensityHeader);
        settingsCard.addView(space(3));
        settingsCard.addView(label(
            "Adjust how strongly the selected color is applied.",
            12,
            SECONDARY_TEXT
        ));

        opacitySeekBar = new SeekBar(this);
        opacitySeekBar.setMax(80);
        opacitySeekBar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        opacitySeekBar.setThumbTintList(ColorStateList.valueOf(ACCENT_THUMB));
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

        TextView note = label(
            "A software overlay can dim or tint pixels; it does not change the panel backlight or capture screen content.",
            11,
            NOTE_TEXT
        );
        note.setGravity(Gravity.CENTER);
        page.addView(note);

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
        updateColorPreview(settings.hexColor);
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
            hexInput.setError("Enter a valid HEX color, such as #000000");
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Allow display access first.", Toast.LENGTH_LONG).show();
            openOverlayPermissionSettings();
            return;
        }

        new FilterSettings(
            normalized,
            opacitySeekBar.getProgress(),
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

    private void applyValidHexInput(String value) {
        String normalized = FilterSettings.normalizeHex(value);
        if (normalized == null) {
            return;
        }
        hexInput.setError(null);
        saveSelectedColor(normalized);
    }

    private void saveSelectedColor(String normalized) {
        Integer parsed = FilterSettings.parseHex(normalized);
        if (parsed == null) {
            return;
        }

        FilterSettings current = FilterSettings.load(this);
        boolean changed = !normalized.equals(current.hexColor);
        updateColorPreview(parsed);

        if (changed) {
            new FilterSettings(
                normalized,
                current.opacityPercent,
                current.enabled
            ).save(this);
            if (current.enabled && Settings.canDrawOverlays(this)) {
                startOverlayService(OverlayService.ACTION_REFRESH);
            }
        }
    }

    private void updateColorPreview(String hex) {
        Integer parsed = FilterSettings.parseHex(hex);
        updateColorPreview(parsed == null ? Color.BLACK : parsed);
    }

    private void updateColorPreview(int color) {
        if (colorPreview != null) {
            colorPreview.setBackground(rounded(color, dp(12), BORDER));
        }
    }

    private void showColorPicker() {
        FilterSettings settings = FilterSettings.load(this);
        String fieldValue = FilterSettings.normalizeHex(hexInput.getText().toString());
        String initialHex = fieldValue == null ? settings.hexColor : fieldValue;
        Integer parsedInitial = FilterSettings.parseHex(initialHex);
        int initialColor = parsedInitial == null ? Color.BLACK : parsedInitial;

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(8), dp(22), dp(4));

        View preview = new View(this);
        preview.setBackground(rounded(initialColor, dp(16), BORDER));
        content.addView(preview, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(64)
        ));
        content.addView(space(12));

        TextView hexLabel = label("HEX color", 13, PRIMARY_TEXT, true);
        content.addView(hexLabel);
        content.addView(space(5));

        EditText pickerHex = new EditText(this);
        pickerHex.setSingleLine(true);
        pickerHex.setInputType(
            InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        );
        pickerHex.setTextColor(PRIMARY_TEXT);
        pickerHex.setTextSize(15f);
        pickerHex.setPadding(dp(14), dp(10), dp(14), dp(10));
        pickerHex.setBackground(rounded(SURFACE_RAISED, dp(12), BORDER));
        pickerHex.setHint("#000000");
        content.addView(pickerHex, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(48)
        ));
        content.addView(space(14));

        float[] hsv = new float[3];
        Color.colorToHSV(initialColor, hsv);
        boolean[] syncing = new boolean[] { false };

        SeekBar hue = addColorSlider(content, "Hue", 359);
        SeekBar saturation = addColorSlider(content, "Saturation", 100);
        SeekBar brightness = addColorSlider(content, "Brightness", 100);

        Runnable updatePickerViews = () -> {
            int color = Color.HSVToColor(hsv);
            syncing[0] = true;
            hue.setProgress(Math.min(359, Math.max(0, Math.round(hsv[0]))));
            saturation.setProgress(Math.round(hsv[1] * 100f));
            brightness.setProgress(Math.round(hsv[2] * 100f));
            pickerHex.setText(String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF));
            preview.setBackground(rounded(color, dp(16), BORDER));
            syncing[0] = false;
        };

        SeekBar.OnSeekBarChangeListener sliderListener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (syncing[0] || !fromUser) {
                    return;
                }
                hsv[0] = hue.getProgress();
                hsv[1] = saturation.getProgress() / 100f;
                hsv[2] = brightness.getProgress() / 100f;
                int color = Color.HSVToColor(hsv);
                syncing[0] = true;
                pickerHex.setText(String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF));
                preview.setBackground(rounded(color, dp(16), BORDER));
                syncing[0] = false;
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        };
        hue.setOnSeekBarChangeListener(sliderListener);
        saturation.setOnSeekBarChangeListener(sliderListener);
        brightness.setOnSeekBarChangeListener(sliderListener);

        pickerHex.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable value) {
                if (syncing[0]) {
                    return;
                }
                Integer color = FilterSettings.parseHex(value.toString());
                if (color == null) {
                    return;
                }
                Color.colorToHSV(color, hsv);
                updatePickerViews.run();
            }
        });

        updatePickerViews.run();

        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Choose filter color")
            .setView(content)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Use color", (dialogInterface, which) -> {
                String normalized = FilterSettings.normalizeHex(pickerHex.getText().toString());
                if (normalized == null) {
                    Toast.makeText(this, "Enter a valid six-digit HEX color.", Toast.LENGTH_SHORT).show();
                    return;
                }
                suppressControlEvents = true;
                hexInput.setText(normalized);
                suppressControlEvents = false;
                hexInput.setError(null);
                saveSelectedColor(normalized);
            })
            .create();
        dialog.show();
    }

    private SeekBar addColorSlider(LinearLayout parent, String title, int max) {
        parent.addView(label(title, 13, PRIMARY_TEXT, true));
        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(max);
        seekBar.setProgressTintList(ColorStateList.valueOf(ACCENT));
        seekBar.setThumbTintList(ColorStateList.valueOf(ACCENT_THUMB));
        seekBar.setProgressBackgroundTintList(ColorStateList.valueOf(BORDER));
        seekBar.setContentDescription(title);
        parent.addView(seekBar);
        parent.addView(space(8));
        return seekBar;
    }

    private void refreshStatus() {
        FilterSettings settings = FilterSettings.load(this);
        boolean hasPermission = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        permissionCard.setVisibility(hasPermission ? View.GONE : View.VISIBLE);

        if (settings.enabled) {
            filterActionButton.setText("Turn off filter");
            filterActionButton.setTextColor(PRIMARY_TEXT);
            filterActionButton.setBackground(rounded(SURFACE_RAISED, dp(12), BORDER));
            filterActionButton.setContentDescription("Turn off filter");
        } else {
            filterActionButton.setText("Turn on filter");
            filterActionButton.setTextColor(ACCENT_TEXT);
            filterActionButton.setBackground(rounded(ACCENT, dp(12), ACCENT));
            filterActionButton.setContentDescription("Turn on filter");
        }

        if (!hasPermission) {
            statusTitle.setText("Display access needed");
            statusDetail.setText("Allow display over other apps to use the screen tint.");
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
        panel.setBackground(rounded(SURFACE, dp(18), BORDER));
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
        button.setTextColor(primary ? ACCENT_TEXT : PRIMARY_TEXT);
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
        line.setLayoutParams(new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(1)
        ));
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

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
