package tv.omatv

import android.content.Context

const val TAG = "OmaTV"

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("omatv", Context.MODE_PRIVATE)

    var lastChannel: String?
        get() = sp.getString("last_channel", null)
        set(v) = sp.edit().putString("last_channel", v).apply()
    var lastGroup: String?
        get() = sp.getString("last_group", null)
        set(v) = sp.edit().putString("last_group", v).apply()
    var lang: String
        get() = sp.getString("lang", "de") ?: "de"
        set(v) = sp.edit().putString("lang", v).apply()
    /** Nur gesetzt, wenn die eingebaute Adresse per adb überschrieben wurde. */
    var listUrl: String?
        get() = sp.getString("list_url", null)
        set(v) = sp.edit().putString("list_url", v).apply()
    var etag: String?
        get() = sp.getString("etag", null)
        set(v) = sp.edit().putString("etag", v).apply()
}
