package tv.omatv

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Selbst-Update: prüft site/app/version.json neben der Senderliste. Ist dort eine höhere
 * versionCode eingetragen, wird die APK geladen, per SHA-256 geprüft und installiert.
 * Android nimmt das Update nur an, wenn es mit demselben Schlüssel signiert ist.
 * Ohne Rückfrage klappt es, wenn die App ihr eigener "Installer" ist (adb install -i tv.omatv).
 */
class Updater(private val context: Context) {

    data class Release(val versionCode: Int, val versionName: String, val apkUrl: String, val sha256: String)

    sealed class Result {
        data object NoUpdate : Result()
        data class Installing(val release: Release) : Result()
        data class Failed(val reason: String) : Result()
    }

    /** Im Hintergrund aufrufen. */
    fun checkAndInstall(listUrl: String): Result {
        val versionUrl = versionUrl(listUrl) ?: return Result.Failed("keine Adresse")
        return try {
            val release = parseRelease(httpText(versionUrl), versionUrl)
            if (!isNewer(release.versionCode, BuildConfig.VERSION_CODE)) return Result.NoUpdate
            // Ohne Freigabe "unbekannte Apps installieren" würde Android Oma einen Dialog zeigen.
            // Der Strong-Stick setzt diese Freigabe bei jedem Neustart zurück. Dann: später nochmal.
            if (!context.packageManager.canRequestPackageInstalls()) {
                Log.i(TAG, "UPDATE ${release.versionName} wartet: keine Installationsfreigabe")
                return Result.Failed("keine Installationsfreigabe")
            }
            Log.i(TAG, "UPDATE found ${release.versionName} (${release.versionCode}), loading ${release.apkUrl}")
            val apk = download(release.apkUrl, File(context.cacheDir, "update.apk"))
            val sum = sha256(apk)
            if (!sum.equals(release.sha256, ignoreCase = true)) {
                apk.delete()
                return Result.Failed("Prüfsumme falsch")
            }
            install(apk)
            Result.Installing(release)
        } catch (e: Exception) {
            Log.w(TAG, "UPDATE failed: $e")
            Result.Failed(e.javaClass.simpleName)
        }
    }

    private fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, id, Intent(context, InstallResultReceiver::class.java), flags)
            Log.i(TAG, "UPDATE installing session=$id")
            session.commit(pending.intentSender)
        }
    }

    private fun httpText(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            useCaches = false
            setRequestProperty("User-Agent", "OmaTV/${BuildConfig.VERSION_NAME} (Android TV)")
        }
        try {
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun download(url: String, target: File): File {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("User-Agent", "OmaTV/${BuildConfig.VERSION_NAME} (Android TV)")
        }
        try {
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            var total = 0L
            conn.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        check(total < MAX_APK_BYTES) { "APK zu groß" }
                        out.write(buf, 0, n)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        return target
    }

    companion object {
        private const val MAX_APK_BYTES = 60L * 1024 * 1024

        /** .../channels.json -> .../app/version.json */
        fun versionUrl(listUrl: String): String? {
            if (!listUrl.startsWith("http")) return null
            return listUrl.substringBeforeLast('/') + "/app/version.json"
        }

        fun isNewer(remote: Int, installed: Int) = remote > installed

        fun parseRelease(json: String, baseUrl: String): Release {
            val o = JSONObject(json)
            val apk = o.getString("apk")
            val apkUrl = if (apk.startsWith("http")) apk else baseUrl.substringBeforeLast('/') + "/" + apk
            return Release(o.getInt("versionCode"), o.optString("versionName"), apkUrl, o.getString("sha256"))
        }

        fun sha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

/** Ergebnis der Installation. Braucht Android doch eine Bestätigung, wird der Dialog geöffnet. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        Log.i(TAG, "UPDATE status=$status msg=$msg")
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { Log.w(TAG, "UPDATE confirm failed: $it") }
        }
    }
}

/** Nach einem Update die App wieder starten. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Log.i(TAG, "UPDATE done, version ${BuildConfig.VERSION_NAME}")
        runCatching {
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
