package volumeku.baru

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator

// Animasi pembuka: speaker membal, 3 gelombang tergambar, tulisan muncul huruf demi huruf
class SplashView(c: Context, private val selesai: (SplashView) -> Unit) : View(c) {
    private val bg = 0xFFD7D8DC.toInt()
    private val ink = 0xFF141414.toInt()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pop = PathInterpolator(0.3f, 1.6f, 0.5f, 1f)
    private val easeOut = PathInterpolator(0f, 0f, 0.58f, 1f)
    private val spk = Path()
    private val arcs = ArrayList<Path>()
    private val tf = Typeface.create("sans-serif-black", Typeface.NORMAL)
    private val kata = "Volumeku"
    private val tunda = floatArrayOf(0.6f, 0.85f, 1.1f)
    private var t = 0f
    private var anim: ValueAnimator? = null
    private var sudah = false

    init {
        spk.moveTo(14f, 46f)
        spk.lineTo(36f, 46f)
        spk.lineTo(66f, 20f)
        spk.lineTo(66f, 110f)
        spk.lineTo(36f, 84f)
        spk.lineTo(14f, 84f)
        spk.close()
        val a1 = Path(); a1.moveTo(84f, 47f); a1.rQuadTo(16f, 18f, 0f, 36f); arcs.add(a1)
        val a2 = Path(); a2.moveTo(101f, 30f); a2.rQuadTo(32f, 35f, 0f, 70f); arcs.add(a2)
        val a3 = Path(); a3.moveTo(119f, 13f); a3.rQuadTo(48f, 52f, 0f, 104f); arcs.add(a3)
    }

    fun mulai() {
        val a = ValueAnimator.ofFloat(0f, 2.8f)
        a.duration = 2800
        a.interpolator = LinearInterpolator()
        a.addUpdateListener {
            t = it.animatedValue as Float
            invalidate()
        }
        a.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (!sudah) {
                    sudah = true
                    selesai(this@SplashView)
                }
            }
        })
        anim = a
        a.start()
    }

    // ketuk layar = lewati animasi
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) anim?.end()
        return true
    }

    private fun prog(tunda: Float, durasi: Float): Float = ((t - tunda) / durasi).coerceIn(0f, 1f)

    override fun onDraw(cv: Canvas) {
        cv.drawColor(bg)
        val dn = resources.displayMetrics.density
        val w = width / dn
        val h = height / dn
        val y0 = (h - 198f) / 2f
        val x0 = (w - 150f) / 2f
        cv.save()
        cv.scale(dn, dn)

        // ikon speaker
        cv.save()
        cv.translate(x0, y0)
        val v = pop.getInterpolation(prog(0.2f, 0.5f))
        val s = 0.4f + 0.6f * v
        cv.scale(s, s, 50f, 65f)
        p.style = Paint.Style.FILL
        p.color = ink
        p.alpha = (255 * v.coerceIn(0f, 1f)).toInt()
        cv.drawPath(spk, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 8f
        p.strokeJoin = Paint.Join.ROUND
        cv.drawPath(spk, p)
        cv.restore()

        // tiga gelombang
        cv.save()
        cv.translate(x0, y0)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 11f
        p.strokeCap = Paint.Cap.ROUND
        p.color = ink
        for (i in arcs.indices) {
            val f = easeOut.getInterpolation(prog(tunda[i], 0.5f))
            if (f < 0.01f) continue
            val pm = PathMeasure(arcs[i], false)
            val seg = Path()
            pm.getSegment(0f, pm.length * f, seg, true)
            cv.drawPath(seg, p)
        }
        cv.restore()

        // tulisan huruf demi huruf
        p.style = Paint.Style.FILL
        p.typeface = tf
        p.textSize = 42f
        p.letterSpacing = -0.024f
        val total = p.measureText(kata)
        val sx = (w - total) / 2f
        val garis = y0 + 130f + 18f + 38f
        for (i in kata.indices) {
            val f = easeOut.getInterpolation(prog(1.4f + i * 0.09f, 0.4f))
            if (f <= 0f) continue
            val x = sx + p.measureText(kata.substring(0, i))
            p.color = ink
            p.alpha = (255 * f).toInt()
            cv.drawText(kata[i].toString(), x, garis + 14f * (1f - f), p)
        }
        cv.restore()
    }
}
