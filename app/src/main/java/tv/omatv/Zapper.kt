package tv.omatv

/** Merkt sich Gruppe und Sender und rechnet das Umschalten aus. Ohne Android, gut testbar. */
class Zapper(list: ChannelList) {
    var list: ChannelList = list
        private set
    var groupId: String = list.visibleGroups.firstOrNull()?.id ?: ""
        private set
    private var index = 0

    val group: List<Channel> get() = list.inGroup(groupId)
    val current: Channel? get() = group.getOrNull(index)

    /** Nächster (+1) oder voriger (-1) Sender in der aktuellen Gruppe, mit Umlauf. */
    fun move(delta: Int): Channel? {
        val g = group
        if (g.isEmpty()) return null
        index = Math.floorMod(index + delta, g.size)
        return current
    }

    fun select(groupId: String, channelId: String): Channel? {
        val i = list.inGroup(groupId).indexOfFirst { it.id == channelId }
        if (i < 0) return null
        this.groupId = groupId
        index = i
        return current
    }

    /** Sender in seiner Hauptgruppe wählen. */
    fun selectId(channelId: String): Channel? =
        list.byId(channelId)?.let { select(it.primaryGroup, it.id) }

    fun selectNumber(num: Int): Channel? = list.byNumber(num)?.let { select(it.primaryGroup, it.id) }

    /** Neue Liste übernehmen und, wenn möglich, beim selben Sender bleiben. */
    fun replaceList(newList: ChannelList) {
        val keepId = current?.id
        val keepGroup = groupId
        list = newList
        if (keepId != null && select(keepGroup, keepId) != null) return
        if (keepId != null && selectId(keepId) != null) return
        groupId = newList.visibleGroups.firstOrNull()?.id ?: ""
        index = 0
    }
}
