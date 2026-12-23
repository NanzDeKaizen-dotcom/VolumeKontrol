package volumeku.baru

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.SignalStrength
import android.telephony.TelephonyManager
import android.view.View

class InfoWifi(val rssi: Int, val level: Int, val frekuensi: Int, val kecepatan: Int)

// Membaca kekuatan sinyal seluler dan WiFi
class PemantauSinyal(private val c: Context) {
    var dbmSeluler: Int? = null
    var levelSeluler = 0
    var operatorNama = ""

    private val tm = c.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    private val wm = c.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private var listener: PhoneStateListener? = null

    fun mulai() {
        if (listener != null) return
        val l = object : PhoneStateListener() {
            override fun onSignalStrengthsChanged(signalStrength: SignalStrength?) {
                if (signalStrength == null) return
                levelSeluler = signalStrength.level
                dbmSeluler = hitungDbm(signalStrength)
            }
        }
        try {
            tm.listen(l, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS)
            listener = l
        } catch (e: Exception) {}
        operatorNama = try { tm.networkOperatorName ?: "" } catch (e: Exception) { "" }
    }

    fun berhenti() {
        try { listener?.let { tm.listen(it, PhoneStateListener.LISTEN_NONE) } } catch (e: Exception) {}
        listener = null
    }

    private fun hitungDbm(ss: SignalStrength): Int? {
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ss.cellSignalStrengths.map { it.dbm }.filter { it < 0 && it != Int.MAX_VALUE }.maxOrNull()
            if (v != null) return v
        }
        val asu = ss.gsmSignalStrength
        return if (asu in 0..31) -113 + 2 * asu else null
    }

    fun jenisJaringan(): String {
        return try {
            when (tm.dataNetworkType) {
                20 -> "5G"
                13 -> "4G"
                15, 10, 9, 8, 3 -> "3G"
                2, 1 -> "2G"
                else -> ""
            }
        } catch (e: Exception) { "" }
    }

    fun wifi(): InfoWifi? {
        return try {
            if (!wm.isWifiEnabled) return null
            val i = wm.connectionInfo ?: return null
            if (i.networkId == -1 || i.rssi <= -127) return null
            InfoWifi(i.rssi, WifiManager.calculateSignalLevel(i.rssi, 5), i.frequency, i.linkSpeed)
        } catch (e: Exception) { null }
    }
}

// Batang sinyal 4 tingkat
class BatangSinyal(c: Context) : View(c) {
    var level = 0
    var warna = Color.GREEN
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(cv: Canvas) {
        val n = 4
        val gap = width * 0.08f
        val bw = (width - gap * (n - 1)) / n
        for (i in 0 until n) {
            val h = height * (0.3f + 0.7f * (i + 1) / n)
            val x = i * (bw + gap)
            p.color = if (i < level) warna else 0x33FFFFFF
            cv.drawRoundRect(RectF(x, height - h, x + bw, height.toFloat()), bw / 3f, bw / 3f, p)
        }
    }
}

// Meter datar untuk pemburu sinyal
class MeterSinyal(c: Context) : View(c) {
    var skor = 0f
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(cv: Canvas) {
        val r = height / 2f
        p.color = 0x22FFFFFF
        cv.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), r, r, p)
        val k = skor.coerceIn(0f, 1f)
        if (k > 0f) {
            p.color = Color.HSVToColor(floatArrayOf(120f * k, 0.8f, 0.95f))
            val w = maxOf(width * k, height.toFloat())
            cv.drawRoundRect(RectF(0f, 0f, w, height.toFloat()), r, r, p)
        }
    }
}

// Catatan titik sinyal
class Titik(val nama: String, val sel: Int?, val wifi: Int?, val waktu: Long)

object CatatanSinyal {
    private const val MAKS = 20

    fun baca(c: Context): MutableList<Titik> {
        val s = Prefs.str(c, "titik", "")
        val l = ArrayList<Titik>()
        if (s.isEmpty()) return l
        for (baris in s.split("\n")) {
            val a = baris.split("|")
            if (a.size == 4) {
                l.add(Titik(a[0], a[1].toIntOrNull(), a[2].toIntOrNull(), a[3].toLongOrNull() ?: 0L))
            }
        }
        return l
    }

    private fun simpan(c: Context, l: List<Titik>) {
        Prefs.setStr(c, "titik", l.joinToString("\n") { "${it.nama}|${it.sel ?: "x"}|${it.wifi ?: "x"}|${it.waktu}" })
    }

    fun tambah(c: Context, nama: String, sel: Int?, wifi: Int?) {
        val bersih = nama.replace("|", " ").replace("\n", " ").trim().ifEmpty { "Titik tanpa nama" }.take(24)
        val l = baca(c)
        l.add(Titik(bersih, sel, wifi, System.currentTimeMillis()))
        while (l.size > MAKS) l.removeAt(0)
        simpan(c, l)
    }

    fun hapus(c: Context, i: Int) {
        val l = baca(c)
        if (i in l.indices) {
            l.removeAt(i)
            simpan(c, l)
        }
    }

    fun hapusSemua(c: Context) {
        Prefs.setStr(c, "titik", "")
    }
}
