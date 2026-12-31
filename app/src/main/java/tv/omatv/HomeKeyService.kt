package tv.omatv

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Home-Taste für Oma:
 * - 1x Home: Oma TV
 * - 3x Home schnell hintereinander: Google-TV-Startbildschirm (Helfer-Modus, dort ist Home normal)
 * - im Helfer-Modus 3x Home: zurück zu Oma TV; der Helfer-Modus endet auch beim Ausschalten
 * Taucht der Google-Startbildschirm sonst auf (Einschalten, Aufwachen), kommt Oma TV nach vorn.
 * Wird per adb als Bedienungshilfe eingeschaltet (tools/stick.sh home-on).
 */
class HomeKeyService : AccessibilityService() {
    private val presses = HomePresses(WINDOW_MS, COUNT)
    private var lastHomeKey = 0L
    private val main = Handler(Looper.getMainLooper())

    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (helperMode) Log.i(TAG, "HOME helper mode off (screen off)")
            helperMode = false
            presses.clear()
        }
    }

    override fun onServiceConnected() {
        Log.i(TAG, "HOME service connected")
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        if (!helperMode) openOmaTv() // z. B. nach dem Einschalten
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOff) }
        super.onDestroy()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_HOME) return false
        lastHomeKey = SystemClock.uptimeMillis()
        // Normal: Home selbst behandeln (abfangen). Helfer-Modus: das System macht Home wie üblich.
        val consume = !helperMode
        if (event.action == KeyEvent.ACTION_UP) onHome(viaKey = true)
        return consume
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (event.packageName?.toString() != GTV_LAUNCHER) return
        // Die Home-Taste selbst ist eine Systemtaste und kommt hier oft nicht an. Dann zählt das
        // Auftauchen des Google-Startbildschirms als Home-Druck.
        val now = SystemClock.uptimeMillis()
        val fromUnseenKey = now - lastHomeKey > 1_000
        if (helperMode) {
            if (fromUnseenKey && presses.add(now)) {
                helperMode = false
                Log.i(TAG, "HOME 3x -> helper mode off (key=false)")
                main.postDelayed({ openOmaTv() }, 500)
            }
            return
        }
        if (fromUnseenKey) onHome(viaKey = false) else openOmaTv()
    }

    private fun onHome(viaKey: Boolean) {
        if (presses.add(SystemClock.uptimeMillis())) {
            helperMode = !helperMode
            Log.i(TAG, "HOME 3x -> helper mode ${if (helperMode) "on" else "off"} (key=$viaKey)")
            // Beim Verlassen kurz warten, bis das System seinen eigenen Home-Druck verarbeitet hat
            if (helperMode) openGoogleHome() else main.postDelayed({ openOmaTv() }, 500)
        } else if (!helperMode) {
            openOmaTv()
        }
    }

    private fun openOmaTv() {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            )
        }.onFailure { Log.w(TAG, "HOME open Oma TV failed: $it") }
    }

    private fun openGoogleHome() {
        runCatching {
            startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(GTV_LAUNCHER)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { Log.w(TAG, "HOME open Google home failed: $it") }
    }

    override fun onInterrupt() = Unit

    companion object {
        const val GTV_LAUNCHER = "com.google.android.apps.tv.launcherx"
        const val WINDOW_MS = 3_000L
        const val COUNT = 3

        /** Helfer-Modus: Google-Startbildschirm erlaubt. */
        @Volatile
        var helperMode = false
    }
}

/** Zählt Home-Drücke: true, wenn innerhalb von windowMs count Drücke zusammenkommen. */
class HomePresses(private val windowMs: Long, private val count: Int) {
    private val times = ArrayDeque<Long>()

    fun add(now: Long): Boolean {
        times.addLast(now)
        while (times.isNotEmpty() && now - times.first() > windowMs) times.removeFirst()
        if (times.size >= count) {
            times.clear()
            return true
        }
        return false
    }

    fun clear() = times.clear()
}
