package com.example.mousevirtual

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.abs

class OverlayService : Service() {

    companion object {
        @Volatile
        var running = false
    }

    private lateinit var wm: WindowManager
    private var cursorView: CursorView? = null
    private var cursorParams: WindowManager.LayoutParams? = null
    private var panel: View? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var lockBtn: TextView? = null

    private var cursorX = 300f
    private var cursorY = 300f
    private var sens = 2.0f
    private var btnHeld = false
    private var locked = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startAsForeground()
        if (cursorView == null) createOverlays()
        running = true
        return START_STICKY
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("mouse", "Mouse virtual", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, "mouse")
            .setContentTitle("Mouse virtual ativo")
            .setContentText("Toque para abrir o app")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(open)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun screenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds
            Pair(b.width(), b.height())
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            Pair(dm.widthPixels, dm.heightPixels)
        }
    }

    private fun overlayParams(touchable: Boolean): WindowManager.LayoutParams {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        )
        p.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            p.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        return p
    }

    private fun label(text: String, bg: Int = 0xFF37474F.toInt()): TextView =
        TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            textSize = 13f
            setBackgroundColor(bg)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }

    private fun createOverlays() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val (w, h) = screenSize()
        cursorX = w / 2f
        cursorY = h / 2f

        val cv = CursorView(this)
        val cp = overlayParams(false).apply {
            x = cursorX.toInt()
            y = cursorY.toInt()
        }
        cursorView = cv
        cursorParams = cp
        wm.addView(cv, cp)

        val pv = buildPanel()
        val pp = overlayParams(true).apply {
            x = dp(16)
            y = (h - dp(280)).coerceAtLeast(0)
        }
        panel = pv
        panelParams = pp
        wm.addView(pv, pp)
    }

    private fun moveCursor(dx: Float, dy: Float) {
        val (w, h) = screenSize()
        cursorX = (cursorX + dx).coerceIn(0f, (w - 1).toFloat())
        cursorY = (cursorY + dy).coerceIn(0f, (h - 1).toFloat())
        val cp = cursorParams ?: return
        cp.x = cursorX.toInt()
        cp.y = cursorY.toInt()
        cursorView?.let { wm.updateViewLayout(it, cp) }
        if (btnHeld || locked) {
            MouseAccessibilityService.instance?.moveTo(cursorX, cursorY)
        }
    }

    private fun updateHolding() {
        cursorView?.holding = btnHeld || locked
        lockBtn?.setBackgroundColor(if (locked) 0xFFC62828.toInt() else 0xFF37474F.toInt())
    }

    private fun buildPanel(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xAA000000.toInt())
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val handle = label("☰ arraste", 0xFF455A64.toInt())
        val minBtn = label("—")
        val closeBtn = label("✕", 0xFFB71C1C.toInt())
        header.addView(handle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(minBtn, LinearLayout.LayoutParams(dp(44), LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(4) })
        header.addView(closeBtn, LinearLayout.LayoutParams(dp(44), LinearLayout.LayoutParams.WRAP_CONTENT).apply { leftMargin = dp(4) })
        root.addView(header)

        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        val pad = View(this).apply { setBackgroundColor(0x55FFFFFF) }
        body.addView(pad, LinearLayout.LayoutParams(dp(180), dp(140)).apply { topMargin = dp(4) })

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val click = label("CLIQUE", 0xFF1565C0.toInt())
        val lock = label("TRAVAR")
        lockBtn = lock
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val up = label("▲")
        val down = label("▼")
        val back = label("◀")
        row.addView(up, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        row.addView(down, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { leftMargin = dp(2) })
        row.addView(back, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { leftMargin = dp(2) })

        col.addView(click, LinearLayout.LayoutParams(dp(110), 0, 1.4f).apply { topMargin = dp(4); leftMargin = dp(4) })
        col.addView(lock, LinearLayout.LayoutParams(dp(110), 0, 0.8f).apply { topMargin = dp(4); leftMargin = dp(4) })
        col.addView(row, LinearLayout.LayoutParams(dp(110), 0, 0.8f).apply { topMargin = dp(4); leftMargin = dp(4) })
        body.addView(col, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(144)))
        content.addView(body)

        val seek = SeekBar(this).apply {
            max = 40
            progress = 15
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    sens = 0.5f + p * 0.1f
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        content.addView(seek, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(content)

        var sx = 0
        var sy = 0
        var rx = 0f
        var ry = 0f
        handle.setOnTouchListener { _, e ->
            val pp = panelParams
            if (pp != null) {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { sx = pp.x; sy = pp.y; rx = e.rawX; ry = e.rawY }
                    MotionEvent.ACTION_MOVE -> {
                        pp.x = sx + (e.rawX - rx).toInt()
                        pp.y = sy + (e.rawY - ry).toInt()
                        panel?.let { wm.updateViewLayout(it, pp) }
                    }
                }
            }
            true
        }

        minBtn.setOnClickListener {
            content.visibility = if (content.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            val pp = panelParams
            val pv = panel
            if (pp != null && pv != null) wm.updateViewLayout(pv, pp)
        }
        closeBtn.setOnClickListener { stopSelf() }

        var lastPx = 0f
        var lastPy = 0f
        var downX = 0f
        var downY = 0f
        var downTime = 0L
        var moved = false
        pad.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastPx = e.x; lastPy = e.y
                    downX = e.x; downY = e.y
                    downTime = e.eventTime
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.x - lastPx) * sens
                    val dy = (e.y - lastPy) * sens
                    lastPx = e.x; lastPy = e.y
                    if (abs(e.x - downX) > dp(8) || abs(e.y - downY) > dp(8)) moved = true
                    moveCursor(dx, dy)
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved && e.eventTime - downTime < 250 && !btnHeld && !locked) {
                        MouseAccessibilityService.instance?.tap(cursorX, cursorY)
                    }
                }
            }
            true
        }

        click.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    btnHeld = true
                    updateHolding()
                    MouseAccessibilityService.instance?.pressDown(cursorX, cursorY)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    btnHeld = false
                    updateHolding()
                    if (!locked) MouseAccessibilityService.instance?.pressUp()
                }
            }
            true
        }

        lock.setOnClickListener {
            locked = !locked
            updateHolding()
            val svc = MouseAccessibilityService.instance
            if (locked) svc?.pressDown(cursorX, cursorY)
            else if (!btnHeld) svc?.pressUp()
        }

        up.setOnClickListener { scroll(dp(300).toFloat()) }
        down.setOnClickListener { scroll(-dp(300).toFloat()) }
        back.setOnClickListener { MouseAccessibilityService.instance?.back() }

        return root
    }

    private fun scroll(dy: Float) {
        val (_, h) = screenSize()
        val endY = (cursorY + dy).coerceIn(0f, (h - 1).toFloat())
        MouseAccessibilityService.instance?.swipe(cursorX, cursorY, cursorX, endY, 250)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (cursorView != null) moveCursor(0f, 0f)
    }

    override fun onDestroy() {
        MouseAccessibilityService.instance?.pressUp()
        try { cursorView?.let { wm.removeView(it) } } catch (_: Exception) {}
        try { panel?.let { wm.removeView(it) } } catch (_: Exception) {}
        cursorView = null
        panel = null
        running = false
        super.onDestroy()
    }
}
