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

    private class Baris(val nama: String, val stream: Int, val label: TextView, val bar: SeekBar)

    private lateinit var wm: WindowManager
    private lateinit var am: AudioManager
    private lateinit var nm: NotificationManager
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var panel: LinearLayout
    private lateinit var status: TextView
    private var root: LinearLayout? = null
    private val daftar = mutableListOf<Baris>()

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    override fun onBind(intent: Intent?): IBinder? = null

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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == "RELOAD" && aktif) {
            val x = params.x
            val y = params.y
            hapusOverlay()
            buildOverlay()
            params.x = x
            params.y = y
            root?.let { wm.updateViewLayout(it, params) }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        aktif = false
        try { contentResolver.unregisterContentObserver(observer) } catch (e: Exception) {}
        hapusOverlay()
    }

    private fun hapusOverlay() {
        root?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        root = null
        daftar.clear()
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
        @Suppress("DEPRECATION")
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

    private fun bulat(warna: Int, alpha: Int) =
        Color.argb(alpha, Color.red(warna), Color.green(warna), Color.blue(warna))

    private fun teks(isi: String, warna: Int): TextView {
        val t = TextView(this)
        t.text = isi
        t.textSize = 14f
        t.setTextColor(warna)
        t.setPadding(0, dp(8), 0, 0)
        return t
    }

    private fun tombol(isi: String, aksi: () -> Unit): Button {
        val b = Button(this)
        b.text = isi
        b.setOnClickListener {
            aman(aksi)
            refresh()
        }
        return b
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
        val lingkaran = GradientDrawable()
        lingkaran.shape = GradientDrawable.OVAL
        lingkaran.setColor(bulat(cBubble, 235))
        bubble.background = lingkaran
        bubble.layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))

        panel = LinearLayout(this)
        panel.orientation = LinearLayout.VERTICAL
        panel.setPadding(dp(16), dp(8), dp(16), dp(12))
        val bg = GradientDrawable()
        bg.cornerRadius = dp(16).toFloat()
        bg.setColor(bulat(cLatar, 245))
        panel.background = bg
        panel.visibility = View.GONE
        panel.layoutParams = LinearLayout.LayoutParams(dp(290), LinearLayout.LayoutParams.WRAP_CONTENT)

        status = teks("", cTeks)
        panel.addView(status)

        val cepat = LinearLayout(this)
        for (b in listOf(
            tombol("Senyap") { senyap() },
            tombol("Getar") { am.ringerMode = AudioManager.RINGER_MODE_VIBRATE },
            tombol("Keras") { keras() }
        )) {
            cepat.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        panel.addView(cepat)

        panel.addView(teks("Profil", cTeks))
        val barisProfil = LinearLayout(this)
        for (p in Profil.semua(this)) {
            barisProfil.addView(tombol(p.nama) { Profil.terapkan(this, p) })
        }
        val gulir = HorizontalScrollView(this)
        gulir.addView(barisProfil)
        panel.addView(gulir)

        tambahVolume("Media", AudioManager.STREAM_MUSIC, cTeks)
        tambahVolume("Dering", AudioManager.STREAM_RING, cTeks)
        tambahVolume("Alarm", AudioManager.STREAM_ALARM, cTeks)

        panel.addView(tombol("Tutup gelembung") { stopSelf() })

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
            var geser = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        touchX = e.rawX
                        touchY = e.rawY
                        geser = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - touchX).toInt()
                        val dy = (e.rawY - touchY).toInt()
                        if (abs(dx) > dp(6) || abs(dy) > dp(6)) geser = true
                        if (geser) {
                            params.x = maxOf(0, startX + dx)
                            params.y = maxOf(0, startY + dy)
                            wm.updateViewLayout(r, params)
                        }
                    }
                    MotionEvent.ACTION_UP -> if (!geser) bukaTutup()
                }
                return true
            }
        })

        wm.addView(r, params)
    }

    private fun tambahVolume(nama: String, stream: Int, warna: Int) {
        val label = teks(nama, warna)
        val bar = SeekBar(this)
        bar.max = am.getStreamMaxVolume(stream)

        val baris = LinearLayout(this)
        baris.gravity = Gravity.CENTER_VERTICAL
        val kurang = tombol("−") { ubah(stream, am.getStreamVolume(stream) - 1) }
        val tambah = tombol("+") { ubah(stream, am.getStreamVolume(stream) + 1) }
        baris.addView(kurang, LinearLayout.LayoutParams(dp(48), dp(48)))
        baris.addView(bar, LinearLayout.LayoutParams(0, dp(48), 1f))
        baris.addView(tambah, LinearLayout.LayoutParams(dp(48), dp(48)))

        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                if (fromUser) {
                    aman { ubah(stream, p) }
                    label.text = "$nama: ${am.getStreamVolume(stream)}/${s.max}"
                }
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) = refresh()
        })

        panel.addView(label)
        panel.addView(baris)
        daftar.add(Baris(nama, stream, label, bar))
    }

    private fun ubah(stream: Int, nilai: Int) {
        val v = nilai.coerceIn(0, am.getStreamMaxVolume(stream))
        am.setStreamVolume(stream, v, AudioManager.FLAG_SHOW_UI)
    }

    private fun bukaTutup() {
        val r = root ?: return
        if (panel.visibility == View.VISIBLE) {
            panel.visibility = View.GONE
        } else {
            val tinggi = resources.displayMetrics.heightPixels
            if (params.y > tinggi * 0.2) params.y = (tinggi * 0.05).toInt()
            refresh()
            panel.visibility = View.VISIBLE
        }
        wm.updateViewLayout(r, params)
    }

    private fun senyap() {
        if (!nm.isNotificationPolicyAccessGranted) {
            bukaIzin()
            return
        }
        am.ringerMode = AudioManager.RINGER_MODE_SILENT
    }

    private fun keras() {
        am.ringerMode = AudioManager.RINGER_MODE_NORMAL
        ubah(AudioManager.STREAM_RING, am.getStreamMaxVolume(AudioManager.STREAM_RING))
        ubah(AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
    }

    private fun bukaIzin() {
        Toast.makeText(this, "Izinkan akses 'Jangan Ganggu' dulu", Toast.LENGTH_LONG).show()
        val i = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    }

    private fun aman(aksi: () -> Unit) {
        try {
            aksi()
        } catch (e: SecurityException) {
            bukaIzin()
        }
    }

    private fun refresh() {
        for (b in daftar) {
            val v = am.getStreamVolume(b.stream)
            b.bar.progress = v
            b.label.text = "${b.nama}: $v/${b.bar.max}"
        }
        status.text = "Mode dering: " + when (am.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "Senyap"
            AudioManager.RINGER_MODE_VIBRATE -> "Getar"
            else -> "Normal"
        }
    }
}
