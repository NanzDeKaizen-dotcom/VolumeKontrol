package volumeku.baru

import android.animation.ValueAnimator
import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.*
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class BubbleView(c: Context, private val col: Int, private val shape: Int) : View(c) {
    var mode = 2        // 0 senyap, 1 getar, 2 normal
    var aktif = false   // musik sedang diputar
    var pulse = 0f
    var muncul = 1f      // animasi muncul (0 -> 1)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(cv: Canvas) {
        cv.scale(width / 108f, width / 108f)
        if (muncul != 1f) cv.scale(muncul, muncul, 54f, 54f)
        val d = if (aktif) 7f * (1f - pulse) else 0f
        p.style = Paint.Style.FILL
        p.color = col
        if (shape == 1) cv.drawRoundRect(RectF(2f + d, 2f + d, 106f - d, 106f - d), 28f, 28f, p)
        else cv.drawCircle(54f, 54f, 52f - d, p)
        if (aktif) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 4f
            p.color = Color.WHITE
            p.alpha = (pulse * 150).toInt()
            if (shape == 1) cv.drawRoundRect(RectF(3f, 3f, 105f, 105f), 28f, 28f, p)
            else cv.drawCircle(54f, 54f, 51f, p)
        }
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        val sp = Path()
        sp.moveTo(30f, 46f); sp.lineTo(42f, 46f); sp.lineTo(56f, 34f)
        sp.lineTo(56f, 74f); sp.lineTo(42f, 62f); sp.lineTo(30f, 62f); sp.close()
        cv.drawPath(sp, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 5f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        when (mode) {
            0 -> {
                cv.drawLine(64f, 44f, 84f, 64f, p)
                cv.drawLine(84f, 44f, 64f, 64f, p)
            }
            1 -> {
                val z1 = Path()
                z1.moveTo(64f, 40f); z1.lineTo(70f, 47f); z1.lineTo(64f, 54f); z1.lineTo(70f, 61f); z1.lineTo(64f, 68f)
                cv.drawPath(z1, p)
                val z2 = Path()
                z2.moveTo(76f, 40f); z2.lineTo(82f, 47f); z2.lineTo(76f, 54f); z2.lineTo(82f, 61f); z2.lineTo(76f, 68f)
                cv.drawPath(z2, p)
            }
            else -> {
                cv.drawArc(RectF(50f, 38f, 82f, 70f), -50f, 100f, false, p)
                cv.drawArc(RectF(40f, 26f, 96f, 82f), -50f, 100f, false, p)
            }
        }
    }
}

class BubbleService : Service() {
    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var bubble: View? = null
    private var bubbleLp: WindowManager.LayoutParams? = null
    private var panel: View? = null
    private var hud: TextView? = null
    private var pendingSingle: Runnable? = null
    private var lastTap = 0L
    private var audioCb: AudioDeviceCallback? = null
    private var mulai = 0L
    private var tutupOutside = 0L
    private var bv: BubbleView? = null
    private var anim: ValueAnimator? = null
    private var dimView: View? = null
    private var dimLp: WindowManager.LayoutParams? = null

    // Gelembung hidup: ikon ikut mode suara, berdenyut saat musik diputar
    private val tick = object : Runnable {
        override fun run() {
            val v = bv
            if (v != null) {
                val a = am()
                var ubah = false
                val m = a.ringerMode
                if (v.mode != m) { v.mode = m; ubah = true }
                val aktif = a.isMusicActive
                if (v.aktif != aktif) { v.aktif = aktif; ubah = true; aturPulse(aktif) }
                if (ubah) v.invalidate()
            }
            handler.postDelayed(this, 600)
        }
    }

    private fun aturPulse(on: Boolean) {
        anim?.cancel()
        anim = null
        val v = bv ?: return
        if (on) {
            val a = ValueAnimator.ofFloat(0f, 1f)
            a.duration = 650
            a.repeatCount = ValueAnimator.INFINITE
            a.repeatMode = ValueAnimator.REVERSE
            a.addUpdateListener {
                v.pulse = it.animatedValue as Float
                v.invalidate()
            }
            a.start()
            anim = a
        } else {
            v.pulse = 0f
            v.invalidate()
        }
    }

    // Redup layar ekstra: lapisan hitam transparan di atas layar
    private fun keAtas(v: View?, lp: WindowManager.LayoutParams?) {
        if (v == null || lp == null) return
        try {
            wm.removeView(v)
            wm.addView(v, lp)
        } catch (e: Exception) {}
    }

    private fun aturDim() {
        val persen = if (Prefs.int(this, "dim_on", 0) == 1) Prefs.int(this, "dim", 0).coerceIn(0, 75) else 0
        if (persen == 0) {
            try { dimView?.let { wm.removeView(it) } } catch (e: Exception) {}
            dimView = null
            dimLp = null
            return
        }
        val a = persen / 100f
        val lama = dimLp
        val dv = dimView
        if (dv != null && lama != null) {
            lama.alpha = a
            try { wm.updateViewLayout(dv, lama) } catch (e: Exception) {}
            return
        }
        val v = View(this)
        v.setBackgroundColor(Color.BLACK)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, type(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.alpha = a
        wm.addView(v, lp)
        dimView = v
        dimLp = lp
        keAtas(bubble, bubbleLp)
    }

    private fun dimRow(tc: Int): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val t = TextView(this)
        t.setTextColor(tc)
        val sb = SeekBar(this)
        sb.max = 75
        sb.progress = if (Prefs.int(this, "dim_on", 0) == 1) Prefs.int(this, "dim", 0).coerceIn(0, 75) else 0
        t.text = "Redup layar: ${sb.progress}%"
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                t.text = "Redup layar: $p%"
                if (u) {
                    Prefs.setInt(this@BubbleService, "dim", p)
                    Prefs.setInt(this@BubbleService, "dim_on", if (p > 0) 1 else 0)
                    aturDim()
                }
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        box.addView(t)
        box.addView(sb)
        return box
    }

    private val idle = Runnable { redup() }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == "DIM") {
            aturDim()
            return START_STICKY
        }
        startFg()
        removeViews()
        aturDim()
        addBubble()
        Efek.terapkan(this)
        daftarCallback()
        return START_STICKY
    }

    override fun onDestroy() {
        removeViews()
        try { audioCb?.let { am().unregisterAudioDeviceCallback(it) } } catch (e: Exception) {}
        audioCb = null
        Efek.hentikan()
        super.onDestroy()
    }

    private fun am() = getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun startFg() {
        val cid = "volumeku"
        val b: Notification.Builder
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel(cid, "Gelembung Volume", NotificationManager.IMPORTANCE_LOW))
            b = Notification.Builder(this, cid)
        } else {
            b = Notification.Builder(this)
        }
        b.setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
        b.setContentTitle("Gelembung volume aktif")
        startForeground(1, b.build())
    }

    private fun type() =
        if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else WindowManager.LayoutParams.TYPE_PHONE

    private fun removeViews() {
        handler.removeCallbacksAndMessages(null)
        pendingSingle = null
        anim?.cancel()
        anim = null
        bv = null
        try { dimView?.let { wm.removeView(it) } } catch (e: Exception) {}
        dimView = null
        dimLp = null
        try { panel?.let { wm.removeView(it) } } catch (e: Exception) {}
        try { hud?.let { wm.removeView(it) } } catch (e: Exception) {}
        try { bubble?.let { wm.removeView(it) } } catch (e: Exception) {}
        panel = null
        hud = null
        bubble = null
        bubbleLp = null
    }

    // Profil otomatis saat headset / Bluetooth tersambung atau dicabut
    private fun daftarCallback() {
        val a = am()
        try { audioCb?.let { a.unregisterAudioDeviceCallback(it) } } catch (e: Exception) {}
        mulai = SystemClock.elapsedRealtime()
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                if (headset(addedDevices)) otomatis("auto_on")
            }
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                if (headset(removedDevices)) otomatis("auto_off")
            }
        }
        try { a.registerAudioDeviceCallback(cb, handler) } catch (e: Exception) {}
        audioCb = cb
    }

    private fun headset(d: Array<out AudioDeviceInfo>?): Boolean {
        if (d == null) return false
        return d.any {
            it.isSink && (it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        }
    }

    private fun otomatis(key: String) {
        if (SystemClock.elapsedRealtime() - mulai < 1500) return
        val i = Prefs.int(this, key, -1)
        if (i in 0 until ProfilVolume.jumlah(this)) ProfilVolume.terapkan(this, i)
    }

    // Gelembung jadi samar dan menempel ke tepi kalau lama tidak disentuh
    private fun jadwalkanRedup() {
        handler.removeCallbacks(idle)
        handler.postDelayed(idle, 3000)
    }

    private fun redup() {
        if (panel != null) { jadwalkanRedup(); return }
        val b = bubble ?: return
        val lp = bubbleLp ?: return
        b.alpha = Prefs.int(this, "alpha", 60) / 100f
        if (Prefs.int(this, "snap", 1) == 1) {
            val sw = resources.displayMetrics.widthPixels
            lp.x = if (lp.x + lp.width / 2 < sw / 2) 0 else sw - lp.width
            try { wm.updateViewLayout(b, lp) } catch (e: Exception) {}
            Prefs.setInt(this, "bx", lp.x)
        }
    }

    // Angka volume melayang saat tahan-geser
    private fun tampilHud(teks: String) {
        val lp0 = bubbleLp ?: return
        if (hud == null) {
            val t = TextView(this)
            t.setTextColor(Color.WHITE)
            t.textSize = 14f
            t.setPadding(VolUi.dp(this, 12), VolUi.dp(this, 6), VolUi.dp(this, 12), VolUi.dp(this, 6))
            val g = GradientDrawable()
            g.cornerRadius = VolUi.dp(this, 14).toFloat()
            g.setColor(0xDD000000.toInt())
            t.background = g
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, type(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.TOP or Gravity.START
            val sw = resources.displayMetrics.widthPixels
            lp.x = minOf(lp0.x, sw - VolUi.dp(this, 140))
            lp.y = maxOf(0, lp0.y - VolUi.dp(this, 48))
            wm.addView(t, lp)
            hud = t
        }
        hud?.text = teks
    }

    private fun sembunyiHud() {
        try { hud?.let { wm.removeView(it) } } catch (e: Exception) {}
        hud = null
    }

    private fun teksMedia() =
        "Media ${am().getStreamVolume(AudioManager.STREAM_MUSIC)}/${am().getStreamMaxVolume(AudioManager.STREAM_MUSIC)}"

    // Ketuk dua kali: senyap <-> suara nyala
    private fun ketukDua() {
        val a = am()
        try {
            if (a.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                a.ringerMode = AudioManager.RINGER_MODE_SILENT
                Toast.makeText(this, "Senyap", Toast.LENGTH_SHORT).show()
            } else {
                a.ringerMode = AudioManager.RINGER_MODE_NORMAL
                Toast.makeText(this, "Suara nyala", Toast.LENGTH_SHORT).show()
            }
        } catch (e: SecurityException) {
            Toast.makeText(this, "Izinkan akses Jangan Ganggu dulu", Toast.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {}
    }

    private fun ketukan(lp: WindowManager.LayoutParams, size: Int) {
        val now = SystemClock.elapsedRealtime()
        // panel baru saja tertutup karena ketukan di luar (termasuk di gelembung ini): jangan buka lagi
        if (now - tutupOutside < 600) return
        // panel terbuka: ketuk gelembung langsung menutup, tanpa tunggu
        if (panel != null) {
            closePanel()
            lastTap = 0
            return
        }
        if (now - lastTap < 300) {
            pendingSingle?.let { handler.removeCallbacks(it) }
            pendingSingle = null
            lastTap = 0
            ketukDua()
        } else {
            lastTap = now
            val r = Runnable {
                pendingSingle = null
                togglePanel(lp, size)
            }
            pendingSingle = r
            handler.postDelayed(r, 300)
        }
    }

    private fun addBubble() {
        val size = VolUi.dp(this, Prefs.int(this, "size", 56))
        val color = Prefs.int(this, "bubble", 0xFF2196F3.toInt())
        val v = BubbleView(this, color, Prefs.int(this, "shape", 0))
        val lp = WindowManager.LayoutParams(
            size, size, type(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = Prefs.int(this, "bx", 20)
        lp.y = Prefs.int(this, "by", 300)
        bubbleLp = lp

        v.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
            var moved = false
            var volMode = false
            var lastStep = 0
            val longPress = Runnable {
                volMode = true
                lastStep = 0
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                closePanel()
                tampilHud(teksMedia())
            }

            override fun onTouch(view: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY
                        moved = false; volMode = false
                        handler.removeCallbacks(idle)
                        view.alpha = 1f
                        handler.postDelayed(longPress, 450)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (volMode) {
                            // Tahan lalu geser atas/bawah = atur volume media
                            val step = ((ty - e.rawY) / VolUi.dp(this@BubbleService, 28)).toInt()
                            try {
                                while (lastStep < step) {
                                    am().adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
                                    lastStep++
                                }
                                while (lastStep > step) {
                                    am().adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)
                                    lastStep--
                                }
                            } catch (ex: Exception) {}
                            tampilHud(teksMedia())
                            return true
                        }
                        val dx = (e.rawX - tx).toInt()
                        val dy = (e.rawY - ty).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) {
                            moved = true
                            handler.removeCallbacks(longPress)
                        }
                        if (moved) {
                            lp.x = sx + dx; lp.y = sy + dy
                            wm.updateViewLayout(view, lp)
                            if (panel != null) closePanel()
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        handler.removeCallbacks(longPress)
                        if (volMode) {
                            volMode = false
                            sembunyiHud()
                        } else if (moved) {
                            Prefs.setInt(this@BubbleService, "bx", lp.x)
                            Prefs.setInt(this@BubbleService, "by", lp.y)
                        } else if (e.action == MotionEvent.ACTION_UP) {
                            ketukan(lp, size)
                        }
                        jadwalkanRedup()
                    }
                }
                return true
            }
        })
        wm.addView(v, lp)
        bubble = v
        bv = v
        v.muncul = 0f
        val ma = ValueAnimator.ofFloat(0f, 1f)
        ma.duration = 450
        ma.interpolator = OvershootInterpolator(1.2f)
        ma.addUpdateListener {
            v.muncul = it.animatedValue as Float
            v.invalidate()
        }
        ma.start()
        handler.post(tick)
        jadwalkanRedup()
    }

    private fun closePanel(animasi: Boolean = true) {
        val p = panel ?: return
        panel = null
        val kotak = (p as? FrameLayout)?.getChildAt(0)
        if (animasi && kotak != null) {
            kotak.animate().alpha(0f).scaleX(kotak.scaleX * 0.85f).scaleY(kotak.scaleY * 0.85f)
                .setDuration(130)
                .withEndAction {
                    try { wm.removeView(p) } catch (e: Exception) {}
                }.start()
        } else {
            try { wm.removeView(p) } catch (e: Exception) {}
        }
    }

    // Baris tombol − dan + untuk satu jenis volume
    private fun stepRow(label: String, stream: Int, tc: Int): View {
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        val t = TextView(this)
        t.setTextColor(tc)
        t.gravity = Gravity.CENTER
        fun segarkan() {
            t.text = "$label ${am().getStreamVolume(stream)}/${am().getStreamMaxVolume(stream)}"
        }
        fun tombol(teks: String, arah: Int): Button {
            return Gaya.pill(this, teks, null) {
                try { am().adjustStreamVolume(stream, arah, AudioManager.FLAG_SHOW_UI) } catch (e: Exception) {}
                segarkan()
            }
        }
        segarkan()
        row.addView(tombol("−", AudioManager.ADJUST_LOWER), LinearLayout.LayoutParams(VolUi.dp(this, 52), ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(tombol("+", AudioManager.ADJUST_RAISE), LinearLayout.LayoutParams(VolUi.dp(this, 52), ViewGroup.LayoutParams.WRAP_CONTENT))
        return row
    }

    // Tombol profil volume (sekali ketuk), 4 per baris
    private fun profilRow(): View {
        val wrap = LinearLayout(this)
        wrap.orientation = LinearLayout.VERTICAL
        val n = ProfilVolume.jumlah(this)
        var row: LinearLayout? = null
        for (i in 0 until n) {
            if (i % 4 == 0) {
                row = LinearLayout(this)
                wrap.addView(row)
            }
            val b = Gaya.pill(this, ProfilVolume.nama(this, i), null) { ProfilVolume.terapkan(this, i) }
            b.textSize = 11f
            b.maxLines = 1
            b.ellipsize = android.text.TextUtils.TruncateAt.END
            val plp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            plp.setMargins(VolUi.dp(this, 2), VolUi.dp(this, 2), VolUi.dp(this, 2), VolUi.dp(this, 2))
            row!!.addView(b, plp)
        }
        return wrap
    }

    // Kecilkan / besarkan ukuran panel saat dipakai
    private fun ukuranRow(blp: WindowManager.LayoutParams, bsize: Int, tc: Int): View {
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        val skala = Prefs.int(this, "panel_skala", 85).coerceIn(50, 130)
        val t = TextView(this)
        t.setTextColor(tc)
        t.textSize = 12f
        t.text = "Ukuran panel $skala%"
        row.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        fun ubah(selisih: Int) {
            Prefs.setInt(this, "panel_skala", (skala + selisih).coerceIn(50, 130))
            closePanel(false)
            togglePanel(blp, bsize, false)
        }
        val kecil = Gaya.pill(this, "−", null) { ubah(-10) }
        val besar = Gaya.pill(this, "+", null) { ubah(10) }
        val lp1 = LinearLayout.LayoutParams(VolUi.dp(this, 46), ViewGroup.LayoutParams.WRAP_CONTENT)
        lp1.setMargins(VolUi.dp(this, 3), 0, VolUi.dp(this, 3), VolUi.dp(this, 4))
        val lp2 = LinearLayout.LayoutParams(VolUi.dp(this, 46), ViewGroup.LayoutParams.WRAP_CONTENT)
        lp2.setMargins(VolUi.dp(this, 3), 0, VolUi.dp(this, 3), VolUi.dp(this, 4))
        row.addView(kecil, lp1)
        row.addView(besar, lp2)
        return row
    }

    private fun togglePanel(blp: WindowManager.LayoutParams, bsize: Int, animasi: Boolean = true) {
        if (panel != null) { closePanel(); return }
        val light = Prefs.int(this, "panel_light", 0) == 1
        val tc = if (light) 0xFF212121.toInt() else Color.WHITE
        val pc = Prefs.int(this, "panel_color", 0)
        val base = if (pc == 0) Prefs.int(this, "bubble", 0xFF2196F3.toInt()) else pc
        val hsv = FloatArray(3)
        Color.colorToHSV(base, hsv)
        if (light) {
            hsv[1] = hsv[1] * 0.2f
            hsv[2] = 1f
        } else {
            hsv[2] = hsv[2] * 0.35f
        }
        val bg = GradientDrawable()
        bg.cornerRadius = VolUi.dp(this, 20).toFloat()
        bg.setColor(Color.HSVToColor(0xF0, hsv))

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val pad = VolUi.dp(this, 14)
        box.setPadding(pad, pad, pad, pad)
        box.background = bg
        box.addView(ukuranRow(blp, bsize, tc))
        box.addView(profilRow())
        box.addView(stepRow("Media", AudioManager.STREAM_MUSIC, tc))
        box.addView(stepRow("Dering", AudioManager.STREAM_RING, tc))
        Prefs.order(this).forEach { box.addView(VolUi.block(this, it, tc)) }
        Ekstra.slider(this, tc).forEach { box.addView(it) }
        box.addView(dimRow(tc))

        val skala = Prefs.int(this, "panel_skala", 85).coerceIn(50, 130) / 100f
        val w = VolUi.dp(this, 270)
        box.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val h = box.measuredHeight
        box.pivotX = 0f
        box.pivotY = 0f
        box.scaleX = skala
        box.scaleY = skala
        val akar = FrameLayout(this)
        akar.addView(box, FrameLayout.LayoutParams(w, h))
        // ketuk di luar panel = tutup
        akar.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_OUTSIDE) {
                tutupOutside = SystemClock.elapsedRealtime()
                closePanel()
                true
            } else false
        }
        val ww = (w * skala).toInt()
        val hh = (h * skala).toInt()
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val lp = WindowManager.LayoutParams(
            ww, hh, type(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = maxOf(0, minOf(blp.x, screenW - ww))
        lp.y = blp.y + bsize + VolUi.dp(this, 6)
        if (lp.y + hh > screenH) lp.y = maxOf(0, blp.y - hh - VolUi.dp(this, 6))
        if (animasi) {
            val s0 = skala * 0.7f
            box.scaleX = s0
            box.scaleY = s0
            box.translationX = w * (skala - s0) / 2f
            box.translationY = h * (skala - s0) / 2f
            box.alpha = 0f
            for (i in 0 until box.childCount) {
                val anak = box.getChildAt(i)
                anak.alpha = 0f
                anak.translationY = VolUi.dp(this, 10).toFloat()
            }
        }
        wm.addView(akar, lp)
        panel = akar
        if (animasi) {
            box.animate().scaleX(skala).scaleY(skala).translationX(0f).translationY(0f).alpha(1f)
                .setDuration(240).setInterpolator(DecelerateInterpolator(1.6f)).start()
            for (i in 0 until box.childCount) {
                box.getChildAt(i).animate().alpha(1f).translationY(0f)
                    .setStartDelay(70L + i * 35L).setDuration(220).start()
            }
        }
    }
}
