package volumeku.baru

import android.content.Context

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("volumeku", Context.MODE_PRIVATE)
    fun int(c: Context, k: String, d: Int) = sp(c).getInt(k, d)
    fun setInt(c: Context, k: String, v: Int) = sp(c).edit().putInt(k, v).apply()
    fun str(c: Context, k: String, d: String) = sp(c).getString(k, d) ?: d
    fun setStr(c: Context, k: String, v: String) = sp(c).edit().putString(k, v).apply()

    fun order(c: Context): MutableList<String> {
        val l = str(c, "order", "media,ring,alarm,mode").split(",").toMutableList()
        listOf("media", "ring", "alarm", "mode").forEach { if (it !in l) l.add(it) }
        return l
    }
}
