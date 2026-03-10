package com.auralis.app.soundcapsule

import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.auralis.app.api.FirebaseProvider
import com.auralis.app.databinding.ItemPlayHistoryBinding

class PlayHistoryAdapter : ListAdapter<FirebaseProvider.ListeningHistoryRow, PlayHistoryAdapter.VH>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<FirebaseProvider.ListeningHistoryRow>() {
            override fun areItemsTheSame(old: FirebaseProvider.ListeningHistoryRow, new: FirebaseProvider.ListeningHistoryRow) =
                old.songId == new.songId && old.createdAt == new.createdAt
            override fun areContentsTheSame(old: FirebaseProvider.ListeningHistoryRow, new: FirebaseProvider.ListeningHistoryRow) =
                old == new
        }
    }

    inner class VH(val binding: ItemPlayHistoryBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemPlayHistoryBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        val ctx = holder.itemView.context

        holder.binding.playSongTitle.text = item.songTitle.ifBlank { item.songId }
        holder.binding.playArtist.text = item.artist.ifBlank { "Unknown" }

        val durationMin = item.duration / 60
        holder.binding.playDuration.text = ctx.getString(
            com.auralis.app.R.string.capsule_play_duration_fmt, durationMin.coerceAtLeast(1)
        )

        val ts = item.createdAt?.toLongOrNull()
        if (ts != null && ts > 0) {
            holder.binding.playTimestamp.text = DateUtils.getRelativeTimeSpanString(
                ts, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE
            )
        } else {
            holder.binding.playTimestamp.text = ""
        }
    }
}
