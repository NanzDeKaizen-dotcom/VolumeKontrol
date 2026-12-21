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

    fun slider(c: Context, label: String, stream: Int, tc: Int): View {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val box = LinearLayout(c)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(0, dp(c, 4), 0, dp(c, 4))
        val t = TextView(c)
        t.text = label
        t.setTextColor(tc)
        box.addView(t)
        val sb = SeekBar(c)
        sb.max = am.getStreamMaxVolume(stream)
        sb.progress = am.getStreamVolume(stream)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                if (u) try { am.setStreamVolume(stream, p, 0) } catch (e: Exception) {}
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        box.addView(sb)
        return box
    }

    fun modes(c: Context): View {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val row = LinearLayout(c)
        fun btn(t: String, mode: Int) {
            val b = Button(c)
            b.text = t
            b.setOnClickListener {
                try {
                    am.ringerMode = mode
                } catch (e: SecurityException) {
                    Toast.makeText(c, "Izinkan akses Jangan Ganggu dulu", Toast.LENGTH_LONG).show()
                    c.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
            row.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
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
