package studio.topt.lumaveil.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import studio.topt.lumaveil.MainActivity
import studio.topt.lumaveil.R
import studio.topt.lumaveil.data.FilterSettings
import studio.topt.lumaveil.theme.ThemeModeDetector
import kotlin.math.abs

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var filterView: View? = null
    private var bubbleView: TextView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var receiverRegistered = false

    private val configurationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshWindows()
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val filter = IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(configurationReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(configurationReceiver, filter)
        }
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            FilterSettings.setEnabled(this, false)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()
        if (intent?.action == ACTION_APPLY) {
            FilterSettings.setEnabled(this, true)
        }
        refreshWindows()
        return START_STICKY
    }

    private fun startAsForeground() {
        val channelId = "lumaveil_filter"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                channelId,
                "LumaVeil screen filter",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the active screen filter available."
            }
            manager.createNotificationChannel(channel)
        }

        val openApp = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopService = PendingIntent.getService(
            this,
            2,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_lumaveil)
            .setContentTitle("LumaVeil is active")
            .setContentText("Tap the floating L to adjust your screen filter.")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .addAction(Notification.Action.Builder(null, "Turn off", stopService).build())
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun refreshWindows() {
        val settings = FilterSettings.load(this)
        if (!settings.enabled || !Settings.canDrawOverlays(this)) {
            removeFilterWindow()
            removeBubbleWindow()
            return
        }

        ensureBubbleWindow()
        val shouldPauseForSystemDark =
            settings.followSystemTheme && ThemeModeDetector.isSystemDark(this)

        if (shouldPauseForSystemDark || settings.opacityPercent == 0) {
            removeFilterWindow()
        } else {
            showOrUpdateFilter(settings)
        }
    }

    private fun showOrUpdateFilter(settings: FilterSettings) {
        val color = FilterSettings.parseHex(settings.hexColor) ?: Color.BLACK
        val alpha = (settings.opacityPercent.coerceIn(0, MAX_OPACITY_PERCENT) * 255 / 100)
        val overlayColor = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

        if (filterView == null) {
            filterView = View(this).apply {
                setBackgroundColor(overlayColor)
                contentDescription = "LumaVeil screen color filter"
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                title = "LumaVeil screen filter"
            }
            windowManager.addView(filterView, params)
        } else {
            filterView?.setBackgroundColor(overlayColor)
        }
    }

    private fun ensureBubbleWindow() {
        if (bubbleView != null) return

        val bubble = TextView(this).apply {
            text = "L"
            textSize = 18f
            setTextColor(Color.rgb(25, 24, 28))
            gravity = Gravity.CENTER
            contentDescription = "Open LumaVeil controls"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(240, 180, 107))
                setStroke(dp(1), Color.rgb(255, 224, 181))
            }
            elevation = dp(8).toFloat()
            setOnClickListener {
                val launch = Intent(this@OverlayService, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                startActivity(launch)
            }
        }

        val params = WindowManager.LayoutParams(
            dp(48),
            dp(48),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(180)
            title = "LumaVeil floating controls"
        }

        attachDragBehavior(bubble, params)
        bubbleView = bubble
        bubbleParams = params
        windowManager.addView(bubble, params)
    }

    private fun attachDragBehavior(view: TextView, params: WindowManager.LayoutParams) {
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var originX = 0
        var originY = 0
        var moved = false

        view.setOnTouchListener { touchedView, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    originX = params.x
                    originY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val deltaX = event.rawX - downX
                    val deltaY = event.rawY - downY
                    if (abs(deltaX) > touchSlop || abs(deltaY) > touchSlop) {
                        moved = true
                    }
                    if (moved) {
                        params.x = originX + deltaX.toInt()
                        params.y = originY + deltaY.toInt()
                        runCatching { windowManager.updateViewLayout(touchedView, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) touchedView.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    private fun removeFilterWindow() {
        val current = filterView ?: return
        runCatching { windowManager.removeView(current) }
        filterView = null
    }

    private fun removeBubbleWindow() {
        val current = bubbleView ?: return
        runCatching { windowManager.removeView(current) }
        bubbleView = null
        bubbleParams = null
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        removeFilterWindow()
        removeBubbleWindow()
        if (receiverRegistered) {
            runCatching { unregisterReceiver(configurationReceiver) }
            receiverRegistered = false
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_APPLY = "studio.topt.lumaveil.action.APPLY"
        const val ACTION_REFRESH = "studio.topt.lumaveil.action.REFRESH"
        const val ACTION_STOP = "studio.topt.lumaveil.action.STOP"

        private const val NOTIFICATION_ID = 41
        private const val MAX_OPACITY_PERCENT = 80
    }
}
