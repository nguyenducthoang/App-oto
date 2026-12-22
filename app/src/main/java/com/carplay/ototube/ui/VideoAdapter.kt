package com.carplay.ototube.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.carplay.ototube.data.VideoItem
import com.carplay.ototube.databinding.ItemVideoCardBinding

class VideoAdapter(
    private val onClick: (VideoItem) -> Unit
) : RecyclerView.Adapter<VideoAdapter.VH>() {

    private val items = mutableListOf<VideoItem>()

    fun submitList(newItems: List<VideoItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemVideoCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class VH(private val b: ItemVideoCardBinding) : RecyclerView.ViewHolder(b.root) {
        fun bind(item: VideoItem) {
            b.tvTitle.text = item.title
            b.tvChannel.text = item.channel
            val dur = item.formattedDuration()
            b.tvDuration.visibility = if (dur.isBlank()) View.GONE else View.VISIBLE
            b.tvDuration.text = dur
            b.ivThumb.load(item.thumbnailUrl) {
                crossfade(true)
            }
            b.root.setOnClickListener { onClick(item) }
        }
    }
}
