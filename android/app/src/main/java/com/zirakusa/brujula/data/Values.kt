package com.zirakusa.brujula.data

import android.content.Context
import androidx.core.content.edit

/** Small texts kept by key: what waits for the person's answer to Arka. */
interface KeyValues { fun get(key: String): String?; fun put(key: String, value: String?) }

/** In memory, for tests and previews. */
class MapValues : KeyValues {
    private val map = HashMap<String, String>()
    override fun get(key: String) = map[key]
    override fun put(key: String, value: String?) { if (value == null) map -= key else map[key] = value }
}

/** In the app's private storage, out of backups. */
class SharedValues(context: Context) : KeyValues {
    private val prefs = context.applicationContext.getSharedPreferences("arka", Context.MODE_PRIVATE)
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String?) = prefs.edit(commit = true) { if (value == null) remove(key) else putString(key, value) }
}

/**
 * Where the phone is (and where the saved places are) leaves for Arka only for [WINDOW] after the person says yes in
 * Brújula. Turning the clock back never makes it longer.
 */
class LocationPass(private val kv: KeyValues, private val now: () -> Long = System::currentTimeMillis) {
    val open: Boolean get() {
        val at = kv.get(KEY)?.toLongOrNull() ?: return false
        return (now() - at in 0 until WINDOW).also { if (!it) close() }
    }
    fun give() = kv.put(KEY, now().toString())
    fun close() = kv.put(KEY, null)

    companion object {
        const val MINUTES = 10
        const val WINDOW = MINUTES * 60_000L
        private const val KEY = "location_pass"
    }
}
