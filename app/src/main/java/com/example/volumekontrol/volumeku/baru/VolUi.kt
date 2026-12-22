package volumeku.baru

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.*

object VolUi {
    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    private fun audio(c: Context) = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun gagal(c: Context, e: Exception) {
        Toast.makeText(c, "Gagal: ${e.message}", Toast.LENGTH_LONG).show()
        if (e is SecurityException) {
            c.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private var pesan: Toast? = null

    private fun atur(c: Context, stream: Int, nilai: Int) {
        try {
            val am = audio(c)
            am.setStreamVolume(stream, nilai, AudioManager.FLAG_SHOW_UI)
            // Kalau ditolak, coba naik/turun satu per satu
            var coba = 0
            while (am.getStreamVolume(stream) != nilai && coba < 16) {
                val arah = if (nilai > am.getStreamVolume(stream)) AudioManager.ADJUST_RAISE
                else AudioManager.ADJUST_LOWER
                am.adjustStreamVolume(stream, arah, AudioManager.FLAG_SHOW_UI)
                coba++
            }
            pesan?.cancel()
            if (am.getStreamVolume(stream) != nilai) {
                pesan = Toast.makeText(
                    c,
                    "Ditolak HP: minta $nilai, tetap ${am.getStreamVolume(stream)}, mode ${am.ringerMode}, terkunci ${am.isVolumeFixed}",
                    Toast.LENGTH_LONG
                )
                pesan?.show()
            }
        } catch (e: Exception) {
            gagal(c, e)
        }
    }

    fun slider(c: Context, label: String, stream: Int, tc: Int): View {
        val am = audio(c)
        val box = LinearLayout(c)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, dp(c, 4), 0, dp(c, 4))

        val t = TextView(c)
        t.setTextColor(tc)
        box.addView(t)

        val sb = SeekBar(c)
        sb.max = am.getStreamMaxVolume(stream)
        var digeser = false

        fun segarkan() {
            val v = am.getStreamVolume(stream)
            t.text = "$label: $v/${sb.max}"
            if (!digeser) sb.progress = v
        }

        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                if (u) {
                    atur(c, stream, p)
                    segarkan()
                }
            }
            override fun onStartTrackingTouch(s: SeekBar?) { digeser = true }
            override fun onStopTrackingTouch(s: SeekBar?) {
                digeser = false
                segarkan()
            }
        })
        box.addView(sb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 36)))
        segarkan()

        val ulang = object : Runnable {
            override fun run() {
                segarkan()
                box.postDelayed(this, 500)
            }
        }
        box.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { box.post(ulang) }
            override fun onViewDetachedFromWindow(v: View) { box.removeCallbacks(ulang) }
        })
        return box
    }

    fun modes(c: Context): View {
        val am = audio(c)
        val row = LinearLayout(c)
        fun btn(t: String, mode: Int) {
            val b = Gaya.pill(c, t, null) {
                try {
                    am.ringerMode = mode
                    if (mode == AudioManager.RINGER_MODE_NORMAL) {
                        atur(c, AudioManager.STREAM_RING, am.getStreamMaxVolume(AudioManager.STREAM_RING))
                        atur(c, AudioManager.STREAM_MUSIC, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
                    }
                } catch (e: Exception) {
                    gagal(c, e)
                }
            }
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(dp(c, 3), dp(c, 4), dp(c, 3), dp(c, 4))
            row.addView(b, lp)
        }
        btn("Senyap", AudioManager.RINGER_MODE_SILENT)
        btn("Getar", AudioManager.RINGER_MODE_VIBRATE)
        btn("Keras", AudioManager.RINGER_MODE_NORMAL)
        return row
    }

    fun block(c: Context, id: String, tc: Int): View = when (id) {
        "media" -> slider(c, "Volume Media", AudioManager.STREAM_MUSIC, tc)
        "ring" -> slider(c, "Volume Dering", AudioManager.STREAM_RING, tc)
        "alarm" -> slider(c, "Volume Alarm", AudioManager.STREAM_ALARM, tc)
        else -> modes(c)
    }
}
