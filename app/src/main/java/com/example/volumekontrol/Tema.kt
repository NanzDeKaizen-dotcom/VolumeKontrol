package com.example.volumekontrol

import android.content.Context
import android.graphics.Color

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

    fun teks(bg: Int): Int {
        val lum = 0.299 * Color.red(bg) + 0.587 * Color.green(bg) + 0.114 * Color.blue(bg)
        return if (lum < 140) Color.WHITE else Color.BLACK
    }
}
