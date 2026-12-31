package tv.omatv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LogicTest {
    private val json = """
    {"format":1,"generated":"2026-12-31T17:00:00Z",
     "groups":[{"id":"tr","name":{"de":"Türkisch","tr":"Türkçe","ku":"Tirkî"}},
               {"id":"ku","name":{"de":"Kurdisch","tr":"Kürtçe","ku":"Kurdî"}},
               {"id":"sy","name":{"de":"Syrien"}}],
     "channels":[
      {"id":"TRT1.tr","num":1,"name":"TRT 1","groups":["tr"],"logo":null,
       "streams":[{"url":"https://a/1.m3u8","type":"hls","ua":null,"ref":null},{"url":"https://b/1","type":"auto","ua":"UA","ref":"R"}]},
      {"id":"KanalD.tr","num":2,"name":"Kanal D","groups":["tr"],"logo":"https://l/kd.png","streams":[{"url":"https://a/2.m3u8","type":"hls"}]},
      {"id":"Leer.tr","num":3,"name":"Ohne Adresse","groups":["tr"],"streams":[]},
      {"id":"Rudaw.iq","num":201,"name":"Rudaw","groups":["ku"],"streams":[{"url":"https://a/201.m3u8","type":"hls"}]},
      {"id":"Ronahi.sy","num":202,"name":"Ronahi","groups":["ku","sy"],"streams":[{"url":"https://a/202.m3u8","type":"hls"}]},
      {"id":"SyriaTV.sy","num":301,"name":"Syria TV","groups":["sy"],"streams":[{"url":"https://a/301.m3u8","type":"hls"}]}
     ]}
    """.trimIndent()

    private val list = ChannelList.parse(json)

    @Test fun parseLiestSenderUndUeberspringtLeere() {
        assertEquals(5, list.channels.size)
        assertNull(list.byId("Leer.tr"))
        val trt = list.byId("TRT1.tr")!!
        assertEquals(2, trt.streams.size)
        assertEquals("UA", trt.streams[1].ua)
        assertEquals("R", trt.streams[1].ref)
        assertNull(trt.streams[0].ua)
        assertNull(trt.logo)
        assertEquals("2026-12-31T17:00:00Z", list.generated)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unbekanntesFormatWirdAbgelehnt() {
        ChannelList.parse("""{"format":99,"groups":[],"channels":[]}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun listeOhneSenderWirdAbgelehnt() {
        ChannelList.parse("""{"format":1,"groups":[],"channels":[]}""")
    }

    @Test fun gruppeZeigtErstEigeneDannGaeste() {
        assertEquals(listOf("SyriaTV.sy", "Ronahi.sy"), list.inGroup("sy").map { it.id })
        assertEquals(listOf("Rudaw.iq", "Ronahi.sy"), list.inGroup("ku").map { it.id })
        assertEquals("Kürtçe", list.groups[1].name("tr"))
        assertEquals("Syrien", list.groups[2].name("ku")) // fehlt -> Deutsch
    }

    @Test fun umschaltenLaeuftImKreisInnerhalbDerGruppe() {
        val z = Zapper(list)
        assertEquals("TRT1.tr", z.current?.id)
        assertEquals("KanalD.tr", z.move(+1)?.id)
        assertEquals("TRT1.tr", z.move(+1)?.id)
        assertEquals("KanalD.tr", z.move(-1)?.id)
    }

    @Test fun nummerWechseltInDieHauptgruppe() {
        val z = Zapper(list)
        assertEquals("Ronahi.sy", z.selectNumber(202)?.id)
        assertEquals("ku", z.groupId)
        assertNull(z.selectNumber(999))
        assertEquals("Ronahi.sy", z.current?.id)
    }

    @Test fun neueListeBehaeltDenSender() {
        val z = Zapper(list)
        z.select("sy", "Ronahi.sy")
        z.replaceList(ChannelList.parse(json))
        assertEquals("sy", z.groupId)
        assertEquals("Ronahi.sy", z.current?.id)

        val ohneRonahi = json.replace(""""Ronahi.sy"""", """"Weg.sy"""")
        z.replaceList(ChannelList.parse(ohneRonahi))
        assertNotNull(z.current)
    }

    @Test fun alleTexteInAllenSprachen() {
        val keys = Strings.TEXTS.getValue("de").keys
        for (lang in Strings.LANGUAGES) {
            val texts = Strings.TEXTS.getValue(lang)
            assertEquals("Schlüssel in $lang", keys, texts.keys)
            for (k in keys) {
                val count = { s: String -> Regex("%(\\d\\$)?[ds]").findAll(s).count() }
                assertEquals("Platzhalter $lang/$k", count(Strings.TEXTS.getValue("de").getValue(k)), count(texts.getValue(k)))
            }
        }
        assertEquals("Sender 7 gibt es nicht", Strings.get("de", "not_found", 7))
        assertEquals("Bitti: 10 kanaldan 9 tanesi çalışıyor.", Strings.get("tr", "test_done", 9, 10))
        assertEquals("tr", Strings.next("de"))
        assertEquals("de", Strings.next("ku"))
    }

    @Test fun updateAdresseUndVersion() {
        assertEquals("https://u.github.io/iptv/app/version.json", Updater.versionUrl("https://u.github.io/iptv/channels.json"))
        assertNull(Updater.versionUrl(""))
        val r = Updater.parseRelease(
            """{"versionCode":3,"versionName":"1.2","apk":"oma-tv-3.apk","sha256":"ab"}""",
            "https://u.github.io/iptv/app/version.json",
        )
        assertEquals("https://u.github.io/iptv/app/oma-tv-3.apk", r.apkUrl)
        assertTrue(Updater.isNewer(3, 2))
        assertTrue(!Updater.isNewer(2, 2))
    }

    @Test fun dreimalHomeInnerhalbDesZeitfensters() {
        val p = HomePresses(2_000, 3)
        // 3x schnell: beim dritten Druck true, danach beginnt das Zählen neu
        assertTrue(!p.add(0)); assertTrue(!p.add(500)); assertTrue(p.add(900))
        // zu langsam: alte Drücke fallen aus dem 2-Sekunden-Fenster
        assertTrue(!p.add(10_000)); assertTrue(!p.add(11_000)); assertTrue(!p.add(13_500))
        // 13_500, 14_000, 15_000 liegen innerhalb von 2 s
        assertTrue(!p.add(14_000)); assertTrue(p.add(15_000))
    }

    @Test fun echteSenderlisteIstLesbar() {
        val f = File("../site/channels.json")
        assertTrue("site/channels.json fehlt", f.exists())
        val real = ChannelList.parse(f.readText())
        assertTrue(real.channels.size > 100)
        assertEquals(listOf("ku", "tr", "sy", "de"), real.visibleGroups.map { it.id })
        val nums = real.channels.map { it.num }
        assertEquals("Nummern doppelt", nums.size, nums.toSet().size)
        assertTrue(real.channels.all { ch -> ch.streams.all { it.url.startsWith("http") } })
    }
}
