package tv.omatv

import java.util.Locale

/**
 * Die wenigen Texte der App in drei Sprachen. Zur Laufzeit umschaltbar (verstecktes Menü).
 * Türkisch und Kurdisch (Kurmancî) bitte von Muttersprachlern gegenlesen lassen.
 */
object Strings {
    val LANGUAGES = listOf("de", "tr", "ku")

    val TEXTS: Map<String, Map<String, String>> = mapOf(
        "de" to mapOf(
            "lang_name" to "Deutsch",
            "paused" to "Dieser Sender macht gerade Pause",
            "paused_hint" to "Mit Hoch/Runter einen anderen Sender wählen",
            "no_internet" to "Keine Internetverbindung",
            "no_internet_hint" to "Sobald das Internet wieder da ist, geht es von selbst weiter",
            "not_found" to "Sender %d gibt es nicht",
            "admin_title" to "Einstellungen (nur für Helfer)",
            "admin_lang" to "Sprache: %s",
            "admin_reload" to "Senderliste neu laden",
            "admin_test" to "Sendertest (diese Gruppe)",
            "admin_wifi" to "WLAN-Einstellungen",
            "admin_settings" to "Android-Einstellungen",
            "admin_close" to "Schließen",
            "reload_ok" to "Senderliste aktualisiert: %d Sender",
            "reload_same" to "Senderliste ist aktuell",
            "reload_fail" to "Senderliste konnte nicht geladen werden",
            "test_progress" to "Test %1\$d von %2\$d: %3\$s",
            "test_done" to "Fertig: %1\$d von %2\$d Sendern laufen.",
            "test_failed" to "Gestört: %s",
            "info_list" to "Liste: %1\$d Sender, Stand %2\$s",
            "info_source" to "Quelle: %s",
            "builtin" to "eingebaute Liste",
            "admin_update" to "App-Update suchen",
            "update_none" to "App ist aktuell (Version %s)",
            "update_installing" to "Update %s wird installiert …",
            "update_fail" to "Update fehlgeschlagen",
        ),
        "tr" to mapOf(
            "lang_name" to "Türkçe",
            "paused" to "Bu kanal şu anda yayın yapmıyor",
            "paused_hint" to "Başka bir kanal için Yukarı/Aşağı tuşuna basın",
            "no_internet" to "İnternet bağlantısı yok",
            "no_internet_hint" to "Bağlantı gelince yayın kendiliğinden başlar",
            "not_found" to "%d numaralı kanal yok",
            "admin_title" to "Ayarlar (yardımcı için)",
            "admin_lang" to "Dil: %s",
            "admin_reload" to "Kanal listesini yenile",
            "admin_test" to "Kanal testi (bu grup)",
            "admin_wifi" to "Wi-Fi ayarları",
            "admin_settings" to "Android ayarları",
            "admin_close" to "Kapat",
            "reload_ok" to "Kanal listesi güncellendi: %d kanal",
            "reload_same" to "Kanal listesi güncel",
            "reload_fail" to "Kanal listesi yüklenemedi",
            "test_progress" to "Test %1\$d / %2\$d: %3\$s",
            "test_done" to "Bitti: %2\$d kanaldan %1\$d tanesi çalışıyor.",
            "test_failed" to "Sorunlu: %s",
            "info_list" to "Liste: %1\$d kanal, tarih %2\$s",
            "info_source" to "Kaynak: %s",
            "builtin" to "dahili liste",
            "admin_update" to "Uygulama güncellemesi ara",
            "update_none" to "Uygulama güncel (sürüm %s)",
            "update_installing" to "Güncelleme %s yükleniyor …",
            "update_fail" to "Güncelleme başarısız",
        ),
        "ku" to mapOf(
            "lang_name" to "Kurdî",
            "paused" to "Ev kanal niha naweşîne",
            "paused_hint" to "Ji bo kanaleke din bişkoka Jor/Jêr bikirtîne",
            "no_internet" to "Girêdana înternetê tune ye",
            "no_internet_hint" to "Dema girêdan vegere, weşan bi xwe dest pê dike",
            "not_found" to "Kanala %d tune ye",
            "admin_title" to "Mîheng (ji bo alîkar)",
            "admin_lang" to "Ziman: %s",
            "admin_reload" to "Lîsteya kanalan nû bike",
            "admin_test" to "Testa kanalan (vê komê)",
            "admin_wifi" to "Mîhengên Wi-Fi",
            "admin_settings" to "Mîhengên Android",
            "admin_close" to "Bigire",
            "reload_ok" to "Lîsteya kanalan hate nûkirin: %d kanal",
            "reload_same" to "Lîsteya kanalan nû ye",
            "reload_fail" to "Lîsteya kanalan nehat barkirin",
            "test_progress" to "Test %1\$d / %2\$d: %3\$s",
            "test_done" to "Qediya: %1\$d ji %2\$d kanalan dixebitin.",
            "test_failed" to "Pirsgirêk: %s",
            "info_list" to "Lîste: %1\$d kanal, dîrok %2\$s",
            "info_source" to "Çavkanî: %s",
            "builtin" to "lîsteya hundirîn",
            "admin_update" to "Li nûkirina sepanê bigere",
            "update_none" to "Sepan nû ye (guherto %s)",
            "update_installing" to "Nûkirina %s tê sazkirin …",
            "update_fail" to "Nûkirin bi ser neket",
        ),
    )

    fun get(lang: String, key: String, vararg args: Any): String {
        val text = TEXTS[lang]?.get(key) ?: TEXTS.getValue("de")[key] ?: key
        return if (args.isEmpty()) text else String.format(Locale.ROOT, text, *args)
    }

    fun next(lang: String): String = LANGUAGES[(LANGUAGES.indexOf(lang) + 1) % LANGUAGES.size]
}
