package tv.omatv

import android.content.Context
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Senderliste: gespeicherte Kopie > eingebaute Liste; Aktualisierung von GitHub. */
class ChannelRepository(private val context: Context, private val prefs: Prefs) {
    private val cacheFile = File(context.filesDir, "channels.json")

    enum class Source { CACHE, BUILTIN }
    var source: Source = Source.BUILTIN
        private set

    fun load(): ChannelList {
        runCatching { ChannelList.parse(cacheFile.readText()) }
            .onSuccess { source = Source.CACHE; return it }
        source = Source.BUILTIN
        return ChannelList.parse(context.assets.open("channels.json").bufferedReader().use { it.readText() })
    }

    val listUrl: String get() = prefs.listUrl ?: BuildConfig.LIST_URL

    sealed class Refresh {
        data class Updated(val list: ChannelList) : Refresh()
        data object Unchanged : Refresh()
        data class Failed(val reason: String) : Refresh()
    }

    /** Im Hintergrund aufrufen. */
    fun refresh(): Refresh {
        val url = listUrl
        if (url.isBlank()) return Refresh.Failed("keine Listen-Adresse")
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "OmaTV/${BuildConfig.VERSION_NAME} (Android TV)")
                if (source == Source.CACHE) prefs.etag?.let { setRequestProperty("If-None-Match", it) }
            }
            try {
                when (conn.responseCode) {
                    HttpURLConnection.HTTP_NOT_MODIFIED -> Refresh.Unchanged
                    HttpURLConnection.HTTP_OK -> {
                        val text = conn.inputStream.bufferedReader().use { it.readText() }
                        val list = ChannelList.parse(text) // wirft bei Unsinn -> alte Liste bleibt
                        val tmp = File(cacheFile.path + ".tmp")
                        tmp.writeText(text)
                        if (!tmp.renameTo(cacheFile)) {
                            cacheFile.delete()
                            tmp.renameTo(cacheFile)
                        }
                        prefs.etag = conn.getHeaderField("ETag")
                        source = Source.CACHE
                        Refresh.Updated(list)
                    }
                    else -> Refresh.Failed("HTTP ${conn.responseCode}")
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "LIST refresh failed: $e")
            Refresh.Failed(e.javaClass.simpleName)
        }
    }

    fun forgetEtag() {
        prefs.etag = null
    }
}
