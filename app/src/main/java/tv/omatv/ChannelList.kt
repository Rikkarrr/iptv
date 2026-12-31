package tv.omatv

import org.json.JSONArray
import org.json.JSONObject

data class StreamSource(val url: String, val type: String, val ua: String?, val ref: String?)

data class Channel(
    val id: String,
    val num: Int,
    val name: String,
    /** Erste Gruppe = Hauptgruppe (dort gehört die Nummer hin). */
    val groups: List<String>,
    val logo: String?,
    val streams: List<StreamSource>,
) {
    val primaryGroup: String get() = groups.firstOrNull() ?: ""
}

data class Group(val id: String, val names: Map<String, String>) {
    fun name(lang: String): String = names[lang] ?: names["de"] ?: id
}

class ChannelList(val groups: List<Group>, val channels: List<Channel>, val generated: String?) {
    private val byGroup = HashMap<String, List<Channel>>()

    /** Sender einer Gruppe: erst die eigenen (nach Nummer), dann Gäste aus anderen Gruppen. */
    fun inGroup(groupId: String): List<Channel> = byGroup.getOrPut(groupId) {
        val own = channels.filter { it.primaryGroup == groupId }.sortedBy { it.num }
        val guests = channels.filter { it.primaryGroup != groupId && groupId in it.groups }.sortedBy { it.num }
        own + guests
    }

    /** Gruppen, die mindestens einen Sender haben, in Listen-Reihenfolge. */
    val visibleGroups: List<Group> get() = groups.filter { inGroup(it.id).isNotEmpty() }

    fun byId(id: String): Channel? = channels.firstOrNull { it.id == id }
    fun byNumber(num: Int): Channel? = channels.firstOrNull { it.num == num }

    companion object {
        const val FORMAT = 1

        /** Liest site/channels.json. Wirft bei unbrauchbarem Inhalt, damit die alte Liste bleibt. */
        fun parse(json: String): ChannelList {
            val root = JSONObject(json)
            val format = root.optInt("format", -1)
            require(format == FORMAT) { "Unbekanntes Listenformat $format" }
            val groups = root.getJSONArray("groups").objects().map { g ->
                val names = g.optJSONObject("name")
                Group(
                    id = g.getString("id"),
                    names = names?.keys()?.asSequence()?.associateWith { names.getString(it) } ?: emptyMap(),
                )
            }
            val channels = root.getJSONArray("channels").objects().mapNotNull { c ->
                val streams = c.optJSONArray("streams")?.objects()?.mapNotNull { s ->
                    val url = s.optString("url")
                    if (!url.startsWith("http")) null
                    else StreamSource(url, s.optString("type", "auto"), s.nullableString("ua"), s.nullableString("ref"))
                }.orEmpty()
                if (streams.isEmpty()) return@mapNotNull null
                Channel(
                    id = c.getString("id"),
                    num = c.getInt("num"),
                    name = c.getString("name"),
                    groups = c.getJSONArray("groups").strings(),
                    logo = c.nullableString("logo"),
                    streams = streams,
                )
            }
            require(channels.isNotEmpty()) { "Liste ohne Sender" }
            return ChannelList(groups, channels, root.nullableString("generated"))
        }

        private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
        private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
        private fun JSONObject.nullableString(key: String): String? =
            if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
    }
}
