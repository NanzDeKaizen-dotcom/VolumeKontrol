package volumeku.baru

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val W = ViewGroup.LayoutParams.WRAP_CONTENT
    private val M = ViewGroup.LayoutParams.MATCH_PARENT
    private fun d(v: Int) = VolUi.dp(this, v)

    private var svRef: ScrollView? = null
    private var scrollSimpan = 0
    private var resetScroll = false
    private var halaman = 0
    private lateinit var col: LinearLayout

    // ---- fitur sinyal ----
    private val pemantau by lazy { PemantauSinyal(this) }
    private val handler = Handler(Looper.getMainLooper())
    private var tvSel: TextView? = null
    private var tvSelInfo: TextView? = null
    private var batangSel: BatangSinyal? = null
    private var tvWifi: TextView? = null
    private var tvWifiInfo: TextView? = null
    private var batangWifi: BatangSinyal? = null
    private var meter: MeterSinyal? = null
    private var tvPemburu: TextView? = null
    private var pemburuOn = false
    private var sumberWifi = false
    private var tone: ToneGenerator? = null
    private val abu = 0xFFA0A8B0.toInt()

    private val bubbleColors = intArrayOf(
        0xFF2196F3.toInt(), 0xFFF44336.toInt(), 0xFF4CAF50.toInt(), 0xFFFF9800.toInt(),
        0xFF9C27B0.toInt(), 0xFFE91E63.toInt(), 0xFF00BCD4.toInt(), 0xFFFFC107.toInt()
    )
    private val bgColors = intArrayOf(
        0xFF121212.toInt(), 0xFF1A237E.toInt(), 0xFF004D40.toInt(), 0xFF4A148C.toInt(),
        0xFF3E2723.toInt(), 0xFF263238.toInt(), 0xFF880E4F.toInt(), 0xFF000000.toInt()
    )
    private val names = mapOf(
        "media" to "Volume Media", "ring" to "Volume Dering",
        "alarm" to "Volume Alarm", "mode" to "Mode Suara"
    )

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 2)
        }
        buildUi()
        if (b == null) tampilSplash()
    }

    override fun onPause() {
        super.onPause()
        hentikanSinyal()
    }

    override fun onResume() {
        super.onResume()
        if (halaman == 4) mulaiSinyal()
    }

    private fun tampilSplash() {
        val sp = SplashView(this) { v ->
            v.animate().alpha(0f).setDuration(300).withEndAction {
                (v.parent as? ViewGroup)?.removeView(v)
            }.start()
        }
        addContentView(sp, ViewGroup.LayoutParams(M, M))
        sp.mulai()
    }

    private fun aksen() = Prefs.int(this, "bubble", 0xFF2196F3.toInt())

    private fun tv(t: String, size: Float = 15f, warna: Int = Color.WHITE, tebal: Boolean = false): TextView {
        val x = TextView(this)
        x.text = t
        x.textSize = size
        x.setTextColor(warna)
        x.typeface = if (tebal) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        return x
    }

    private fun judul(caption: String, title: String): View =
        vbox(tv(caption, 12f, abu, true), tv(title, 24f, Color.WHITE, true))

    private fun card(v: View): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val g = GradientDrawable()
        g.cornerRadius = d(26).toFloat()
        g.setColor(0xE60E1217.toInt())
        g.setStroke(d(1), 0x22FFFFFF)
        box.background = g
        box.setPadding(d(16), d(14), d(16), d(14))
        box.addView(v)
        return box
    }

    private fun vbox(vararg views: View): View {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        views.forEach { l.addView(it) }
        return l
    }

    private fun masuk(v: View, atas: Int = 0, bawah: Int = 12) {
        val lp = LinearLayout.LayoutParams(M, W)
        lp.topMargin = d(atas)
        lp.bottomMargin = d(bawah)
        col.addView(v, lp)
    }

    private fun kepala(caption: String, judulHalaman: String) {
        masuk(tv(caption, 14f, abu, true), 0, 0)
        masuk(tv(judulHalaman, 36f, Color.WHITE, true), 0, 14)
    }

    private fun colorRow(colors: IntArray, key: String, def: Int, after: () -> Unit): View {
        val sc = HorizontalScrollView(this)
        sc.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(this)
        val cur = Prefs.int(this, key, def)
        colors.forEach { c ->
            val dot = View(this)
            val g = GradientDrawable()
            g.shape = GradientDrawable.OVAL
            g.setColor(c)
            if (c == cur) g.setStroke(d(3), Color.WHITE) else g.setStroke(d(1), 0x66FFFFFF)
            dot.background = g
            val lp = LinearLayout.LayoutParams(d(40), d(40))
            lp.setMargins(d(5), d(8), d(5), d(8))
            dot.setOnClickListener { Prefs.setInt(this, key, c); after() }
            row.addView(dot, lp)
        }
        sc.addView(row)
        return sc
    }

    private fun saklar(teks: String, key: String, def: Int): Switch {
        val s = Switch(this)
        s.text = teks
        s.setTextColor(Color.WHITE)
        s.isChecked = Prefs.int(this, key, def) == 1
        s.setOnCheckedChangeListener { _, on -> Prefs.setInt(this, key, if (on) 1 else 0) }
        return s
    }

    private fun isOn() = Prefs.int(this, "bubble_on", 0) == 1

    private fun startBubble() {
        val i = Intent(this, BubbleService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    private fun restartBubble() {
        if (isOn() && Settings.canDrawOverlays(this)) startBubble()
    }

    private fun kirimDim() {
        if (isOn() && Settings.canDrawOverlays(this)) {
            startService(Intent(this, BubbleService::class.java).setAction("DIM"))
        }
    }

    private fun toggleBubble() {
        if (isOn()) {
            stopService(Intent(this, BubbleService::class.java))
            Prefs.setInt(this, "bubble_on", 0)
        } else {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Izinkan 'Tampil di atas aplikasi lain', lalu kembali", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                return
            }
            Prefs.setInt(this, "bubble_on", 1)
            startBubble()
        }
        buildUi()
    }

    private fun move(id: String, dir: Int) {
        val l = Prefs.order(this)
        val i = l.indexOf(id)
        val j = i + dir
        if (j < 0 || j >= l.size) return
        l[i] = l[j].also { l[j] = l[i] }
        Prefs.setStr(this, "order", l.joinToString(","))
        buildUi()
        restartBubble()
    }

    private fun setIcon(name: String) {
        val base = MainActivity::class.java.name.substringBeforeLast('.')
        listOf("IconBiru", "IconMerah", "IconHijau").forEach {
            packageManager.setComponentEnabledSetting(
                ComponentName(this, "$base.$it"),
                if (it == name) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
        Toast.makeText(this, "Ikon diganti, tunggu beberapa detik", Toast.LENGTH_LONG).show()
    }

    private fun ubahNama(i: Int) {
        val et = EditText(this)
        et.setText(ProfilVolume.nama(this, i))
        AlertDialog.Builder(this)
            .setTitle("Nama profil")
            .setView(et)
            .setPositiveButton("Simpan") { _, _ ->
                ProfilVolume.ubahNama(this, i, et.text.toString())
                restartBubble()
                buildUi()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun pilihHalaman(n: Int) {
        if (halaman == 4 && n != 4) hentikanSinyal()
        halaman = n
        resetScroll = true
        buildUi()
    }

    // ================= HALAMAN 1: VOLUME =================
    private fun halamanVolume() {
        val ak = aksen()
        val tanggal = SimpleDateFormat("EEEE, d MMMM", Locale("id", "ID")).format(Date())
        kepala(tanggal, "Volumeku")

        val hero = LinearLayout(this)
        hero.gravity = Gravity.CENTER_VERTICAL
        val pv = BubbleView(this, ak, Prefs.int(this, "shape", 0))
        hero.addView(pv, LinearLayout.LayoutParams(d(76), d(76)))
        val tx = LinearLayout(this)
        tx.orientation = LinearLayout.VERTICAL
        tx.setPadding(d(16), 0, d(8), 0)
        tx.addView(tv(if (isOn()) "Aktif" else "Mati", 30f, Color.WHITE, true))
        tx.addView(tv("Gelembung volume", 13f, abu, true))
        hero.addView(tx, LinearLayout.LayoutParams(0, W, 1f))
        hero.addView(Gaya.pill(this, if (isOn()) "Matikan" else "Nyalakan", ak) { toggleBubble() })
        masuk(card(hero), 0, 18)

        masuk(judul("Kontrol langsung", "Volume"), 4, 8)
        Prefs.order(this).forEach { masuk(card(VolUi.block(this, it, Color.WHITE))) }
        Ekstra.slider(this, Color.WHITE).forEach { masuk(card(it)) }
    }

    // ================= HALAMAN 2: PROFIL =================
    private fun halamanProfil() {
        val ak = aksen()
        kepala("Sekali ketuk", "Profil")

        val profilBox = LinearLayout(this)
        profilBox.orientation = LinearLayout.VERTICAL
        profilBox.addView(tv("Atur volume dulu sesuai mau, lalu tekan Simpan di profil itu.", 12f, abu))
        val jml = ProfilVolume.jumlah(this)
        for (i in 0 until jml) {
            val n = ProfilVolume.nama(this, i)
            val judulP = tv(n, 17f, Color.WHITE, true)
            judulP.setPadding(0, d(12), 0, 0)
            profilBox.addView(judulP)
            val row = LinearLayout(this)
            fun tbl(t: String, solid: Int?, aksi: () -> Unit) {
                val b = Gaya.pill(this, t, solid, aksi)
                b.textSize = 12f
                val lp = LinearLayout.LayoutParams(0, W, 1f)
                lp.setMargins(d(2), d(6), d(2), d(2))
                row.addView(b, lp)
            }
            tbl("Pakai", ak) { ProfilVolume.terapkan(this, i); buildUi() }
            tbl("Simpan", null) {
                ProfilVolume.simpan(this, i)
                Toast.makeText(this, "Profil $n disimpan", Toast.LENGTH_SHORT).show()
            }
            tbl("Nama", null) { ubahNama(i) }
            tbl("Hapus", null) { ProfilVolume.hapus(this, i); restartBubble(); buildUi() }
            profilBox.addView(row)
        }
        val tambahLp = LinearLayout.LayoutParams(M, W)
        tambahLp.topMargin = d(14)
        profilBox.addView(Gaya.pill(this, "+ Tambah profil dari volume sekarang", ak) {
            if (!ProfilVolume.tambah(this)) {
                Toast.makeText(this, "Maksimal ${ProfilVolume.MAKS} profil", Toast.LENGTH_SHORT).show()
            }
            restartBubble()
            buildUi()
        }, tambahLp)
        masuk(card(profilBox))

        val pilihan = ArrayList<String>()
        pilihan.add("Tidak ada")
        for (i in 0 until ProfilVolume.jumlah(this)) pilihan.add(ProfilVolume.nama(this, i))
        fun spinner(key: String): Spinner {
            val sp = Spinner(this)
            sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, pilihan)
            sp.setSelection((Prefs.int(this, key, -1) + 1).coerceIn(0, pilihan.size - 1))
            sp.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    if (pos - 1 != Prefs.int(this@MainActivity, key, -1)) {
                        Prefs.setInt(this@MainActivity, key, pos - 1)
                    }
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            return sp
        }
        masuk(card(vbox(
            tv("Profil otomatis", 16f, Color.WHITE, true),
            tv("Jalan saat gelembung aktif.", 12f, abu),
            tv("Saat headset atau Bluetooth tersambung:", 13f),
            spinner("auto_on"),
            tv("Saat headset atau Bluetooth dicabut:", 13f),
            spinner("auto_off")
        )))
    }

    // ================= HALAMAN 3: TATA LETAK =================
    private fun halamanLetak() {
        kepala("Atur susunan dan ukuran", "Tata letak")

        // susunan kontrol volume
        val order = Prefs.order(this)
        val sus = LinearLayout(this)
        sus.orientation = LinearLayout.VERTICAL
        sus.addView(tv("Urutan kontrol volume", 16f, Color.WHITE, true))
        sus.addView(tv("Berlaku di layar Volume dan di panel gelembung.", 12f, abu))
        order.forEach { id ->
            val row = LinearLayout(this)
            row.gravity = Gravity.CENTER_VERTICAL
            row.addView(tv(names[id] ?: id, 15f), LinearLayout.LayoutParams(0, W, 1f))
            val up = Gaya.pill(this, "▲", null) { move(id, -1) }
            val dn = Gaya.pill(this, "▼", null) { move(id, 1) }
            val lp1 = LinearLayout.LayoutParams(d(56), W)
            lp1.setMargins(d(3), d(5), d(3), d(5))
            val lp2 = LinearLayout.LayoutParams(d(56), W)
            lp2.setMargins(d(3), d(5), d(3), d(5))
            row.addView(up, lp1)
            row.addView(dn, lp2)
            sus.addView(row)
        }
        masuk(card(sus))

        // ukuran gelembung
        val sizeLabel = tv("Ukuran gelembung: ${Prefs.int(this, "size", 56)}", 14f)
        val sizeBar = SeekBar(this)
        sizeBar.max = 80
        sizeBar.progress = Prefs.int(this, "size", 56) - 40
        sizeBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                sizeLabel.text = "Ukuran gelembung: ${p + 40}"
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                Prefs.setInt(this@MainActivity, "size", (s?.progress ?: 16) + 40)
                restartBubble()
            }
        })
        masuk(card(vbox(tv("Gelembung", 16f, Color.WHITE, true), sizeLabel, sizeBar)))

        // ukuran panel
        val skala0 = Prefs.int(this, "panel_skala", 85).coerceIn(50, 130)
        val panelLabel = tv("Ukuran panel: $skala0%", 14f)
        val panelBar = SeekBar(this)
        panelBar.max = 80
        panelBar.progress = skala0 - 50
        panelBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                panelLabel.text = "Ukuran panel: ${p + 50}%"
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                Prefs.setInt(this@MainActivity, "panel_skala", (s?.progress ?: 35) + 50)
            }
        })
        masuk(card(vbox(
            tv("Panel volume", 16f, Color.WHITE, true),
            tv("Jendela yang muncul saat gelembung diketuk. Bisa juga diubah dengan tombol − dan + di panel.", 12f, abu),
            panelLabel, panelBar
        )))

        // kejelasan & tepi layar
        val alphaLabel = tv("Kejelasan saat diam: ${Prefs.int(this, "alpha", 60)}% (100% = tidak memudar)", 14f)
        val alphaBar = SeekBar(this)
        alphaBar.max = 80
        alphaBar.progress = Prefs.int(this, "alpha", 60) - 20
        alphaBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                alphaLabel.text = "Kejelasan saat diam: ${p + 20}% (100% = tidak memudar)"
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                Prefs.setInt(this@MainActivity, "alpha", (s?.progress ?: 40) + 20)
                restartBubble()
            }
        })
        masuk(card(vbox(
            tv("Perilaku saat diam", 16f, Color.WHITE, true),
            alphaLabel, alphaBar,
            saklar("Menempel ke tepi layar saat diam", "snap", 1)
        )))
    }

    // ================= HALAMAN 4: TEMA & WALLPAPER =================
    private fun halamanTema() {
        val ak = aksen()
        kepala("Warna dan gambar", "Tema")

        masuk(card(vbox(
            tv("Warna headset gelembung", 16f, Color.WHITE, true),
            colorRow(bubbleColors, "bubble", bubbleColors[0]) { restartBubble(); buildUi() }
        )))

        // wallpaper dan warna latar
        val pick = Gaya.pill(this, "Pilih wallpaper dari galeri", ak) {
            val i = Intent(Intent.ACTION_GET_CONTENT)
            i.type = "image/*"
            startActivityForResult(i, 1)
        }
        val del = Gaya.pill(this, "Hapus wallpaper", null) { Prefs.setInt(this, "wall", 0); buildUi() }
        val latar = LinearLayout(this)
        latar.orientation = LinearLayout.VERTICAL
        latar.addView(tv("Wallpaper & warna latar", 16f, Color.WHITE, true))
        latar.addView(colorRow(bgColors, "bg", bgColors[0]) { Prefs.setInt(this, "wall", 0); buildUi() })
        val pickLp = LinearLayout.LayoutParams(M, W)
        pickLp.setMargins(0, d(4), 0, d(4))
        latar.addView(pick, pickLp)
        val delLp = LinearLayout.LayoutParams(M, W)
        delLp.setMargins(0, d(4), 0, d(2))
        latar.addView(del, delLp)
        masuk(card(latar))

        // panel
        val temaPanel = LinearLayout(this)
        listOf("Gelap" to 0, "Terang" to 1).forEach { (t, n) ->
            val b = Gaya.pill(this, t, if (Prefs.int(this, "panel_light", 0) == n) ak else null) {
                Prefs.setInt(this, "panel_light", n)
                buildUi()
            }
            val lp = LinearLayout.LayoutParams(0, W, 1f)
            lp.setMargins(d(3), d(6), d(3), d(6))
            temaPanel.addView(b, lp)
        }
        val ikuti = Gaya.pill(this, "Ikuti warna gelembung", if (Prefs.int(this, "panel_color", 0) == 0) ak else null) {
            Prefs.setInt(this, "panel_color", 0)
            buildUi()
        }
        masuk(card(vbox(
            tv("Warna & tema panel", 16f, Color.WHITE, true),
            colorRow(bubbleColors, "panel_color", 0) { buildUi() },
            ikuti, temaPanel
        )))

        // ikon aplikasi
        val ik = LinearLayout(this)
        listOf(
            Triple("Biru", "IconBiru", 0xFF2196F3.toInt()),
            Triple("Merah", "IconMerah", 0xFFF44336.toInt()),
            Triple("Hijau", "IconHijau", 0xFF4CAF50.toInt())
        ).forEach { (t, n, w) ->
            val b = Gaya.pill(this, t, w) { setIcon(n) }
            val lp = LinearLayout.LayoutParams(0, W, 1f)
            lp.setMargins(d(3), d(6), d(3), d(2))
            ik.addView(b, lp)
        }
        masuk(card(vbox(tv("Warna ikon aplikasi", 16f, Color.WHITE, true), ik)))
    }

    // ================= HALAMAN 5: LAINNYA =================
    private fun halamanLainnya() {
        kepala("Fitur tambahan", "Lainnya")

        val dimAktif = if (Prefs.int(this, "dim_on", 0) == 1) Prefs.int(this, "dim", 0).coerceIn(0, 75) else 0
        val dimLabel = tv("Redup layar ekstra: $dimAktif%", 14f)
        val dimBar = SeekBar(this)
        dimBar.max = 75
        dimBar.progress = dimAktif
        dimBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                dimLabel.text = "Redup layar ekstra: $p%"
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                val p = s?.progress ?: 0
                Prefs.setInt(this@MainActivity, "dim", p)
                Prefs.setInt(this@MainActivity, "dim_on", if (p > 0) 1 else 0)
                kirimDim()
            }
        })
        masuk(card(vbox(
            tv("Redup layar ekstra", 16f, Color.WHITE, true),
            tv("Menggelapkan layar lebih dari kecerahan terendah bawaan HP. Aktif saat gelembung menyala. Slider yang sama ada di panel gelembung.", 12f, abu),
            dimLabel, dimBar
        )))

        masuk(card(vbox(
            tv("Opsi lain", 16f, Color.WHITE, true),
            saklar("Nyalakan gelembung otomatis saat HP menyala", "boot", 1),
            tv("Di Oppo, izinkan juga 'Mulai otomatis' untuk aplikasi ini di pengaturan HP.", 12f, abu),
            saklar("Slider Volume Panggilan", "show_call", 0),
            saklar("Slider Volume Notifikasi", "show_notif", 0)
        )))

        val efekSw = Switch(this)
        efekSw.text = "Aktifkan bass & equalizer"
        efekSw.setTextColor(Color.WHITE)
        efekSw.isChecked = Prefs.int(this, "efek_on", 0) == 1
        efekSw.setOnCheckedChangeListener { _, on ->
            Prefs.setInt(this, "efek_on", if (on) 1 else 0)
            restartBubble()
        }
        val bassLabel = tv("Bass: ${Prefs.int(this, "bass", 0) / 10}%", 14f)
        val bassBar = SeekBar(this)
        bassBar.max = 100
        bassBar.progress = Prefs.int(this, "bass", 0) / 10
        bassBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, u: Boolean) {
                bassLabel.text = "Bass: $p%"
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {
                Prefs.setInt(this@MainActivity, "bass", (s?.progress ?: 0) * 10)
                restartBubble()
            }
        })
        val preset = ArrayList<String>()
        preset.add("Tanpa preset")
        preset.addAll(Efek.namaPreset(this))
        val spPreset = Spinner(this)
        spPreset.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, preset)
        spPreset.setSelection((Prefs.int(this, "eq_preset", -1) + 1).coerceIn(0, preset.size - 1))
        spPreset.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                if (pos - 1 != Prefs.int(this@MainActivity, "eq_preset", -1)) {
                    Prefs.setInt(this@MainActivity, "eq_preset", pos - 1)
                    restartBubble()
                }
            }
            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        masuk(card(vbox(
            tv("Bass & equalizer (eksperimen)", 16f, Color.WHITE, true),
            tv("Hasilnya tergantung HP, bisa saja tidak terasa. Hanya aktif saat gelembung menyala.", 12f, abu),
            efekSw, bassLabel, bassBar, spPreset
        )))
    }

    // ================= HALAMAN 5: SINYAL =================
    private fun labelLevel(l: Int) = when (l) {
        0 -> "Sangat lemah"
        1 -> "Lemah"
        2 -> "Cukup"
        3 -> "Bagus"
        else -> "Sangat bagus"
    }

    private fun warnaLevel(l: Int) = when (l) {
        0, 1 -> 0xFFF44336.toInt()
        2 -> 0xFFFFC107.toInt()
        else -> 0xFF4CAF50.toInt()
    }

    private fun skorSumber(): Float? {
        return if (sumberWifi) {
            val w = pemantau.wifi() ?: return null
            ((w.rssi + 90) / 60f).coerceIn(0f, 1f)
        } else {
            val dbm = pemantau.dbmSeluler ?: return null
            ((dbm + 120) / 70f).coerceIn(0f, 1f)
        }
    }

    private val refresh = object : Runnable {
        override fun run() {
            perbarui()
            handler.postDelayed(this, 1000)
        }
    }

    private fun perbarui() {
        val dbm = pemantau.dbmSeluler
        val lv = pemantau.levelSeluler
        tvSel?.text = if (dbm != null) "$dbm dBm" else "—"
        val jenis = pemantau.jenisJaringan()
        val oper = pemantau.operatorNama
        tvSelInfo?.text = if (dbm != null) {
            labelLevel(lv) + (if (jenis.isNotEmpty()) " · $jenis" else "") + (if (oper.isNotEmpty()) " · $oper" else "")
        } else "Mengukur… (pastikan ada kartu SIM dan bukan mode pesawat)"
        batangSel?.level = lv
        batangSel?.warna = warnaLevel(lv)
        batangSel?.invalidate()

        val w = pemantau.wifi()
        tvWifi?.text = if (w != null) "${w.rssi} dBm" else "—"
        tvWifiInfo?.text = if (w != null) "${labelLevel(w.level)} · ${w.frekuensi} MHz · ${w.kecepatan} Mbps" else "Tidak tersambung ke WiFi"
        batangWifi?.level = w?.level ?: 0
        batangWifi?.warna = warnaLevel(w?.level ?: 0)
        batangWifi?.invalidate()

        if (!pemburuOn) {
            meter?.skor = skorSumber() ?: 0f
            meter?.invalidate()
        }
    }

    private val bip = object : Runnable {
        override fun run() {
            if (!pemburuOn) return
            val skor = skorSumber()
            meter?.skor = skor ?: 0f
            meter?.invalidate()
            val jeda: Long
            if (skor == null) {
                tvPemburu?.text = "Sinyal belum terbaca…"
                jeda = 1500L
            } else {
                val dbm = if (sumberWifi) pemantau.wifi()?.rssi else pemantau.dbmSeluler
                tvPemburu?.text = "Kekuatan ${dbm ?: "—"} dBm · bip tiap ${(1500 - skor * 1350).toInt().coerceIn(120, 1500)} ms"
                try { tone?.startTone(ToneGenerator.TONE_DTMF_8, 60) } catch (e: Exception) {}
                jeda = (1500 - skor * 1350).toLong().coerceIn(120L, 1500L)
            }
            handler.postDelayed(this, jeda)
        }
    }

    private fun mulaiSinyal() {
        pemantau.mulai()
        handler.removeCallbacks(refresh)
        handler.post(refresh)
    }

    private fun mulaiPemburu() {
        try { tone = ToneGenerator(AudioManager.STREAM_MUSIC, 90) } catch (e: Exception) { tone = null }
        pemburuOn = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.removeCallbacks(bip)
        handler.post(bip)
    }

    private fun hentikanPemburu() {
        pemburuOn = false
        handler.removeCallbacks(bip)
        try { tone?.release() } catch (e: Exception) {}
        tone = null
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun hentikanSinyal() {
        handler.removeCallbacks(refresh)
        hentikanPemburu()
        pemantau.berhenti()
    }

    private fun catatTitik() {
        val sel = pemantau.dbmSeluler
        val w = pemantau.wifi()
        if (sel == null && w == null) {
            Toast.makeText(this, "Belum ada sinyal yang terbaca", Toast.LENGTH_SHORT).show()
            return
        }
        val et = EditText(this)
        et.hint = "Nama titik, mis. Teras"
        AlertDialog.Builder(this)
            .setTitle("Catat titik ini")
            .setMessage("Seluler: ${sel ?: "—"} dBm  ·  WiFi: ${w?.rssi ?: "—"} dBm")
            .setView(et)
            .setPositiveButton("Simpan") { _, _ ->
                CatatanSinyal.tambah(this, et.text.toString(), sel, w?.rssi)
                buildUi()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun halamanSinyal() {
        val ak = aksen()
        kepala("Cari sinyal terbaik", "Sinyal")

        // sinyal seluler
        val a1 = tv("—", 32f, Color.WHITE, true)
        val a2 = tv("Mengukur…", 13f, abu)
        val a3 = BatangSinyal(this)
        tvSel = a1
        tvSelInfo = a2
        batangSel = a3
        val barisSel = LinearLayout(this)
        barisSel.gravity = Gravity.CENTER_VERTICAL
        barisSel.addView(vbox(a1, a2), LinearLayout.LayoutParams(0, W, 1f))
        barisSel.addView(a3, LinearLayout.LayoutParams(d(56), d(44)))
        masuk(card(vbox(tv("Sinyal seluler", 16f, Color.WHITE, true), barisSel)))

        // sinyal WiFi
        val b1 = tv("—", 32f, Color.WHITE, true)
        val b2 = tv("Mengukur…", 13f, abu)
        val b3 = BatangSinyal(this)
        tvWifi = b1
        tvWifiInfo = b2
        batangWifi = b3
        val barisWifi = LinearLayout(this)
        barisWifi.gravity = Gravity.CENTER_VERTICAL
        barisWifi.addView(vbox(b1, b2), LinearLayout.LayoutParams(0, W, 1f))
        barisWifi.addView(b3, LinearLayout.LayoutParams(d(56), d(44)))
        masuk(card(vbox(tv("Sinyal WiFi", 16f, Color.WHITE, true), barisWifi)))

        // pemburu sinyal
        val m = MeterSinyal(this)
        meter = m
        val info = tv(
            if (pemburuOn) "Berburu… jalan pelan-pelan, makin cepat bip makin kuat." else "Tekan Mulai, lalu jalan pelan-pelan. Makin cepat bip, makin kuat sinyalnya.",
            12f, abu
        )
        tvPemburu = info
        val sumber = LinearLayout(this)
        listOf("Seluler" to false, "WiFi" to true).forEach { (t, v) ->
            val b = Gaya.pill(this, t, if (sumberWifi == v) ak else null) {
                sumberWifi = v
                buildUi()
            }
            val lp = LinearLayout.LayoutParams(0, W, 1f)
            lp.setMargins(d(3), d(8), d(3), d(4))
            sumber.addView(b, lp)
        }
        val mulaiBtn = Gaya.pill(this, if (pemburuOn) "Berhenti" else "Mulai berburu sinyal", ak) {
            if (pemburuOn) hentikanPemburu() else mulaiPemburu()
            buildUi()
        }
        val mLp = LinearLayout.LayoutParams(M, d(18))
        mLp.setMargins(0, d(10), 0, d(6))
        val bLp = LinearLayout.LayoutParams(M, W)
        bLp.setMargins(d(3), d(8), d(3), d(2))
        val pemburu = LinearLayout(this)
        pemburu.orientation = LinearLayout.VERTICAL
        pemburu.addView(tv("Pemburu sinyal", 16f, Color.WHITE, true))
        pemburu.addView(sumber)
        pemburu.addView(m, mLp)
        pemburu.addView(info)
        pemburu.addView(mulaiBtn, bLp)
        masuk(card(pemburu))

        // catatan titik sinyal
        val semua = CatatanSinyal.baca(this)
        val catatan = LinearLayout(this)
        catatan.orientation = LinearLayout.VERTICAL
        catatan.addView(tv("Titik sinyal terbaik", 16f, Color.WHITE, true))
        catatan.addView(tv("Catat sinyal di tiap tempat, lalu lihat tempat mana yang paling kuat.", 12f, abu))
        val urut = semua.withIndex().sortedByDescending { it.value.sel ?: -200 }
        val fmt = SimpleDateFormat("d MMM HH:mm", Locale("id", "ID"))
        urut.forEachIndexed { n, iv ->
            val t = iv.value
            val baris = LinearLayout(this)
            baris.gravity = Gravity.CENTER_VERTICAL
            baris.setPadding(0, d(10), 0, 0)
            val judulT = (if (n == 0 && t.sel != null) "★ " else "") + t.nama
            val kol = vbox(
                tv(judulT, 15f, if (n == 0 && t.sel != null) 0xFFFFC107.toInt() else Color.WHITE, true),
                tv("Seluler ${t.sel ?: "—"} dBm · WiFi ${t.wifi ?: "—"} dBm · ${fmt.format(Date(t.waktu))}", 12f, abu)
            )
            baris.addView(kol, LinearLayout.LayoutParams(0, W, 1f))
            baris.addView(Gaya.pill(this, "Hapus", null) {
                CatatanSinyal.hapus(this, iv.index)
                buildUi()
            })
            catatan.addView(baris)
        }
        val tambahLp = LinearLayout.LayoutParams(M, W)
        tambahLp.topMargin = d(14)
        catatan.addView(Gaya.pill(this, "+ Catat titik ini", ak) { catatTitik() }, tambahLp)
        if (semua.isNotEmpty()) {
            val hapusLp = LinearLayout.LayoutParams(M, W)
            hapusLp.topMargin = d(6)
            catatan.addView(Gaya.pill(this, "Hapus semua catatan", null) {
                CatatanSinyal.hapusSemua(this)
                buildUi()
            }, hapusLp)
        }
        masuk(card(catatan))

        mulaiSinyal()
    }

    private fun buildUi() {
        if (resetScroll) {
            scrollSimpan = 0
            resetScroll = false
        } else {
            svRef?.let { scrollSimpan = it.scrollY }
        }
        val ak = aksen()

        val root = FrameLayout(this)
        val bgc = Prefs.int(this, "bg", 0xFF121212.toInt())
        root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(bgc, Color.BLACK))
        val wall = File(filesDir, "wall.jpg")
        if (Prefs.int(this, "wall", 0) == 1 && wall.exists()) {
            val iv = ImageView(this)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.setImageBitmap(BitmapFactory.decodeFile(wall.path))
            root.addView(iv, FrameLayout.LayoutParams(M, M))
            val scrim = View(this)
            scrim.setBackgroundColor(0x66000000)
            root.addView(scrim, FrameLayout.LayoutParams(M, M))
        }

        col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(d(16), d(44), d(16), d(120))
        val sv = ScrollView(this)
        sv.isVerticalScrollBarEnabled = false
        sv.addView(col)
        root.addView(sv, FrameLayout.LayoutParams(M, M))
        svRef = sv

        when (halaman) {
            0 -> halamanVolume()
            1 -> halamanProfil()
            2 -> halamanLetak()
            3 -> halamanTema()
            4 -> halamanSinyal()
            else -> halamanLainnya()
        }

        // bar menu melayang: pindah halaman
        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        nav.gravity = Gravity.CENTER
        val ng = GradientDrawable()
        ng.cornerRadius = d(40).toFloat()
        ng.setColor(0xF2121820.toInt())
        ng.setStroke(d(1), 0x33FFFFFF)
        nav.background = ng
        nav.setPadding(d(5), d(5), d(5), d(5))
        fun tab(t: String, n: Int) {
            val b = Gaya.pill(this, t, if (halaman == n) ak else null) { pilihHalaman(n) }
            b.textSize = 10f
            b.maxLines = 1
            b.setPadding(d(2), d(10), d(2), d(10))
            val lp = LinearLayout.LayoutParams(0, W, 1f)
            lp.setMargins(d(2), 0, d(2), 0)
            nav.addView(b, lp)
        }
        tab("Volume", 0)
        tab("Profil", 1)
        tab("Letak", 2)
        tab("Tema", 3)
        tab("Sinyal", 4)
        tab("Lain", 5)
        val navLp = FrameLayout.LayoutParams(M, W, Gravity.BOTTOM)
        navLp.setMargins(d(12), 0, d(12), d(16))
        root.addView(nav, navLp)

        setContentView(root)
        sv.post { sv.scrollTo(0, scrollSimpan) }
    }

    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        val uri = data?.data
        if (req == 1 && res == RESULT_OK && uri != null) {
            try {
                val bounds = BitmapFactory.Options()
                bounds.inJustDecodeBounds = true
                contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
                var s = 1
                while (bounds.outWidth / s > 1600) s *= 2
                val opt = BitmapFactory.Options()
                opt.inSampleSize = s
                val bmp = contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opt) }
                File(filesDir, "wall.jpg").outputStream().use {
                    bmp!!.compress(Bitmap.CompressFormat.JPEG, 85, it)
                }
                Prefs.setInt(this, "wall", 1)
                buildUi()
            } catch (e: Exception) {
                Toast.makeText(this, "Gagal memuat gambar", Toast.LENGTH_LONG).show()
            }
        }
    }
}
