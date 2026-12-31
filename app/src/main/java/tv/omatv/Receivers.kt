package tv.omatv

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.ConcurrentLinkedQueue

/** Nach dem Einschalten des Sticks die App starten (Ersatz, falls der Startbildschirm zurückgedreht wurde). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Log.i(TAG, "BOOT start activity")
        runCatching {
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { Log.w(TAG, "BOOT start failed: $it") }
    }
}

/**
 * Befehle per adb für Tests und Fernwartung, z. B.:
 *   adb shell am broadcast -n tv.omatv/.DebugReceiver -a tv.omatv.CMD --es channel TRT1.tr
 * Geschützt durch die DUMP-Berechtigung: nur adb/System dürfen senden, keine anderen Apps.
 */
class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val extras = intent.extras ?: return
        Log.i(TAG, "CMD ${extras.keySet().joinToString()}")
        DebugBus.post(Bundle(extras))
    }
}

object DebugBus {
    private val queue = ConcurrentLinkedQueue<Bundle>()
    private val main = Handler(Looper.getMainLooper())
    var handler: ((Bundle) -> Unit)? = null
        set(value) {
            field = value
            drain()
        }

    fun post(b: Bundle) {
        queue.add(b)
        main.post { drain() }
    }

    private fun drain() {
        val h = handler ?: return
        while (true) h(queue.poll() ?: return)
    }
}
