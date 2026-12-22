package volumeku.baru

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.*
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs

class BubbleView(c: Context, private val col: Int, private val shape: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(cv: Canvas) {
        cv.scale(width / 108f, width / 108f)
        p.style = Paint.Style.FILL
        p.color = col
        if (shape == 1) cv.drawRoundRect(RectF(2f, 2f, 106f, 106f), 28f, 28f, p)
        else cv.drawCircle(54f, 54f, 52f, p)
        p.color = Color.WHITE
        val sp = Path()
        sp.moveTo(30f, 46f); sp.lineTo(42f, 46f); sp.lineTo(56f, 34f)
        sp.lineTo(56f, 74f); sp.lineTo(42f, 62f); sp.lineTo(30f, 62f); sp.close()
        cv.drawPath(sp, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 5f
        p.strokeCap = Paint.Cap.ROUND
        cv.drawArc(RectF(50f, 38f, 82f, 70f), -50f, 100f, false, p)
        cv.drawArc(RectF(40f, 26f, 96f, 82f), -50f, 100f, false, p)
    }
}

class BubbleService : Service() {
    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var bubble: View? = null
    private var bubbleLp: WindowManager.LayoutParams? = null
    private var panel: View? = null

    private val idle = Runnable { redup() }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        startFg()
        removeViews()
        addBubble()
        return START_STICKY
    }

    override fun onDestroy() {
        removeViews()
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
        try { panel?.let { wm.removeView(it) } } catch (e: Exception) {}
        try { bubble?.let { wm.removeView(it) } } catch (e: Exception) {}
        panel = null
        bubble = null
        bubbleLp = null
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
                                    am().adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                                    lastStep++
                                }
                                while (lastStep > step) {
                                    am().adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                                    lastStep--
                                }
                            } catch (ex: Exception) {}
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
                        } else if (moved) {
                            Prefs.setInt(this@BubbleService, "bx", lp.x)
                            Prefs.setInt(this@BubbleService, "by", lp.y)
                        } else if (e.action == MotionEvent.ACTION_UP) {
                            togglePanel(lp, size)
                        }
                        jadwalkanRedup()
                    }
                }
                return true
            }
        })
        wm.addView(v, lp)
        bubble = v
        jadwalkanRedup()
    }

    private fun closePanel() {
        try { panel?.let { wm.removeView(it) } } catch (e: Exception) {}
        panel = null
    }

    // Baris tombol − dan + untuk satu jenis volume
    private fun stepRow(label: String, stream: Int): View {
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        val t = TextView(this)
        t.setTextColor(Color.WHITE)
        t.gravity = Gravity.CENTER
        fun segarkan() {
            t.text = "$label ${am().getStreamVolume(stream)}/${am().getStreamMaxVolume(stream)}"
        }
        fun tombol(teks: String, arah: Int): Button {
            val b = Button(this)
            b.text = teks
            b.setOnClickListener {
                try { am().adjustStreamVolume(stream, arah, AudioManager.FLAG_SHOW_UI) } catch (e: Exception) {}
                segarkan()
            }
            return b
        }
        segarkan()
        row.addView(tombol("−", AudioManager.ADJUST_LOWER))
        row.addView(t, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(tombol("+", AudioManager.ADJUST_RAISE))
        return row
    }

    // Baris tombol profil volume (sekali ketuk)
    private fun profilRow(): View {
        val row = LinearLayout(this)
        ProfilVolume.nama.forEachIndexed { i, n ->
            val b = Button(this)
            b.text = n
            b.textSize = 10f
            b.minWidth = 0
            b.setPadding(0, 0, 0, 0)
            b.setOnClickListener { ProfilVolume.terapkan(this, i) }
            row.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        return row
    }

    private fun togglePanel(blp: WindowManager.LayoutParams, bsize: Int) {
        if (panel != null) { closePanel(); return }
        val color = Prefs.int(this, "bubble", 0xFF2196F3.toInt())
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[2] = hsv[2] * 0.35f
        val bg = GradientDrawable()
        bg.cornerRadius = VolUi.dp(this, 20).toFloat()
        bg.setColor(Color.HSVToColor(0xEE, hsv))

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val pad = VolUi.dp(this, 14)
        box.setPadding(pad, pad, pad, pad)
        box.background = bg
        box.addView(profilRow())
        box.addView(stepRow("Media", AudioManager.STREAM_MUSIC))
        box.addView(stepRow("Dering", AudioManager.STREAM_RING))
        Prefs.order(this).forEach { box.addView(VolUi.block(this, it, Color.WHITE)) }

        val w = VolUi.dp(this, 270)
        val screenW = resources.displayMetrics.widthPixels
        val lp = WindowManager.LayoutParams(
            w, WindowManager.LayoutParams.WRAP_CONTENT, type(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = minOf(blp.x, screenW - w)
        lp.y = blp.y + bsize + VolUi.dp(this, 6)
        wm.addView(box, lp)
        panel = box
    }
}
