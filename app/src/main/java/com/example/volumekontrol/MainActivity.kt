package com.example.volumekontrol

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.*

class MainActivity : Activity() {

    private lateinit var am: AudioManager
    private lateinit var nm: NotificationManager
    private val sliders = mutableListOf<Pair<Int, SeekBar>>()
    private lateinit var status: TextView
    private var updating = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val d = resources.displayMetrics.density
        val pad = (20 * d).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }

        root.addView(TextView(this).apply {
            text = "Kontrol Volume"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
        })
        status = TextView(this).apply { textSize = 14f; setPadding(0, pad / 2, 0, pad) }
        root.addView(status)

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun quick(label: String, action: () -> Unit) {
            row.addView(Button(this).apply {
                text = label
                setOnClickListener { action(); refresh() }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        quick("Senyap") { setSilent() }
        quick("Getar") { safe { am.ringerMode = AudioManager.RINGER_MODE_VIBRATE } }
        quick("Keras") { setLoud() }
        root.addView(row)

        addSlider(root, "Media (musik/video)", AudioManager.STREAM_MUSIC)
        addSlider(root, "Dering", AudioManager.STREAM_RING)
        addSlider(root, "Alarm", AudioManager.STREAM_ALARM)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun addSlider(parent: LinearLayout, title: String, stream: Int) {
        val d = resources.displayMetrics.density
        val label = TextView(this).apply {
            textSize = 16f
            setPadding(0, (24 * d).toInt(), 0, 0)
        }
        val bar = SeekBar(this).apply {
            max = am.getStreamMaxVolume(stream)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    val pct = if (s.max == 0) 0 else p * 100 / s.max
                    label.text = "$title: $pct%"
                    if (fromUser && !updating) safe { am.setStreamVolume(stream, p, 0) }
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        parent.addView(label)
        parent.addView(bar)
        sliders.add(Pair(stream, bar))
    }

    private fun setSilent() {
        if (!nm.isNotificationPolicyAccessGranted) {
            Toast.makeText(this, "Izinkan akses 'Jangan Ganggu' dulu agar mode senyap bisa dipakai", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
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

    private fun safe(block: () -> Unit) {
        try { block() } catch (e: SecurityException) {
            Toast.makeText(this, "Butuh izin 'Jangan Ganggu' untuk perubahan ini", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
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

    override fun onResume() {
        super.onResume()
        contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        refresh()
    }

    override fun onPause() {
        super.onPause()
        contentResolver.unregisterContentObserver(observer)
    }
}
