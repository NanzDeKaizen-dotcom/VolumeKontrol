package volumeku.baru

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.View
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.widget.Button
import android.widget.Toast

// Profil volume sekali ketuk (bisa ganti nama, tambah, hapus)
object ProfilVolume {
    const val MAKS = 8
    private val namaAwal = listOf("Rapat", "Tidur", "Game", "Musik")
    // media%, dering%, alarm%, mode (0 senyap, 1 getar, 2 normal)
    private val awal = listOf("0,0,50,1", "0,0,80,0", "80,100,50,2", "70,100,50,2")

    private fun am(c: Context) = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun jumlah(c: Context) = Prefs.int(c, "prof_n", 4).coerceIn(1, MAKS)

    fun nama(c: Context, i: Int) = Prefs.str(c, "pn$i", namaAwal.getOrElse(i) { "Profil ${i + 1}" })

    fun ubahNama(c: Context, i: Int, n: String) {
        if (n.isNotBlank()) Prefs.setStr(c, "pn$i", n.trim().take(12))
    }

    private fun nilai(c: Context, i: Int) = Prefs.str(c, "prof$i", awal.getOrElse(i) { "50,50,50,2" })

    private fun baca(c: Context, i: Int): IntArray {
        val l = nilai(c, i).split(",").map { it.trim().toIntOrNull() ?: 0 }
        return if (l.size == 4) l.toIntArray() else intArrayOf(50, 50, 50, 2)
    }

    private fun persen(a: AudioManager, s: Int) =
        a.getStreamVolume(s) * 100 / maxOf(1, a.getStreamMaxVolume(s))

    fun simpan(c: Context, i: Int) {
        val a = am(c)
        val mode = when (a.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> 0
            AudioManager.RINGER_MODE_VIBRATE -> 1
            else -> 2
        }
        Prefs.setStr(
            c, "prof$i",
            "${persen(a, AudioManager.STREAM_MUSIC)},${persen(a, AudioManager.STREAM_RING)},${persen(a, AudioManager.STREAM_ALARM)},$mode"
        )
    }

    fun tambah(c: Context): Boolean {
        val n = jumlah(c)
        if (n >= MAKS) return false
        Prefs.setStr(c, "pn$n", "Profil ${n + 1}")
        Prefs.setInt(c, "prof_n", n + 1)
        simpan(c, n)
        return true
    }

    fun hapus(c: Context, i: Int) {
        val n = jumlah(c)
        if (n <= 1) return
        for (j in i until n - 1) {
            Prefs.setStr(c, "pn$j", nama(c, j + 1))
            Prefs.setStr(c, "prof$j", nilai(c, j + 1))
        }
        Prefs.setInt(c, "prof_n", n - 1)
        listOf("auto_on", "auto_off").forEach { k ->
            val v = Prefs.int(c, k, -1)
            if (v == i) Prefs.setInt(c, k, -1) else if (v > i) Prefs.setInt(c, k, v - 1)
        }
    }

    private fun setVol(a: AudioManager, s: Int, pct: Int) {
        val target = (pct * a.getStreamMaxVolume(s) + 50) / 100
        try {
            a.setStreamVolume(s, target, 0)
            var coba = 0
            while (a.getStreamVolume(s) != target && coba < 20) {
                val arah = if (target > a.getStreamVolume(s)) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
                a.adjustStreamVolume(s, arah, 0)
                coba++
            }
        } catch (e: Exception) {}
    }

    fun terapkan(c: Context, i: Int) {
        val p = baca(c, i)
        val a = am(c)
        try {
            if (p[3] == 2) a.ringerMode = AudioManager.RINGER_MODE_NORMAL
            setVol(a, AudioManager.STREAM_MUSIC, p[0])
            setVol(a, AudioManager.STREAM_ALARM, p[2])
            if (p[3] == 2) setVol(a, AudioManager.STREAM_RING, p[1])
            else a.ringerMode = if (p[3] == 0) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_VIBRATE
            Toast.makeText(c, "Profil ${nama(c, i)} dipakai", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(c, "Izinkan akses Jangan Ganggu dulu", Toast.LENGTH_LONG).show()
            c.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {}
    }
}

// Slider tambahan (panggilan, notifikasi) yang bisa dihidupkan di pengaturan
object Ekstra {
    fun slider(c: Context, tc: Int): List<View> {
        val l = ArrayList<View>()
        if (Prefs.int(c, "show_call", 0) == 1)
            l.add(VolUi.slider(c, "Volume Panggilan", AudioManager.STREAM_VOICE_CALL, tc))
        if (Prefs.int(c, "show_notif", 0) == 1)
            l.add(VolUi.slider(c, "Volume Notifikasi", AudioManager.STREAM_NOTIFICATION, tc))
        return l
    }
}

// Bass & equalizer (eksperimen, hasil tergantung HP)
object Efek {
    private var bass: BassBoost? = null
    private var eq: Equalizer? = null

    fun hentikan() {
        try { bass?.release() } catch (e: Exception) {}
        try { eq?.release() } catch (e: Exception) {}
        bass = null
        eq = null
    }

    fun terapkan(c: Context) {
        hentikan()
        if (Prefs.int(c, "efek_on", 0) != 1) return
        try {
            val b = BassBoost(0, 0)
            b.setStrength(Prefs.int(c, "bass", 0).coerceIn(0, 1000).toShort())
            b.setEnabled(true)
            bass = b
        } catch (e: Exception) {}
        try {
            val q = Equalizer(0, 0)
            val n = q.numberOfPresets.toInt()
            Prefs.setStr(c, "eq_names", (0 until n).joinToString("|") { q.getPresetName(it.toShort()) })
            val p = Prefs.int(c, "eq_preset", -1)
            if (p in 0 until n) q.usePreset(p.toShort())
            q.setEnabled(true)
            eq = q
        } catch (e: Exception) {}
    }

    fun namaPreset(c: Context): List<String> {
        try {
            val q = Equalizer(0, 0)
            val n = q.numberOfPresets.toInt()
            val l = (0 until n).map { q.getPresetName(it.toShort()) }
            q.release()
            Prefs.setStr(c, "eq_names", l.joinToString("|"))
            return l
        } catch (e: Exception) {}
        val s = Prefs.str(c, "eq_names", "")
        return if (s.isEmpty()) emptyList() else s.split("|")
    }
}

// Gelembung menyala sendiri setelah HP dihidupkan
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED) return
        if (Prefs.int(c, "bubble_on", 0) == 1 && Prefs.int(c, "boot", 1) == 1 && Settings.canDrawOverlays(c)) {
            val s = Intent(c, BubbleService::class.java)
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s) else c.startService(s)
        }
    }
}

// Tombol nyala/mati gelembung di Pengaturan Cepat
class BubbleTile : TileService() {
    private fun segarkan() {
        val t = qsTile ?: return
        t.state = if (Prefs.int(this, "bubble_on", 0) == 1) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.updateTile()
    }

    override fun onStartListening() {
        segarkan()
    }

    override fun onClick() {
        if (Prefs.int(this, "bubble_on", 0) == 1) {
            stopService(Intent(this, BubbleService::class.java))
            Prefs.setInt(this, "bubble_on", 0)
        } else {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Buka aplikasi Volumeku dulu untuk memberi izin gelembung", Toast.LENGTH_LONG).show()
                return
            }
            Prefs.setInt(this, "bubble_on", 1)
            val i = Intent(this, BubbleService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        }
        segarkan()
    }
}

// Gaya tombol: kaca gelap membulat (pil), atau berwarna penuh
object Gaya {
    private fun gelap(c: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(c, hsv)
        hsv[2] = hsv[2] * 0.75f
        return Color.HSVToColor(hsv)
    }

    private fun bentuk(c: Context, warna: Int, garis: Int): GradientDrawable {
        val g = GradientDrawable()
        g.cornerRadius = VolUi.dp(c, 30).toFloat()
        g.setColor(warna)
        if (garis != 0) g.setStroke(VolUi.dp(c, 1), garis)
        return g
    }

    fun pill(c: Context, teks: String, solid: Int? = null, aksi: () -> Unit): Button {
        val b = Button(c)
        b.text = teks
        b.isAllCaps = false
        b.setTextColor(Color.WHITE)
        b.textSize = 13f
        b.typeface = Typeface.DEFAULT_BOLD
        b.stateListAnimator = null
        b.minHeight = 0
        b.minimumHeight = 0
        b.minWidth = 0
        b.minimumWidth = 0
        b.setPadding(VolUi.dp(c, 12), VolUi.dp(c, 10), VolUi.dp(c, 12), VolUi.dp(c, 10))
        val normal = if (solid != null) bentuk(c, solid, 0) else bentuk(c, 0x55000000, 0x33FFFFFF)
        val tekan = if (solid != null) bentuk(c, gelap(solid), 0) else bentuk(c, 0x99000000.toInt(), 0x55FFFFFF)
        val sl = StateListDrawable()
        sl.addState(intArrayOf(android.R.attr.state_pressed), tekan)
        sl.addState(intArrayOf(), normal)
        b.background = sl
        b.setOnClickListener { aksi() }
        return b
    }
}
