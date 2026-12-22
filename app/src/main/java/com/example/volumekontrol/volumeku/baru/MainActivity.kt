package volumeku.baru

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.io.File

class MainActivity : Activity() {
    private val W = ViewGroup.LayoutParams.WRAP_CONTENT
    private val M = ViewGroup.LayoutParams.MATCH_PARENT
    private fun d(v: Int) = VolUi.dp(this, v)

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
    }

    private fun tv(t: String, size: Float = 16f): TextView {
        val x = TextView(this)
        x.text = t
        x.textSize = size
        x.setTextColor(Color.WHITE)
        return x
    }

    private fun card(v: View): View {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        val g = GradientDrawable()
        g.cornerRadius = d(16).toFloat()
        g.setColor(0x66000000)
        box.background = g
        box.setPadding(d(12), d(10), d(12), d(10))
        box.addView(v)
        val lp = LinearLayout.LayoutParams(M, W)
        lp.bottomMargin = d(10)
        box.layoutParams = lp
        return box
    }

    private fun vbox(vararg views: View): View {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        views.forEach { l.addView(it) }
        return l
    }

    private fun colorRow(colors: IntArray, key: String, after: () -> Unit): View {
        val sc = HorizontalScrollView(this)
        val row = LinearLayout(this)
        colors.forEach { c ->
            val dot = View(this)
            val g = GradientDrawable()
            g.shape = GradientDrawable.OVAL
            g.setColor(c)
            g.setStroke(d(2), Color.WHITE)
            dot.background = g
            val lp = LinearLayout.LayoutParams(d(38), d(38))
            lp.setMargins(d(5), d(6), d(5), d(6))
            dot.setOnClickListener { Prefs.setInt(this, key, c); after() }
            row.addView(dot, lp)
        }
        sc.addView(row)
        return sc
    }

    private fun isOn() = Prefs.int(this, "bubble_on", 0) == 1

    private fun startBubble() {
        val i = Intent(this, BubbleService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
    }

    private fun restartBubble() {
        if (isOn() && Settings.canDrawOverlays(this)) startBubble()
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

    private fun buildUi() {
        val root = FrameLayout(this)
        root.setBackgroundColor(Prefs.int(this, "bg", 0xFF121212.toInt()))
        val wall = File(filesDir, "wall.jpg")
        if (Prefs.int(this, "wall", 0) == 1 && wall.exists()) {
            val iv = ImageView(this)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.setImageBitmap(BitmapFactory.decodeFile(wall.path))
            root.addView(iv, FrameLayout.LayoutParams(M, M))
        }
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(d(16), d(40), d(16), d(24))
        val sv = ScrollView(this)
        sv.addView(col)
        root.addView(sv, FrameLayout.LayoutParams(M, M))

        col.addView(tv("Volumeku", 28f))
        col.addView(tv(" ", 8f))

        val onBtn = Button(this)
        onBtn.text = if (isOn()) "Matikan Gelembung" else "Nyalakan Gelembung"
        onBtn.setOnClickListener { toggleBubble() }
        col.addView(card(onBtn))

        Prefs.order(this).forEach { col.addView(card(VolUi.block(this, it, Color.WHITE))) }
        Ekstra.slider(this, Color.WHITE).forEach { col.addView(card(it)) }

        // Warna & ukuran gelembung
        val sizeLabel = tv("Ukuran gelembung: ${Prefs.int(this, "size", 56)}")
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
        col.addView(card(vbox(
            tv("Warna gelembung"),
            colorRow(bubbleColors, "bubble") { restartBubble() },
            sizeLabel, sizeBar
        )))

        // Latar
        val pick = Button(this)
        pick.text = "Pilih Wallpaper dari Galeri"
        pick.setOnClickListener {
            val i = Intent(Intent.ACTION_GET_CONTENT)
            i.type = "image/*"
            startActivityForResult(i, 1)
        }
        val del = Button(this)
        del.text = "Hapus Wallpaper"
        del.setOnClickListener { Prefs.setInt(this, "wall", 0); buildUi() }
        col.addView(card(vbox(
            tv("Warna latar"),
            colorRow(bgColors, "bg") { Prefs.setInt(this, "wall", 0); buildUi() },
            pick, del
        )))

        // Susunan
        val order = Prefs.order(this)
        val sus = LinearLayout(this)
        sus.orientation = LinearLayout.VERTICAL
        sus.addView(tv("Atur susunan tombol"))
        order.forEach { id ->
            val row = LinearLayout(this)
            row.gravity = android.view.Gravity.CENTER_VERTICAL
            val name = tv(names[id] ?: id)
            row.addView(name, LinearLayout.LayoutParams(0, W, 1f))
            val up = Button(this); up.text = "▲"; up.setOnClickListener { move(id, -1) }
            val dn = Button(this); dn.text = "▼"; dn.setOnClickListener { move(id, 1) }
            row.addView(up); row.addView(dn)
            sus.addView(row)
        }
        col.addView(card(sus))

        // Tampilan gelembung lanjutan
        val alphaLabel = tv("Kejelasan saat diam: ${Prefs.int(this, "alpha", 60)}% (100% = tidak memudar)")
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
        val bentuk = LinearLayout(this)
        listOf("Bulat" to 0, "Kotak" to 1).forEach { (t, n) ->
            val b = Button(this)
            b.text = t
            b.setOnClickListener { Prefs.setInt(this, "shape", n); restartBubble() }
            bentuk.addView(b, LinearLayout.LayoutParams(0, W, 1f))
        }
        val snap = Switch(this)
        snap.text = "Menempel ke tepi layar saat diam"
        snap.setTextColor(Color.WHITE)
        snap.isChecked = Prefs.int(this, "snap", 1) == 1
        snap.setOnCheckedChangeListener { _, on -> Prefs.setInt(this, "snap", if (on) 1 else 0) }
        col.addView(card(vbox(
            tv("Bentuk & tampilan gelembung"),
            bentuk, alphaLabel, alphaBar, snap
        )))

        // Profil volume
        val profilBox = LinearLayout(this)
        profilBox.orientation = LinearLayout.VERTICAL
        profilBox.addView(tv("Profil volume (sekali ketuk)"))
        profilBox.addView(tv("Atur volume dulu sesuai mau, lalu tekan Simpan di profil itu.", 12f))
        val jml = ProfilVolume.jumlah(this)
        for (i in 0 until jml) {
            val n = ProfilVolume.nama(this, i)
            profilBox.addView(tv(n, 15f))
            val row = LinearLayout(this)
            fun tbl(t: String, aksi: () -> Unit) {
                val b = Button(this)
                b.text = t
                b.textSize = 11f
                b.setOnClickListener { aksi() }
                row.addView(b, LinearLayout.LayoutParams(0, W, 1f))
            }
            tbl("Pakai") { ProfilVolume.terapkan(this, i); buildUi() }
            tbl("Simpan") {
                ProfilVolume.simpan(this, i)
                Toast.makeText(this, "Profil $n disimpan", Toast.LENGTH_SHORT).show()
            }
            tbl("Nama") { ubahNama(i) }
            tbl("Hapus") { ProfilVolume.hapus(this, i); restartBubble(); buildUi() }
            profilBox.addView(row)
        }
        val tambah = Button(this)
        tambah.text = "+ Tambah profil dari volume sekarang"
        tambah.setOnClickListener {
            if (!ProfilVolume.tambah(this)) {
                Toast.makeText(this, "Maksimal ${ProfilVolume.MAKS} profil", Toast.LENGTH_SHORT).show()
            }
            restartBubble()
            buildUi()
        }
        profilBox.addView(tambah)
        col.addView(card(profilBox))

        // Jalan otomatis saat HP menyala
        val boot = Switch(this)
        boot.text = "Nyalakan gelembung otomatis saat HP menyala"
        boot.setTextColor(Color.WHITE)
        boot.isChecked = Prefs.int(this, "boot", 1) == 1
        boot.setOnCheckedChangeListener { _, on -> Prefs.setInt(this, "boot", if (on) 1 else 0) }
        col.addView(card(vbox(boot, tv("Di Oppo, izinkan juga 'Mulai otomatis' untuk aplikasi ini di pengaturan HP.", 12f))))

        // Profil otomatis saat headset / Bluetooth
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
        col.addView(card(vbox(
            tv("Profil otomatis (saat gelembung aktif)"),
            tv("Saat headset atau Bluetooth tersambung:", 13f),
            spinner("auto_on"),
            tv("Saat headset atau Bluetooth dicabut:", 13f),
            spinner("auto_off")
        )))

        // Slider tambahan di panel
        fun saklar(teks: String, key: String): Switch {
            val s = Switch(this)
            s.text = teks
            s.setTextColor(Color.WHITE)
            s.isChecked = Prefs.int(this, key, 0) == 1
            s.setOnCheckedChangeListener { _, on -> Prefs.setInt(this, key, if (on) 1 else 0) }
            return s
        }
        col.addView(card(vbox(
            tv("Slider tambahan"),
            tv("Muncul di layar ini dan di panel gelembung.", 12f),
            saklar("Volume Panggilan", "show_call"),
            saklar("Volume Notifikasi", "show_notif")
        )))

        // Warna & tema panel
        val temaPanel = LinearLayout(this)
        listOf("Gelap" to 0, "Terang" to 1).forEach { (t, n) ->
            val b = Button(this)
            b.text = t
            b.setOnClickListener {
                Prefs.setInt(this, "panel_light", n)
                Toast.makeText(this, "Panel $t tersimpan", Toast.LENGTH_SHORT).show()
            }
            temaPanel.addView(b, LinearLayout.LayoutParams(0, W, 1f))
        }
        val ikuti = Button(this)
        ikuti.text = "Ikuti warna gelembung"
        ikuti.setOnClickListener {
            Prefs.setInt(this, "panel_color", 0)
            Toast.makeText(this, "Panel ikut warna gelembung", Toast.LENGTH_SHORT).show()
        }
        col.addView(card(vbox(
            tv("Warna & tema panel"),
            colorRow(bubbleColors, "panel_color") {
                Toast.makeText(this, "Warna panel tersimpan", Toast.LENGTH_SHORT).show()
            },
            ikuti,
            temaPanel
        )))

        // Bass & equalizer (eksperimen)
        val efekSw = Switch(this)
        efekSw.text = "Aktifkan bass & equalizer"
        efekSw.setTextColor(Color.WHITE)
        efekSw.isChecked = Prefs.int(this, "efek_on", 0) == 1
        efekSw.setOnCheckedChangeListener { _, on ->
            Prefs.setInt(this, "efek_on", if (on) 1 else 0)
            restartBubble()
        }
        val bassLabel = tv("Bass: ${Prefs.int(this, "bass", 0) / 10}%")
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
        col.addView(card(vbox(
            tv("Bass & equalizer (eksperimen)"),
            tv("Hasilnya tergantung HP, bisa saja tidak terasa. Hanya aktif saat gelembung menyala.", 12f),
            efekSw, bassLabel, bassBar, spPreset
        )))

        // Ikon
        val ik = LinearLayout(this)
        listOf("Biru" to "IconBiru", "Merah" to "IconMerah", "Hijau" to "IconHijau").forEach { (t, n) ->
            val b = Button(this)
            b.text = t
            b.setOnClickListener { setIcon(n) }
            ik.addView(b, LinearLayout.LayoutParams(0, W, 1f))
        }
        col.addView(card(vbox(tv("Warna ikon aplikasi"), ik)))

        setContentView(root)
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
                    bmp!!.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it)
                }
                Prefs.setInt(this, "wall", 1)
                buildUi()
            } catch (e: Exception) {
                Toast.makeText(this, "Gagal memuat gambar", Toast.LENGTH_LONG).show()
            }
        }
    }
}
