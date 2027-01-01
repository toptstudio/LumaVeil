package studio.topt.lumaveil

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import studio.topt.lumaveil.data.FilterSettings
import studio.topt.lumaveil.overlay.OverlayService
import studio.topt.lumaveil.theme.ThemeModeDetector

class MainActivity : Activity() {

    private lateinit var hexInput: EditText
    private lateinit var opacitySeekBar: SeekBar
    private lateinit var opacityValue: TextView
    private lateinit var autoThemeSwitch: Switch
    private lateinit var statusTitle: TextView
    private lateinit var statusDetail: TextView
    private var suppressControlEvents = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(11, 14, 20)
        window.navigationBarColor = Color.rgb(11, 14, 20)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        buildScreen()
        loadControls()
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        if (::statusTitle.isInitialized) refreshStatus()
    }

    private fun buildScreen() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
            setBackgroundColor(Color.rgb(11, 14, 20))
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(page)
        }
        setContentView(scroll)

        page.addView(label("LumaVeil", 30, Color.WHITE, true))
        page.addView(label("A calmer display after dark.", 14, Color.rgb(164, 174, 190)))
        page.addView(space(20))

        val statusCard = card()
        statusTitle = label("Filter is off", 17, Color.WHITE, true)
        statusDetail = label("Grant display permission to place a filter over other apps.", 13, Color.rgb(164, 174, 190))
        statusCard.addView(statusTitle)
        statusCard.addView(space(5))
        statusCard.addView(statusDetail)
        page.addView(statusCard)
        page.addView(space(14))

        val permissionCard = card()
        permissionCard.addView(label("Display permission", 17, Color.WHITE, true))
        permissionCard.addView(space(5))
        permissionCard.addView(label(
            "Android requires your approval before LumaVeil can draw a transparent filter over other apps.",
            13,
            Color.rgb(164, 174, 190)
        ))
        permissionCard.addView(space(12))
        permissionCard.addView(actionButton("Grant overlay permission", true) {
            openOverlayPermissionSettings()
        })
        page.addView(permissionCard)
        page.addView(space(14))

        val colorCard = card()
        colorCard.addView(label("Filter color", 17, Color.WHITE, true))
        colorCard.addView(space(5))
        colorCard.addView(label("Choose a tint or enter a custom six-digit HEX color.", 13, Color.rgb(164, 174, 190)))
        colorCard.addView(space(10))

        hexInput = EditText(this).apply {
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            hint = "#FF8C42"
            setHintTextColor(Color.rgb(112, 122, 139))
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(Color.rgb(27, 34, 46), dp(12))
        }
        colorCard.addView(hexInput, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(52)
        ))
        colorCard.addView(space(10))

        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        presetRow.addView(actionButton("Amber", false) { selectPreset("#FF8C42") }, weightedParams())
        presetRow.addView(spaceHorizontal(8))
        presetRow.addView(actionButton("Sepia", false) { selectPreset("#A87950") }, weightedParams())
        presetRow.addView(spaceHorizontal(8))
        presetRow.addView(actionButton("Deep red", false) { selectPreset("#8B3434") }, weightedParams())
        colorCard.addView(presetRow)
        page.addView(colorCard)
        page.addView(space(14))

        val opacityCard = card()
        val opacityHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        opacityHeader.addView(label("Filter intensity", 17, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
        opacityValue = label("38%", 15, Color.rgb(240, 180, 107), true)
        opacityHeader.addView(opacityValue)
        opacityCard.addView(opacityHeader)
        opacityCard.addView(space(5))
        opacityCard.addView(label(
            "Adjust the overlay strength. The maximum is limited to preserve reliable touch-through behavior.",
            13,
            Color.rgb(164, 174, 190)
        ))
        opacityCard.addView(space(8))
        opacitySeekBar = SeekBar(this).apply {
            max = 80
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(240, 180, 107))
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.rgb(255, 213, 157))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    opacityValue.text = "$progress%"
                    if (fromUser && !suppressControlEvents) {
                        val current = FilterSettings.load(this@MainActivity)
                        FilterSettings.save(this@MainActivity, current.copy(opacityPercent = progress))
                    }
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit

                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    refreshRunningService()
                }
            })
        }
        opacityCard.addView(opacitySeekBar)
        page.addView(opacityCard)
        page.addView(space(14))

        val behaviorCard = card()
        behaviorCard.addView(label("Automatic theme awareness", 17, Color.WHITE, true))
        behaviorCard.addView(space(5))
        behaviorCard.addView(label(
            "Pause the tint when Android itself is using dark mode. This first version follows the system theme, not each app's individual appearance.",
            13,
            Color.rgb(164, 174, 190)
        ))
        behaviorCard.addView(space(8))
        autoThemeSwitch = Switch(this).apply {
            text = "Follow Android system theme"
            setTextColor(Color.WHITE)
            textSize = 14f
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.rgb(240, 180, 107))
            setOnCheckedChangeListener { _, isChecked ->
                if (!suppressControlEvents) {
                    val current = FilterSettings.load(this@MainActivity)
                    FilterSettings.save(this@MainActivity, current.copy(followSystemTheme = isChecked))
                    refreshRunningService()
                    refreshStatus()
                }
            }
        }
        behaviorCard.addView(autoThemeSwitch)
        page.addView(behaviorCard)
        page.addView(space(14))

        val actionsCard = card()
        actionsCard.addView(label("Quick controls", 17, Color.WHITE, true))
        actionsCard.addView(space(10))
        actionsCard.addView(actionButton("Apply and enable filter", true) { applyFilter() })
        actionsCard.addView(space(8))
        actionsCard.addView(actionButton("Turn off filter", false) { stopFilter() })
        page.addView(actionsCard)
        page.addView(space(14))

        val noteCard = card()
        noteCard.addView(label("About smart filtering", 16, Color.WHITE, true))
        noteCard.addView(space(5))
        noteCard.addView(label(
            "This starter applies a transparent color layer. Text-aware background replacement and per-app visual detection are planned separately and will require an additional, explicit screen-capture flow. LumaVeil does not upload screen contents.",
            13,
            Color.rgb(164, 174, 190)
        ))
        page.addView(noteCard)
    }

    private fun loadControls() {
        val settings = FilterSettings.load(this)
        suppressControlEvents = true
        hexInput.setText(settings.hexColor)
        opacitySeekBar.progress = settings.opacityPercent
        opacityValue.text = settings.opacityPercent.toString() + "%"
        autoThemeSwitch.isChecked = settings.followSystemTheme
        suppressControlEvents = false
    }

    private fun applyFilter() {
        val normalized = FilterSettings.normalizeHex(hexInput.text.toString())
        if (normalized == null) {
            hexInput.error = "Enter a valid HEX color, such as #FF8C42"
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Grant display permission first.", Toast.LENGTH_LONG).show()
            openOverlayPermissionSettings()
            return
        }

        val current = FilterSettings.load(this)
        FilterSettings.save(
            this,
            current.copy(
                hexColor = normalized,
                opacityPercent = opacitySeekBar.progress,
                enabled = true
            )
        )
        startOverlayService(OverlayService.ACTION_APPLY)
        refreshStatus()
        Toast.makeText(this, "LumaVeil filter enabled.", Toast.LENGTH_SHORT).show()
    }

    private fun stopFilter() {
        FilterSettings.setEnabled(this, false)
        stopService(Intent(this, OverlayService::class.java).setAction(OverlayService.ACTION_STOP))
        refreshStatus()
        Toast.makeText(this, "LumaVeil filter turned off.", Toast.LENGTH_SHORT).show()
    }

    private fun refreshRunningService() {
        if (FilterSettings.load(this).enabled && Settings.canDrawOverlays(this)) {
            startOverlayService(OverlayService.ACTION_REFRESH)
        }
        refreshStatus()
    }

    private fun startOverlayService(action: String) {
        val serviceIntent = Intent(this, OverlayService::class.java).setAction(action)
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
    }

    private fun openOverlayPermissionSettings() {
        if (Build.VERSION.SDK_INT >= 23) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
    }

    private fun selectPreset(hex: String) {
        hexInput.setText(hex)
        Toast.makeText(this, "Preset selected. Tap Apply to enable it.", Toast.LENGTH_SHORT).show()
    }

    private fun refreshStatus() {
        val settings = FilterSettings.load(this)
        val hasPermission = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)
        when {
            !hasPermission -> {
                statusTitle.text = "Permission required"
                statusDetail.text = "Allow display over other apps to use the floating filter."
            }
            !settings.enabled -> {
                statusTitle.text = "Filter is off"
                statusDetail.text = "Choose a color and intensity, then apply the filter."
            }
            settings.followSystemTheme && ThemeModeDetector.isSystemDark(this) -> {
                statusTitle.text = "Standby · system dark mode"
                statusDetail.text = "The color layer is paused because Android is already in dark mode. The floating L control remains available."
            }
            else -> {
                statusTitle.text = "Filter is active"
                statusDetail.text = "Your selected color layer is displayed over other apps."
            }
        }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = rounded(Color.rgb(20, 26, 37), dp(18))
    }

    private fun label(
        value: String,
        size: Int,
        color: Int,
        bold: Boolean = false
    ): TextView = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setLineSpacing(dp(2).toFloat(), 1f)
    }

    private fun actionButton(
        title: String,
        primary: Boolean,
        onClick: () -> Unit
    ): TextView = TextView(this).apply {
        text = title
        textSize = 13f
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(12), dp(10), dp(12))
        setTextColor(if (primary) Color.rgb(26, 25, 29) else Color.rgb(242, 220, 192))
        background = rounded(
            if (primary) Color.rgb(240, 180, 107) else Color.rgb(39, 47, 61),
            dp(12)
        )
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius.toFloat()
        }

    private fun space(heightDp: Int): View =
        View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(heightDp)) }

    private fun spaceHorizontal(widthDp: Int): View =
        View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(widthDp), 1) }

    private fun weightedParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, dp(42), 1f)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
