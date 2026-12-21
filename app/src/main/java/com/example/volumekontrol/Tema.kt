package com.example.volumekontrol

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import java.io.File

object Tema {
    val warnaGelembung = listOf(
        "Biru" to "#1976D2",
        "Merah" to "#D32F2F",
        "Hijau" to "#388E3C",
        "Ungu" to "#7B1FA2",
        "Oranye" to "#F57C00",
        "Hitam" to "#212121"
    )
    val warnaLatar = listOf(
        "Putih" to "#FFFFFF",
        "Abu-abu" to "#ECEFF1",
        "Biru muda" to "#E3F2FD",
        "Hijau muda" to "#E8F5E9",
        "Gelap" to "#263238",
        "Hitam" to "#000000"
    )
    val paket = listOf(
        Triple("Laut", "#1976D2", "#E3F2FD"),
        Triple("Hutan", "#388E3C", "#E8F5E9"),
        Triple("Senja", "#F57C00", "#ECEFF1"),
        Triple("Malam", "#7B1FA2", "#263238"),
        Triple("Gelap", "#212121", "#000000")
    )

    private fun prefs(c: Context) = c.getSharedPreferences("tema", Context.MODE_PRIVATE)

    fun gelembung(c: Context): Int =
        Color.parseColor(prefs(c).getString("gelembung", "#1976D2"))

    fun latar(c: Context): Int =
        Color.parseColor(prefs(c).getString("latar", "#FFFFFF"))

    fun simpanGelembung(c: Context, hex: String) {
        prefs(c).edit().putString("gelembung", hex).apply()
    }

    fun simpanLatar(c: Context, hex: String) {
        prefs(c).edit().putString("latar", hex).apply()
    }

    fun simpanPaket(c: Context, gelembungHex: String, latarHex: String) {
        prefs(c).edit()
            .putString("gelembung", gelembungHex)
            .putString("latar", latarHex)
            .apply()
    }

    fun teks(bg: Int): Int {
        val lum = 0.299 * Color.red(bg) + 0.587 * Color.green(bg) + 0.114 * Color.blue(bg)
        return if (lum < 140) Color.WHITE else Color.BLACK
    }

    private fun fileWallpaper(c: Context) = File(c.filesDir, "wallpaper.jpg")

    fun wallpaper(c: Context): Bitmap? {
        val f = fileWallpaper(c)
        return if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    }

    fun simpanWallpaper(c: Context, uri: Uri): Boolean {
        return try {
            val batas = BitmapFactory.Options()
            batas.inJustDecodeBounds = true
            c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, batas) }
            var sample = 1
            while (batas.outWidth / sample > 1600 || batas.outHeight / sample > 1600) sample *= 2
            val opsi = BitmapFactory.Options()
            opsi.inSampleSize = sample
            val bmp = c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opsi) }
            if (bmp == null) {
                false
            } else {
                fileWallpaper(c).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    fun hapusWallpaper(c: Context) {
        fileWallpaper(c).delete()
    }
}
