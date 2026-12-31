package tv.omatv

import android.app.Activity
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
class MainActivity : Activity(), PlayerController.Listener {
    private lateinit var prefs: Prefs
    private lateinit var repo: ChannelRepository
    private lateinit var zapper: Zapper
    private lateinit var player: PlayerController
    private lateinit var logos: LogoLoader
    private lateinit var updater: Updater
    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()

    private lateinit var playerView: PlayerView
    private lateinit var spinner: View
    private lateinit var message: View
    private lateinit var messageTitle: TextView
    private lateinit var messageHint: TextView
    private lateinit var banner: View
    private lateinit var bannerLogo: ImageView
    private lateinit var bannerNum: TextView
    private lateinit var bannerName: TextView
    private lateinit var numberEntry: TextView
    private lateinit var listPanel: View
    private lateinit var groupColumn: LinearLayout
    private lateinit var channelList: RecyclerView
    private lateinit var adapter: ChannelAdapter
    private lateinit var adminPanel: View
    private lateinit var adminTitle: TextView
    private lateinit var adminItems: LinearLayout
    private lateinit var adminInfo: TextView
    private lateinit var status: TextView
    private lateinit var announce: TextView

    private val lang get() = prefs.lang
    private fun t(key: String, vararg args: Any) = Strings.get(lang, key, *args)

    private var started = false
    private var digits = ""
    private var testQueue: MutableList<Channel>? = null
    private var testResults = mutableListOf<Pair<Channel, Boolean>>()
    private var testReturnTo: Pair<String, String>? = null
    private var deadSourceOnce = false

    // ---------- Lebenszyklus ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        bindViews()

        prefs = Prefs(this)
        repo = ChannelRepository(this, prefs)
        logos = LogoLoader(this)
        updater = Updater(this)
        player = PlayerController(this, this)
        zapper = Zapper(repo.load())
        Log.i(TAG, "LIST loaded n=${zapper.list.channels.size} source=${repo.source}")
        restoreLastChannel()

        adapter = ChannelAdapter(logos) { ch -> pickFromList(ch) }
        // Am Anfang/Ende der Senderliste bleibt der Fokus stehen, statt aus der Liste zu springen
        channelList.layoutManager = object : LinearLayoutManager(this) {
            override fun onInterceptFocusSearch(focused: View, direction: Int): View? {
                val pos = getPosition(focused)
                if (direction == View.FOCUS_DOWN && pos >= itemCount - 1) return focused
                if (direction == View.FOCUS_UP && pos <= 0) return focused
                return super.onInterceptFocusSearch(focused, direction)
            }
        }
        channelList.adapter = adapter
        channelList.itemAnimator = null

        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { handleBack() }
        }
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(networkCallback)
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            ui.post { if (started && !player.isPlaying && message.visibility == View.VISIBLE) playCurrent() }
        }
    }

    override fun onDestroy() {
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networkCallback) }
        io.shutdown()
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        started = true
        HomeKeyService.helperMode = false // wer Oma TV öffnet, ist wieder im Oma-Modus
        player.attach(playerView)
        playCurrent()
        showBanner()
        refreshList(silent = true)
        DebugBus.handler = { handleCommand(it) }
    }

    override fun onStop() {
        started = false
        DebugBus.handler = null
        ui.removeCallbacksAndMessages(null)
        player.release()
        cancelTest()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home-Taste: alles schließen, Fernsehen läuft weiter
        hideList()
        hideAdmin()
    }

    // ---------- Fernbedienung ----------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            if (event.action == KeyEvent.ACTION_UP) handleBack()
            return true
        }
        if (adminPanel.visibility == View.VISIBLE || listPanel.visibility == View.VISIBLE) {
            if (event.action == KeyEvent.ACTION_DOWN && (code == KeyEvent.KEYCODE_MENU || code == KeyEvent.KEYCODE_GUIDE)) {
                hideList(); hideAdmin(); return true
            }
            if (listPanel.visibility == View.VISIBLE && event.action == KeyEvent.ACTION_DOWN &&
                (code == KeyEvent.KEYCODE_CHANNEL_UP || code == KeyEvent.KEYCODE_CHANNEL_DOWN)) {
                hideList(); zap(if (code == KeyEvent.KEYCODE_CHANNEL_UP) 1 else -1); return true
            }
            return super.dispatchKeyEvent(event)
        }
        val isOk = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
        if (isOk) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                okHeld = true
                ui.postDelayed(openAdminRunnable, ADMIN_HOLD_MS)
            } else if (event.action == KeyEvent.ACTION_UP && okHeld) {
                okHeld = false
                ui.removeCallbacks(openAdminRunnable)
                showList()
            }
            return true
        }
        if (event.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event)
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> zap(+1)
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> zap(-1)
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_TV_INPUT, KeyEvent.KEYCODE_INFO -> showList()
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> digit(code - KeyEvent.KEYCODE_0)
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> digit(code - KeyEvent.KEYCODE_NUMPAD_0)
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    private var okHeld = false
    private val openAdminRunnable = Runnable { okHeld = false; showAdmin() }

    private fun handleBack() {
        when {
            adminPanel.visibility == View.VISIBLE -> hideAdmin()
            listPanel.visibility == View.VISIBLE -> hideList()
            else -> showBanner() // Zurück beendet nie die App
        }
    }

    // ---------- Umschalten ----------

    private val playPending = Runnable { playCurrent() }

    private fun zap(delta: Int) {
        cancelTest()
        zapper.move(delta) ?: return
        rememberChannel()
        hideMessage()
        showBanner()
        player.stop()
        spinner.visibility = View.VISIBLE
        // Kurz warten: wer mehrmals drückt, springt durch, ohne jeden Sender zu laden
        ui.removeCallbacks(playPending)
        ui.postDelayed(playPending, ZAP_DELAY_MS)
    }

    private fun playCurrent() {
        ui.removeCallbacks(playPending)
        ui.removeCallbacks(retryRunnable)
        val ch = zapper.current ?: return
        val dead = if (deadSourceOnce) StreamSource("https://invalid.invalid/dead.m3u8", "hls", null, null) else null
        deadSourceOnce = false
        player.play(ch, dead)
    }

    private fun digit(d: Int) {
        digits = (digits + d).takeLast(3)
        numberEntry.text = digits
        numberEntry.visibility = View.VISIBLE
        ui.removeCallbacks(digitsDone)
        ui.postDelayed(digitsDone, DIGIT_WAIT_MS)
    }

    private val digitsDone = Runnable {
        val n = digits.toIntOrNull()
        digits = ""
        numberEntry.visibility = View.GONE
        if (n == null) return@Runnable
        if (zapper.selectNumber(n) != null) {
            rememberChannel()
            hideMessage()
            showBanner()
            playCurrent()
        } else {
            showStatus(t("not_found", n))
        }
    }

    private fun rememberChannel() {
        prefs.lastChannel = zapper.current?.id
        prefs.lastGroup = zapper.groupId
    }

    private fun restoreLastChannel() {
        val id = prefs.lastChannel ?: return
        val g = prefs.lastGroup
        if (g == null || zapper.select(g, id) == null) zapper.selectId(id)
    }

    // ---------- Rückmeldungen vom Player ----------

    override fun onLoading(channel: Channel) {
        spinner.visibility = View.VISIBLE
    }

    override fun onPlaying(channel: Channel) {
        spinner.visibility = View.GONE
        hideMessage()
        testQueue?.let { testStep(channel, ok = true) }
    }

    override fun onAllSourcesFailed(channel: Channel) {
        spinner.visibility = View.GONE
        if (testQueue != null) {
            testStep(channel, ok = false)
            return
        }
        if (isOnline()) showMessage(t("paused"), t("paused_hint")) else showMessage(t("no_internet"), t("no_internet_hint"))
        ui.removeCallbacks(retryRunnable)
        ui.postDelayed(retryRunnable, RETRY_MS)
    }

    private val retryRunnable = Runnable { if (started) playCurrent() }

    private fun isOnline(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // ---------- Einblendungen ----------

    private val hideBanner = Runnable { banner.visibility = View.GONE }

    private fun showBanner() {
        val ch = zapper.current ?: return
        bannerNum.text = ch.num.toString()
        bannerName.text = ch.name
        val d = resources.displayMetrics.density
        logos.load(ch.logo, bannerLogo, (140 * d).toInt(), (84 * d).toInt())
        banner.visibility = View.VISIBLE
        ui.removeCallbacks(hideBanner)
        ui.postDelayed(hideBanner, BANNER_MS)
    }

    private fun showMessage(title: String, hint: String) {
        messageTitle.text = title
        messageHint.text = hint
        message.visibility = View.VISIBLE
    }

    private fun hideMessage() {
        message.visibility = View.GONE
    }

    private val hideStatus = Runnable { status.visibility = View.GONE }
    private val hideAnnounce = Runnable { announce.visibility = View.GONE }

    private fun showStatus(text: String, ms: Long = 4_000) {
        status.text = text
        status.visibility = View.VISIBLE
        ui.removeCallbacks(hideStatus)
        ui.postDelayed(hideStatus, ms)
    }

    // ---------- Senderliste ----------

    private fun showList() {
        banner.visibility = View.GONE
        // Beim Einblenden bekommt sonst der erste Gruppenknopf automatisch den Fokus
        // und schaltet die Gruppe um. Bis der laufende Sender den Fokus hat: ignorieren.
        openingList = true
        buildGroupButtons()
        listPanel.visibility = View.VISIBLE
        showGroup(zapper.groupId, focusCurrent = true)
    }

    private var openingList = false

    private fun focusChannelRow(pos: Int, attempts: Int = 15) {
        val row = channelList.findViewHolderForAdapterPosition(pos)?.itemView
        when {
            row != null -> { row.requestFocus(); openingList = false }
            attempts > 0 -> channelList.postDelayed({ focusChannelRow(pos, attempts - 1) }, 30)
            else -> { channelList.requestFocus(); openingList = false }
        }
    }

    private fun hideList() {
        listPanel.visibility = View.GONE
    }

    private var shownGroup: String? = null

    private fun buildGroupButtons() {
        groupColumn.removeAllViews()
        for (g in zapper.list.visibleGroups) {
            val b = TextView(this).apply {
                text = g.name(lang)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
                setTextColor(getColorStateList(R.color.text_focus))
                setBackgroundResource(R.drawable.bg_focus)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), 0, dp(10), 0)
                isFocusable = true
                isClickable = true
                tag = g.id
                // Flagge vor dem Namen: Oma kann nicht lesen
                flagFor(g.id)?.let {
                    setCompoundDrawablesRelativeWithIntrinsicBounds(it, 0, 0, 0)
                    compoundDrawablePadding = dp(16)
                }
                id = View.generateViewId()
                setOnFocusChangeListener { _, has -> if (has && !openingList) showGroup(g.id, focusCurrent = false) }
                setOnClickListener { channelList.requestFocus() }
            }
            groupColumn.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(84)).apply { bottomMargin = dp(8) })
        }
        // Erste/letzte Gruppe: Fokus bleibt stehen
        groupColumn.getChildAt(0)?.let { it.nextFocusUpId = it.id }
        groupColumn.getChildAt(groupColumn.childCount - 1)?.let { it.nextFocusDownId = it.id }
    }

    private fun flagFor(groupId: String): Int? = when (groupId) {
        "tr" -> R.drawable.flag_tr
        "ku" -> R.drawable.flag_ku
        "sy" -> R.drawable.flag_sy
        "de" -> R.drawable.flag_de
        else -> null
    }

    private fun showGroup(groupId: String, focusCurrent: Boolean) {
        if (shownGroup != groupId || focusCurrent) {
            shownGroup = groupId
            val items = zapper.list.inGroup(groupId)
            val currentId = zapper.current?.id
            // Nie mitten im Scrollen/Layout der Liste neu füllen (sonst Absturz)
            if (channelList.isComputingLayout || channelList.scrollState != RecyclerView.SCROLL_STATE_IDLE) {
                channelList.post { if (shownGroup == groupId) adapter.submit(items, currentId) }
            } else {
                adapter.submit(items, currentId)
            }
        }
        for (i in 0 until groupColumn.childCount) {
            val v = groupColumn.getChildAt(i)
            v.isSelected = v.tag == groupId
        }
        if (focusCurrent) {
            val pos = adapter.indexOf(zapper.current?.id).coerceAtLeast(0)
            (channelList.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(pos, dp(160))
            focusChannelRow(pos)
        }
    }

    private fun pickFromList(ch: Channel) {
        val g = shownGroup ?: ch.primaryGroup
        zapper.select(g, ch.id) ?: zapper.selectId(ch.id)
        rememberChannel()
        hideList()
        hideMessage()
        showBanner()
        playCurrent()
    }

    // ---------- Verstecktes Menü (OK 5 Sekunden halten) ----------

    private fun showAdmin() {
        hideList()
        banner.visibility = View.GONE
        adminTitle.text = t("admin_title")
        adminItems.removeAllViews()
        addAdminItem(t("admin_lang", t("lang_name"))) {
            prefs.lang = Strings.next(lang)
            showAdmin()
        }
        addAdminItem(t("admin_reload")) { refreshList(silent = false, force = true) }
        addAdminItem(t("admin_test")) { hideAdmin(); startTest() }
        addAdminItem(t("admin_update")) { io.execute { checkUpdate(silent = false) } }
        addAdminItem(t("admin_wifi")) { openSettings(Settings.ACTION_WIFI_SETTINGS) }
        addAdminItem(t("admin_settings")) { openSettings(Settings.ACTION_SETTINGS) }
        addAdminItem(t("admin_close")) { hideAdmin() }
        val list = zapper.list
        val src = if (repo.source == ChannelRepository.Source.CACHE) repo.listUrl else t("builtin")
        adminInfo.text = listOf(
            t("info_list", list.channels.size, list.generated?.take(10) ?: "?"),
            t("info_source", src),
            "App ${BuildConfig.VERSION_NAME} · Android ${Build.VERSION.RELEASE}",
        ).joinToString("\n")
        adminPanel.visibility = View.VISIBLE
        adminItems.getChildAt(0)?.requestFocus()
    }

    private fun addAdminItem(label: String, action: () -> Unit) {
        val b = TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setTextColor(getColorStateList(R.color.text_focus))
            setBackgroundResource(R.drawable.bg_focus)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), 0, dp(20), 0)
            isFocusable = true
            isClickable = true
            setOnClickListener { action() }
        }
        adminItems.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply { bottomMargin = dp(4) })
    }

    private fun hideAdmin() {
        adminPanel.visibility = View.GONE
    }

    private fun openSettings(action: String) {
        runCatching { startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { showStatus(it.javaClass.simpleName) }
    }

    // ---------- Senderliste aktualisieren ----------

    private val periodicRefresh = Runnable { refreshList(silent = true) }

    private fun refreshList(silent: Boolean, force: Boolean = false) {
        if (force) repo.forgetEtag()
        ui.removeCallbacks(periodicRefresh)
        ui.postDelayed(periodicRefresh, REFRESH_MS)
        io.execute {
            val result = repo.refresh()
            ui.post { applyRefresh(result, silent) }
            checkUpdate(silent = true)
        }
    }

    /** Im Hintergrund (io) aufrufen. Nicht während des Sendertests. */
    private fun checkUpdate(silent: Boolean) {
        if (testQueue != null) return
        val r = updater.checkAndInstall(repo.listUrl)
        Log.i(TAG, "UPDATE check: $r")
        if (silent && r !is Updater.Result.Installing) return
        ui.post {
            when (r) {
                is Updater.Result.NoUpdate -> showStatus(t("update_none", BuildConfig.VERSION_NAME))
                is Updater.Result.Installing -> showStatus(t("update_installing", r.release.versionName), 30_000)
                is Updater.Result.Failed -> showStatus(t("update_fail") + " (${r.reason})")
            }
        }
    }

    private fun applyRefresh(result: ChannelRepository.Refresh, silent: Boolean) {
        when (result) {
            is ChannelRepository.Refresh.Updated -> {
                val before = zapper.current
                zapper.replaceList(result.list)
                Log.i(TAG, "LIST updated n=${result.list.channels.size}")
                if (!silent) showStatus(t("reload_ok", result.list.channels.size))
                if (adminPanel.visibility == View.VISIBLE) showAdmin()
                val now = zapper.current
                // Adressen des laufenden Senders geändert, oder er stand auf Pause: neu starten
                if (now != null && (now.id != before?.id || now.streams != before.streams || !player.isPlaying)) {
                    if (started && testQueue == null) playCurrent()
                }
            }
            is ChannelRepository.Refresh.Unchanged -> if (!silent) showStatus(t("reload_same"))
            is ChannelRepository.Refresh.Failed -> {
                Log.i(TAG, "LIST not updated: ${result.reason}")
                if (!silent) showStatus(t("reload_fail") + " (${result.reason})")
            }
        }
    }

    // ---------- Sendertest ----------

    private fun startTest() {
        val group = zapper.group
        if (group.isEmpty()) return
        ui.removeCallbacks(testNextRunnable)
        testReturnTo = zapper.groupId to (zapper.current?.id ?: group.first().id)
        testResults = mutableListOf()
        testQueue = group.toMutableList()
        Log.i(TAG, "TEST start group=${zapper.groupId} n=${group.size}")
        testNext()
    }

    private fun testNext() {
        val q = testQueue ?: return
        val ch = q.firstOrNull() ?: return testFinish()
        zapper.select(zapper.groupId, ch.id)
        showStatus(t("test_progress", testResults.size + 1, testResults.size + q.size, ch.name), 60_000)
        player.play(ch)
    }

    private fun testStep(played: Channel, ok: Boolean) {
        val q = testQueue ?: return
        // Nur das Ergebnis des gerade getesteten Senders zählen (erneutes READY nach Puffern ignorieren)
        if (q.firstOrNull()?.id != played.id || testResults.any { it.first.id == played.id }) return
        val ch = q.removeAt(0)
        testResults.add(ch to ok)
        Log.i(TAG, "TEST ${if (ok) "ok" else "fail"} id=${ch.id}")
        ui.removeCallbacks(testNextRunnable)
        ui.postDelayed(testNextRunnable, if (ok) 1_500 else 0)
    }

    private val testNextRunnable = Runnable { testNext() }

    private fun cancelTest() {
        testQueue = null
        ui.removeCallbacks(testNextRunnable)
    }

    private fun testFinish() {
        testQueue = null
        val ok = testResults.count { it.second }
        val bad = testResults.filter { !it.second }.joinToString(", ") { it.first.name }
        Log.i(TAG, "TEST done ok=$ok/${testResults.size} failed=[$bad]")
        testReturnTo?.let { (g, id) -> zapper.select(g, id) }
        showMessage(t("test_done", ok, testResults.size), if (bad.isEmpty()) "" else t("test_failed", bad))
        ui.postDelayed({ hideMessage() }, 15_000)
        playCurrent()
    }

    // ---------- adb-Befehle (siehe DebugReceiver) ----------

    private fun handleCommand(b: Bundle) {
        fun has(key: String) = b.containsKey(key)
        fun str(key: String) = b.get(key)?.toString()
        str("lang")?.let { if (it in Strings.LANGUAGES) prefs.lang = it }
        if (has("list_url")) {
            prefs.listUrl = str("list_url")?.takeIf { it.isNotBlank() }
            refreshList(silent = false, force = true)
        } else if (has("reload")) {
            refreshList(silent = false, force = true)
        }
        var tuned = false
        str("channel")?.let { id ->
            if (zapper.selectId(id) != null) tuned = true else Log.w(TAG, "CMD unknown channel $id")
        }
        str("num")?.toIntOrNull()?.let { n ->
            if (zapper.selectNumber(n) != null) tuned = true else Log.w(TAG, "CMD unknown number $n")
        }
        if (has("dead")) deadSourceOnce = true
        if (tuned || has("dead")) {
            cancelTest()
            rememberChannel(); hideMessage(); showBanner(); playCurrent()
        }
        if (has("admin")) showAdmin()
        if (has("list")) showList()
        if (has("close")) { hideAdmin(); hideList() }
        str("say")?.takeIf { it.isNotBlank() }?.let { text ->
            val sec = (str("sec")?.toLongOrNull() ?: 5L).coerceIn(1L, 60L)
            Log.i(TAG, "SAY ${sec}s: $text")
            announce.text = text
            announce.visibility = View.VISIBLE
            ui.removeCallbacks(hideAnnounce)
            ui.postDelayed(hideAnnounce, sec * 1000)
        }
        if (has("update")) io.execute { checkUpdate(silent = false) }
        if (has("test")) { hideAdmin(); hideList(); startTest() }
        if (has("info")) {
            Log.i(TAG, "INFO channel=${zapper.current?.id} group=${zapper.groupId} src=${player.sourceIndex} playing=${player.isPlaying} lang=$lang n=${zapper.list.channels.size} listSource=${repo.source} url=${repo.listUrl}")
        }
    }

    // ---------- Hilfen ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun bindViews() {
        playerView = findViewById(R.id.player)
        spinner = findViewById(R.id.spinner)
        message = findViewById(R.id.message)
        messageTitle = findViewById(R.id.messageTitle)
        messageHint = findViewById(R.id.messageHint)
        banner = findViewById(R.id.banner)
        bannerLogo = findViewById(R.id.bannerLogo)
        bannerNum = findViewById(R.id.bannerNum)
        bannerName = findViewById(R.id.bannerName)
        numberEntry = findViewById(R.id.numberEntry)
        listPanel = findViewById(R.id.listPanel)
        groupColumn = findViewById(R.id.groupColumn)
        channelList = findViewById(R.id.channelList)
        adminPanel = findViewById(R.id.adminPanel)
        adminTitle = findViewById(R.id.adminTitle)
        adminItems = findViewById(R.id.adminItems)
        adminInfo = findViewById(R.id.adminInfo)
        status = findViewById(R.id.status)
        announce = findViewById(R.id.announce)
    }

    companion object {
        const val ZAP_DELAY_MS = 350L
        const val DIGIT_WAIT_MS = 2_000L
        const val BANNER_MS = 4_000L
        const val RETRY_MS = 30_000L
        const val ADMIN_HOLD_MS = 5_000L
        const val REFRESH_MS = 6 * 60 * 60 * 1000L
    }
}
