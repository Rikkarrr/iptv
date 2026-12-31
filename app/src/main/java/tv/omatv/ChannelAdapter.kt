package tv.omatv

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class ChannelAdapter(
    private val logos: LogoLoader,
    private val onPick: (Channel) -> Unit,
) : RecyclerView.Adapter<ChannelAdapter.Holder>() {
    private var items: List<Channel> = emptyList()
    private var currentId: String? = null

    fun submit(list: List<Channel>, current: String?) {
        items = list
        currentId = current
        notifyDataSetChanged()
    }

    fun indexOf(id: String?): Int = items.indexOfFirst { it.id == id }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_channel, parent, false))

    override fun onBindViewHolder(h: Holder, position: Int) {
        val ch = items[position]
        h.num.text = ch.num.toString()
        h.name.text = ch.name
        h.itemView.isSelected = ch.id == currentId
        val d = h.itemView.resources.displayMetrics.density
        logos.load(ch.logo, h.logo, (104 * d).toInt(), (60 * d).toInt())
        h.itemView.setOnClickListener { onPick(ch) }
    }

    class Holder(v: View) : RecyclerView.ViewHolder(v) {
        val logo: ImageView = v.findViewById(R.id.logo)
        val num: TextView = v.findViewById(R.id.num)
        val name: TextView = v.findViewById(R.id.name)
    }
}
