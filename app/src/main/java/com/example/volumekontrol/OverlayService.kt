package com.example.volumekontrol

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class OverlayService : Service() {

    companion object {
        @Volatile
        var aktif = false
    }

    private lateinit var wm: WindowManager
    private lateinit var am: AudioManager
    private lateinit var nm: NotificationManager
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var panel: LinearLayout
    private lateinit var status: TextView
    private var root: LinearLayout? = null
    private val sliders = mutableListOf<Pair<Int, SeekBar>>()
    private var updating = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == "RELOAD" && aktif) {
            rebuildOverlay()
        }
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        am = getSystemService(AUDIO_SERVICE) as AudioManager
        nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        startAsForeground()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        buildOverlay()
        aktif = true
        contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
    }

    override fun onDestroy() {
        super.onDestroy()
        aktif = false
        try { contentResolver.unregisterContentObserver(observer) } catch (e: Exception) {}
        root?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        root = null
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun startAsForeground() {
        val channelId = "volume_overlay"
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(channelId, "Gelembung Volume", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val stopIntent = PendingIntent.getService(
            this, 0,
            Intent(this, OverlayService::class.java).setAction("STOP"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channelId)
        else Notification.Builder(this)
        @Suppress("DEPRECATION")
        val n = builder
            .setContentTitle("Kontrol Volume aktif")
            .setContentText("Ketuk gelembung untuk atur volume")
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Matikan", stopIntent)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
    }

    private fun rebuildOverlay() {
        if (!::params.isInitialized) return
        val x = params.x
        val y = params.y
        root?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        root = null
        sliders.clear()
        buildOverlay()
        params.x = x
        params.y = y
        root?.let { wm.updateViewLayout(it, params) }
    }

    @Suppress("DEPRECATION")
    private fun buildOverlay() {
        val cBubble = Tema.gelembung(this)
        val cLatar = Tema.latar(this)
        val cTeks = Tema.teks(cLatar)

        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = dp(8)
        params.y = dp(200)

        val bubble = TextView(this)
        bubble.text = "🔊"
        bubble.textSize = 24f
        bubble.gravity = Gravity.CENTER
        val circle = GradientDrawable()
        circle.shape = GradientDrawable.OVAL
        circle.setColor(Color.argb(235, Color.red(cBubble), Color.green(cBubble), Color.blue(cBubble)))
        bubble.background = circle
        bubble.layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))

        panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(16), dp(12), dp(16), dp(16))
        val bg = GradientDrawable()
        bg.cornerRadius = dp(16).toFloat()
        bg.setColor(Color.argb(245, Color.red(cLatar), Color.green(cLatar), Color.blue(cLatar)))
        panel.background = bg
        panel.visibility = View.GONE
        val pl = LinearLayout.LayoutParams(dp(270), LinearLayout.LayoutParams.WRAP_CONTENT)
        pl.topMargin = dp(8)
        panel.layoutParams = pl

        status = TextView(this)
        status.setTextColor(cTeks)
        status.textSize = 14f
        panel.addView(status)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        fun quick(label: String, action: () -> Unit) {
            val b = Button(this)
            b.text = label
            b.setOnClickListener { action(); refresh() }
            row.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        quick("Senyap") { setSilent() }
        quick("Getar") { safe { am.ringerMode = AudioManager.RINGER_MODE_VIBRATE } }
        quick("Keras") { setLoud() }
        panel.addView(row)

        val judulProfil = TextView(this)
        judulProfil.text = "Profil"
        judulProfil.setTextColor(cTeks)
        judulProfil.textSize = 14f
        judulProfil.setPadding(0, dp(8), 0, 0)
        panel.addView(judulProfil)
        val profRow = LinearLayout(this)
        profRow.orientation = LinearLayout.HORIZONTAL
        for (p in Profil.semua(this)) {
            val b = Button(this)
            b.text = p.nama
            b.setOnClickListener {
                safe { Profil.terapkan(this, p) }
                refresh()
            }
            profRow.addView(b)
        }
        val profScroll = HorizontalScrollView(this)
        profScroll.addView(profRow)
        panel.addView(profScroll)

        addSlider("Media", AudioManager.STREAM_MUSIC, cTeks)
        addSlider("Dering", AudioManager.STREAM_RING, cTeks)
        addSlider("Alarm", AudioManager.STREAM_ALARM, cTeks)

        val close = Button(this)
        close.text = "Tutup gelembung"
        close.setOnClickListener { stopSelf() }
        panel.addView(close)

        val r = LinearLayout(this)
        r.orientation = LinearLayout.VERTICAL
        r.addView(bubble)
        r.addView(panel)
        root = r

        bubble.setOnTouchListener(object : View.OnTouchListener {
            var startX = 0
            var startY = 0
            var touchX = 0f
            var touchY = 0f
            var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchX = e.rawX
                        touchY = e.rawY
                        moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - touchX).toInt()
                        val dy = (e.rawY - touchY).toInt()
                        if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                        if (moved) {
                            params.x = maxOf(0, startX + dx)
                            params.y = maxOf(0, startY + dy)
                            wm.updateViewLayout(r, params)
                        }
                    }
                    MotionEvent.ACTION_UP -> if (!moved) togglePanel()
                }
                return true
            }
        })

        wm.addView(r, params)
    }

    private fun addSlider(title: String, stream: Int, warnaTeks: Int) {
        val label = TextView(this)
        label.setTextColor(warnaTeks)
        label.textSize = 14f
        label.setPadding(0, dp(12), 0, 0)
        val bar = SeekBar(this)
        bar.max = am.getStreamMaxVolume(stream)
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                val pct = if (s.max == 0) 0 else p * 100 / s.max
                label.text = "$title: $pct%"
                if (fromUser && !updating) safe { am.setStreamVolume(stream, p, 0) }
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        panel.addView(label)
        panel.addView(bar)
        sliders.add(Pair(stream, bar))
    }

    private fun togglePanel() {
        val r = root ?: return
        if (panel.visibility == View.VISIBLE) {
            panel.visibility = View.GONE
        } else {
            val h = resources.displayMetrics.heightPixels
            if (params.y > h * 0.3) params.y = (h * 0.1).toInt()
            refresh()
            panel.visibility = View.VISIBLE
            wm.updateViewLayout(r, params)
        }
    }

    private fun setSilent() {
        if (!nm.isNotificationPolicyAccessGranted) {
            Toast.makeText(this, "Izinkan akses 'Jangan Ganggu' dulu", Toast.LENGTH_LONG).show()
            openDndSettings()
            return
        }
        safe { am.ringerMode = AudioManager.RINGER_MODE_SILENT }
    }

    private fun setLoud() {
        safe {
            am.ringerMode = AudioManager.RINGER_MODE_NORMAL
            am.setStreamVolume(AudioManager.STREAM_RING, am.getStreamMaxVolume(AudioManager.STREAM_RING), 0)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
        }
    }

    private fun openDndSettings() {
        val i = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    }

    private fun safe(block: () -> Unit) {
        try {
            block()
        } catch (e: SecurityException) {
            Toast.makeText(this, "Butuh izin 'Jangan Ganggu' untuk perubahan ini", Toast.LENGTH_LONG).show()
            openDndSettings()
        }
    }

    private fun refresh() {
        updating = true
        for ((stream, bar) in sliders) bar.progress = am.getStreamVolume(stream)
        updating = false
        status.text = "Mode dering: " + when (am.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "Senyap"
            AudioManager.RINGER_MODE_VIBRATE -> "Getar"
            else -> "Normal"
        }
    }
}
