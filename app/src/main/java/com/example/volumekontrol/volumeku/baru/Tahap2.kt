package volumeku.baru

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

// Profil volume sekali ketuk
object ProfilVolume {
    val nama = listOf("Rapat", "Tidur", "Game", "Musik")
    // media%, dering%, alarm%, mode (0 senyap, 1 getar, 2 normal)
    private val awal = listOf("0,0,50,1", "0,0,80,0", "80,100,50,2", "70,100,50,2")

    private fun am(c: Context) = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun baca(c: Context, i: Int): IntArray {
        val l = Prefs.str(c, "prof$i", awal[i]).split(",").map { it.trim().toIntOrNull() ?: 0 }
        return if (l.size == 4) l.toIntArray() else awal[i].split(",").map { it.toInt() }.toIntArray()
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
            Toast.makeText(c, "Profil ${nama[i]} dipakai", Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(c, "Izinkan akses Jangan Ganggu dulu", Toast.LENGTH_LONG).show()
            c.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {}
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
