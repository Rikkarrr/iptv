package tv.omatv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/** Kleiner Logo-Lader: Datei-Zwischenspeicher, verkleinertes Dekodieren, wenig RAM. */
class LogoLoader(context: Context) {
    private val dir = File(context.cacheDir, "logos").apply { mkdirs() }
    private val memory = object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val failed = HashSet<String>()
    private val pool = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    fun load(url: String?, view: ImageView, maxWidthPx: Int, maxHeightPx: Int) {
        view.tag = url
        view.setImageDrawable(null)
        if (url == null || url in failed) return
        memory.get(url)?.let { view.setImageBitmap(it); return }
        pool.execute {
            val bmp = runCatching { decode(fetch(url), maxWidthPx, maxHeightPx) }.getOrNull()
            main.post {
                if (bmp == null) failed.add(url) else memory.put(url, bmp)
                if (view.tag == url && bmp != null) view.setImageBitmap(bmp)
            }
        }
    }

    private fun fetch(url: String): File {
        val file = File(dir, sha1(url))
        if (file.length() > 0) return file
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "OmaTV/${BuildConfig.VERSION_NAME} (Android TV; logo cache)")
        }
        try {
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            val tmp = File(dir, file.name + ".tmp")
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(file)
        } finally {
            conn.disconnect()
        }
        return file
    }

    private fun decode(file: File, maxW: Int, maxH: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) {
            file.delete()
            return null
        }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxW || bounds.outHeight / (sample * 2) >= maxH) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
