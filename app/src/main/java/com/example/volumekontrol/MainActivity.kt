package com.example.volumekontrol

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {

    private val reqWallpaper = 101

    private lateinit var am: AudioManager
    private lateinit var nm: NotificationManager
    private val sliders = mutableListOf<Pair<Int, SeekBar>>()
    private lateinit var status: TextView
    private var updating = false
    private var warnaTeks = Color.BLACK

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val latar = Tema.latar(this)
        val bmp = Tema.wallpaper(this)
        warnaTeks = if (bmp != null) Color.WHITE else Tema.teks(latar)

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
            setTextColor(warnaTeks)
        })
        status = TextView(this).apply {
            textSize = 14f
            setPadding(0, pad / 2, 0, pad)
            setTextColor(warnaTeks)
        }
        root.addView(status)

        root.addView(Button(this).apply {
            text = "Aktifkan gelembung melayang"
            setOnClickListener { startBubble() }
        })
        root.addView(Button(this).apply {
            text = "Matikan gelembung"
            setOnClickListener {
                stopService(Intent(this@MainActivity, OverlayService::class.java))
            }
        })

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

        addProfilSection(root)

        addSlider(root, "Media (musik/video)", AudioManager.STREAM_MUSIC)
        addSlider(root, "Dering", AudioManager.STREAM_RING)
        addSlider(root, "Alarm", AudioManager.STREAM_ALARM)

        addPaketRow(root)
        addColorRow(root, "Warna gelembung", Tema.warnaGelembung) { hex ->
            Tema.simpanGelembung(this, hex)
            terapkan()
        }
        addColorRow(root, "Warna latar (aplikasi & panel)", Tema.warnaLatar) { hex ->
            Tema.simpanLatar(this, hex)
            terapkan()
        }

        judul(root, "Wallpaper")
        root.addView(Button(this).apply {
            text = "Pilih wallpaper dari galeri"
            setOnClickListener { pilihWallpaper() }
        })
        root.addView(Button(this).apply {
            text = "Hapus wallpaper"
            setOnClickListener {
                Tema.hapusWallpaper(this@MainActivity)
                recreate()
            }
        })

        val frame = FrameLayout(this)
        frame.setBackgroundColor(latar)
        val full = ViewGroup.LayoutParams.MATCH_PARENT
        if (bmp != null) {
            val iv = ImageView(this)
            iv.setImageBitmap(bmp)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            frame.addView(iv, FrameLayout.LayoutParams(full, full))
            val scrim = View(this)
            scrim.setBackgroundColor(Color.argb(110, 0, 0, 0))
            frame.addView(scrim, FrameLayout.LayoutParams(full, full))
        }
        val scroll = ScrollView(this)
        scroll.addView(root)
        frame.addView(scroll, FrameLayout.LayoutParams(full, full))
        setContentView(frame)
    }

    private fun judul(parent: LinearLayout, teks: String) {
        val d = resources.displayMetrics.density
        parent.addView(TextView(this).apply {
            text = teks
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(warnaTeks)
            setPadding(0, (24 * d).toInt(), 0, (6 * d).toInt())
        })
    }

    private fun terapkan() {
        if (OverlayService.aktif) {
            startService(Intent(this, OverlayService::class.java).setAction("RELOAD"))
        }
        recreate()
    }

    private fun tombolWarna(label: String, warna: Int, onClick: () -> Unit): Button {
        val d = resources.displayMetrics.density
        val shape = GradientDrawable()
        shape.setColor(warna)
        shape.cornerRadius = 8 * d
        shape.setStroke(maxOf(1, d.toInt()), Color.GRAY)
        val b = Button(this)
        b.text = label
        b.background = shape
        b.setTextColor(Tema.teks(warna))
        b.setOnClickListener { onClick() }
        return b
    }

    private fun margin(): LinearLayout.LayoutParams {
        val d = resources.displayMetrics.density
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.setMargins(0, 0, (8 * d).toInt(), 0)
        return lp
    }

    private fun addPaketRow(parent: LinearLayout) {
        judul(parent, "Tema siap pakai")
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for ((nama, gHex, lHex) in Tema.paket) {
            val b = tombolWarna(nama, Color.parseColor(lHex)) {
                Tema.simpanPaket(this, gHex, lHex)
                terapkan()
            }
            row.addView(b, margin())
        }
        val hs = HorizontalScrollView(this)
        hs.addView(row)
        parent.addView(hs)
    }

    private fun addColorRow(
        parent: LinearLayout,
        title: String,
        options: List<Pair<String, String>>,
        onPick: (String) -> Unit
    ) {
        judul(parent, title)
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for ((name, hex) in options) {
            val b = tombolWarna(name, Color.parseColor(hex)) { onPick(hex) }
            row.addView(b, margin())
        }
        val hs = HorizontalScrollView(this)
        hs.addView(row)
        parent.addView(hs)
    }

    private fun addProfilSection(parent: LinearLayout) {
        judul(parent, "Profil volume")
        parent.addView(TextView(this).apply {
            text = "Ketuk untuk memakai. Tahan lama untuk menghapus profil buatanmu."
            textSize = 12f
            setTextColor(warnaTeks)
        })
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for (p in Profil.semua(this)) {
            val b = Button(this)
            b.text = p.nama
            b.setOnClickListener { terapkanProfil(p) }
            b.setOnLongClickListener {
                if (Profil.kustom(this).any { it.nama == p.nama }) {
                    Profil.hapus(this, p.nama)
                    terapkan()
                }
                true
            }
            row.addView(b, margin())
        }
        val hs = HorizontalScrollView(this)
        hs.addView(row)
        parent.addView(hs)

        val input = EditText(this)
        input.hint = "Nama profil baru"
        input.setTextColor(warnaTeks)
        input.setHintTextColor(Color.GRAY)
        input.isSingleLine = true
        parent.addView(input)
        val simpan = Button(this)
        simpan.text = "Simpan volume sekarang sebagai profil"
        simpan.setOnClickListener {
            val nama = input.text.toString()
            if (nama.isBlank()) {
                Toast.makeText(this, "Isi nama profil dulu", Toast.LENGTH_SHORT).show()
            } else {
                Profil.simpanSaatIni(this, nama)
                terapkan()
            }
        }
        parent.addView(simpan)
    }

    private fun terapkanProfil(p: ProfilVolume) {
        if (p.mode == AudioManager.RINGER_MODE_SILENT && !nm.isNotificationPolicyAccessGranted) {
            Toast.makeText(this, "Izinkan akses 'Jangan Ganggu' dulu", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            return
        }
        safe { Profil.terapkan(this, p) }
        refresh()
    }

    private fun pilihWallpaper() {
        val i = Intent(Intent.ACTION_GET_CONTENT)
        i.type = "image/*"
        startActivityForResult(Intent.createChooser(i, "Pilih wallpaper"), reqWallpaper)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqWallpaper && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null && Tema.simpanWallpaper(this, uri)) {
                recreate()
            } else {
                Toast.makeText(this, "Gagal memuat gambar", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun startBubble() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "Nyalakan izin 'Tampil di atas aplikasi lain', lalu kembali dan tekan tombol ini lagi",
                Toast.LENGTH_LONG
            ).show()
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
            return
        }
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
        val i = Intent(this, OverlayService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        Toast.makeText(this, "Gelembung aktif. Ketuk gelembung untuk atur volume", Toast.LENGTH_LONG).show()
        moveTaskToBack(true)
    }

    private fun addSlider(parent: LinearLayout, title: String, stream: Int) {
        val d = resources.displayMetrics.density
        val label = TextView(this).apply {
            textSize = 16f
            setTextColor(warnaTeks)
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
