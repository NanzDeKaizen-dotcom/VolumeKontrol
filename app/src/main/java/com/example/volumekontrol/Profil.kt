package com.example.volumekontrol

import android.content.Context
import android.media.AudioManager

class ProfilVolume(
    val nama: String,
    val media: Int,
    val dering: Int,
    val alarm: Int,
    val mode: Int
)

object Profil {
    val bawaan = listOf(
        ProfilVolume("Hening", 20, 20, 40, AudioManager.RINGER_MODE_NORMAL),
        ProfilVolume("Rapat", 0, 0, 50, AudioManager.RINGER_MODE_VIBRATE),
        ProfilVolume("Normal", 60, 60, 70, AudioManager.RINGER_MODE_NORMAL),
        ProfilVolume("Keras", 100, 100, 100, AudioManager.RINGER_MODE_NORMAL)
    )

    private fun prefs(c: Context) = c.getSharedPreferences("profil", Context.MODE_PRIVATE)

    fun kustom(c: Context): List<ProfilVolume> {
        val s = prefs(c).getString("daftar", "") ?: ""
        val hasil = mutableListOf<ProfilVolume>()
        for (baris in s.split("\n")) {
            val p = baris.split("|")
            if (p.size == 5) {
                val m = p[1].toIntOrNull()
                val d = p[2].toIntOrNull()
                val a = p[3].toIntOrNull()
                val md = p[4].toIntOrNull()
                if (m != null && d != null && a != null && md != null) {
                    hasil.add(ProfilVolume(p[0], m, d, a, md))
                }
            }
        }
        return hasil
    }

    fun semua(c: Context): List<ProfilVolume> = bawaan + kustom(c)

    private fun simpanDaftar(c: Context, daftar: List<ProfilVolume>) {
        val teks = daftar.joinToString("\n") {
            it.nama + "|" + it.media + "|" + it.dering + "|" + it.alarm + "|" + it.mode
        }
        prefs(c).edit().putString("daftar", teks).apply()
    }

    fun simpanSaatIni(c: Context, nama: String) {
        val bersih = nama.replace("|", " ").replace("\n", " ").trim()
        if (bersih.isEmpty()) return
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        fun persen(stream: Int): Int {
            val max = am.getStreamMaxVolume(stream)
            return if (max == 0) 0 else am.getStreamVolume(stream) * 100 / max
        }
        val baru = ProfilVolume(
            bersih,
            persen(AudioManager.STREAM_MUSIC),
            persen(AudioManager.STREAM_RING),
            persen(AudioManager.STREAM_ALARM),
            am.ringerMode
        )
        simpanDaftar(c, kustom(c).filter { it.nama != bersih } + baru)
    }

    fun hapus(c: Context, nama: String) {
        simpanDaftar(c, kustom(c).filter { it.nama != nama })
    }

    fun terapkan(c: Context, p: ProfilVolume) {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        fun atur(stream: Int, persen: Int) {
            val max = am.getStreamMaxVolume(stream)
            am.setStreamVolume(stream, (max * persen + 50) / 100, 0)
        }
        atur(AudioManager.STREAM_MUSIC, p.media)
        atur(AudioManager.STREAM_RING, p.dering)
        atur(AudioManager.STREAM_ALARM, p.alarm)
        am.ringerMode = p.mode
    }
}
