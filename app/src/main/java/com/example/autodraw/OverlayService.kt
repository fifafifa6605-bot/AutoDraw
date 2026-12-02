package com.example.autodraw

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import kotlin.math.hypot

class OverlayService : Service() {

    companion object {
        const val ACTION_STOP_DRAW = "com.example.autodraw.STOP_DRAW"
        const val ACTION_QUIT = "com.example.autodraw.QUIT"
        private const val CHANNEL_ID = "autodraw"
        private const val NOTIF_ID = 1

        @Volatile
        var running = false

        @Volatile
        var instance: OverlayService? = null
    }

    private lateinit var wm: WindowManager
    private val main = Handler(Looper.getMainLooper())
    private var floatBtn: TextView? = null
    private var selectView: AreaSelectView? = null
    private var busy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        startAsForeground()
        addFloatingButton()
        running = true
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_DRAW -> DrawAccessibilityService.instance?.stop()
            ACTION_QUIT -> stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        DrawAccessibilityService.instance?.stop()
        closeSelect()
        floatBtn?.let { runCatching { wm.removeView(it) } }
        floatBtn = null
        running = false
        instance = null
        super.onDestroy()
    }

    // ---------- foreground notification ----------

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "AutoDraw", NotificationManager.IMPORTANCE_LOW)
        )
        fun pi(action: String, code: Int) = PendingIntent.getService(
            this, code,
            Intent(this, OverlayService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        @Suppress("DEPRECATION")
        val n = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle("AutoDraw ON")
            .setContentText("Floating Draw button active")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop drawing", pi(ACTION_STOP_DRAW, 1))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Turn OFF", pi(ACTION_QUIT, 2))
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    // ---------- floating draggable button ----------

    private fun addFloatingButton() {
        val size = dp(60)
        val tv = TextView(this).apply {
            text = "Draw"
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xE63F51B5.toInt())
            }
            elevation = dp(6).toFloat()
        }
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(220)
        }
        val slop = ViewConfiguration.get(this).scaledTouchSlop

        tv.setOnTouchListener(object : View.OnTouchListener {
            var ix = 0
            var iy = 0
            var tx = 0f
            var ty = 0f
            var moved = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        ix = lp.x; iy = lp.y; tx = e.rawX; ty = e.rawY; moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - tx
                        val dy = e.rawY - ty
                        if (!moved && hypot(dx, dy) > slop) moved = true
                        if (moved) {
                            lp.x = (ix + dx).toInt()
                            lp.y = (iy + dy).toInt()
                            wm.updateViewLayout(v, lp)
                        }
                    }
                    MotionEvent.ACTION_UP -> if (!moved) onFloatClick()
                }
                return true
            }
        })

        wm.addView(tv, lp)
        floatBtn = tv
    }

    private fun onFloatClick() {
        if (busy) return
        if (DrawAccessibilityService.instance == null) {
            toast("Age Accessibility service ON koro")
            startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return
        }
        busy = true
        startActivity(Intent(this, PickerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // ---------- called from PickerActivity ----------

    fun onPickCancelled() {
        busy = false
    }

    fun onImagePicked(uri: Uri) {
        Thread {
            val bmp = ImageProcessor.load(applicationContext, uri)
            main.post {
                if (bmp == null) {
                    busy = false
                    toast("Image load kora jayni")
                } else {
                    showSelectOverlay(bmp)
                }
            }
        }.start()
    }

    // ---------- area selection ----------

    private fun showSelectOverlay(bmp: android.graphics.Bitmap) {
        floatBtn?.visibility = View.INVISIBLE
        val v = AreaSelectView(
            this, bmp,
            onConfirm = { rect -> startDrawing(bmp, rect) },
            onCancel = {
                closeSelect()
                floatBtn?.visibility = View.VISIBLE
                busy = false
            }
        )
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        wm.addView(v, lp)
        selectView = v
    }

    private fun closeSelect() {
        selectView?.let { runCatching { wm.removeView(it) } }
        selectView = null
    }

    // ---------- drawing ----------

    private fun startDrawing(bmp: android.graphics.Bitmap, area: RectF) {
        closeSelect() // overlay must be gone so touches reach the app underneath
        val step = Prefs.step(this)
        toast("Drawing shuru hocche... (Stop: notification theke)")
        main.postDelayed({
            Thread {
                val segments = ImageProcessor.toSegments(bmp, area, step)
                main.post {
                    val svc = DrawAccessibilityService.instance
                    if (svc == null || segments.isEmpty()) {
                        finishDrawing(false)
                    } else {
                        svc.drawStrokes(segments) { ok -> finishDrawing(ok) }
                    }
                }
            }.start()
        }, 400)
    }

    private fun finishDrawing(ok: Boolean) {
        toast(if (ok) "Draw shesh!" else "Drawing bondho hoyeche")
        floatBtn?.visibility = View.VISIBLE
        busy = false
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
