package volumeku.baru

import android.app.Activity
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
        ProfilVolume.nama.forEachIndexed { i, n ->
            val row = LinearLayout(this)
            row.gravity = android.view.Gravity.CENTER_VERTICAL
            row.addView(tv(n), LinearLayout.LayoutParams(0, W, 1f))
            val pakai = Button(this)
            pakai.text = "Pakai"
            pakai.setOnClickListener { ProfilVolume.terapkan(this, i); buildUi() }
            val simpan = Button(this)
            simpan.text = "Simpan"
            simpan.setOnClickListener {
                ProfilVolume.simpan(this, i)
                Toast.makeText(this, "Profil $n disimpan", Toast.LENGTH_SHORT).show()
            }
            row.addView(pakai)
            row.addView(simpan)
            profilBox.addView(row)
        }
        col.addView(card(profilBox))

        // Jalan otomatis saat HP menyala
        val boot = Switch(this)
        boot.text = "Nyalakan gelembung otomatis saat HP menyala"
        boot.setTextColor(Color.WHITE)
        boot.isChecked = Prefs.int(this, "boot", 1) == 1
        boot.setOnCheckedChangeListener { _, on -> Prefs.setInt(this, "boot", if (on) 1 else 0) }
        col.addView(card(vbox(boot, tv("Di Oppo, izinkan juga 'Mulai otomatis' untuk aplikasi ini di pengaturan HP.", 12f))))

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
