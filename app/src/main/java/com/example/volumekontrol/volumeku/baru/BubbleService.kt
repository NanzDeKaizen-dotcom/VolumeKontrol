package volumeku.baru

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.*
import android.widget.LinearLayout
import kotlin.math.abs

class BubbleView(c: Context, private val col: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(cv: Canvas) {
        cv.scale(width / 108f, width / 108f)
        p.style = Paint.Style.FILL
        p.color = col
        cv.drawCircle(54f, 54f, 52f, p)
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
    private var bubble: View? = null
    private var panel: View? = null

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
        try { panel?.let { wm.removeView(it) } } catch (e: Exception) {}
        try { bubble?.let { wm.removeView(it) } } catch (e: Exception) {}
        panel = null
        bubble = null
    }

    private fun addBubble() {
        val size = VolUi.dp(this, Prefs.int(this, "size", 56))
        val color = Prefs.int(this, "bubble", 0xFF2196F3.toInt())
        val v = BubbleView(this, color)
        val lp = WindowManager.LayoutParams(
            size, size, type(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = Prefs.int(this, "bx", 20)
        lp.y = Prefs.int(this, "by", 300)

        v.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
            override fun onTouch(view: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - tx).toInt()
                        val dy = (e.rawY - ty).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) moved = true
                        if (moved) {
                            lp.x = sx + dx; lp.y = sy + dy
                            wm.updateViewLayout(view, lp)
                            if (panel != null) closePanel()
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (moved) {
                            Prefs.setInt(this@BubbleService, "bx", lp.x)
                            Prefs.setInt(this@BubbleService, "by", lp.y)
                        } else togglePanel(lp, size)
                    }
                }
                return true
            }
        })
        wm.addView(v, lp)
        bubble = v
    }

    private fun closePanel() {
        try { panel?.let { wm.removeView(it) } } catch (e: Exception) {}
        panel = null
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
