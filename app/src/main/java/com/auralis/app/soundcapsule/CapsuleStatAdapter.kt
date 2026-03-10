package com.auralis.app.soundcapsule

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil3.load
import coil3.request.crossfade
import com.auralis.app.databinding.ItemCapsuleStatBinding

class CapsuleStatAdapter : ListAdapter<CapsuleStatAdapter.StatItem, CapsuleStatAdapter.VH>(DIFF) {

    data class StatItem(
        val name: String,
        val plays: Int,
        val ratio: Float,
        val imageUrl: String = ""
    )

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<StatItem>() {
            override fun areItemsTheSame(old: StatItem, new: StatItem) = old.name == new.name
            override fun areContentsTheSame(old: StatItem, new: StatItem) = old == new
        }
    }

    // Badge colours — Spotify green gradient palette
    private val badgeColors = intArrayOf(
        0xFF1DB954.toInt(),
        0xFF1AAE4D.toInt(),
        0xFF17A347.toInt(),
        0xFF149840.toInt(),
        0xFF118D3A.toInt(),
        0xFF0E8233.toInt(),
        0xFF0B772D.toInt(),
        0xFF086C26.toInt(),
        0xFF056120.toInt(),
        0xFF025619.toInt(),
    )

    inner class VH(val binding: ItemCapsuleStatBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemCapsuleStatBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)

        holder.binding.rankText.text = "#${position + 1}"
        val badgeDrawable = holder.binding.rankText.background?.mutate()
        badgeDrawable?.setTint(badgeColors[position % badgeColors.size])

        holder.binding.nameText.text = item.name
        holder.binding.playsText.text = "${item.plays} plays"

        if (item.imageUrl.isNotBlank()) {
            holder.binding.statImage.visibility = View.VISIBLE
            holder.binding.statImage.load(item.imageUrl) { crossfade(true) }
        } else {
            holder.binding.statImage.visibility = View.GONE
        }

        // Progress bar width: use addOnLayoutChangeListener to avoid post{} jank
        holder.binding.progressBar.let { pb ->
            val parent = pb.parent as? ViewGroup ?: return@let
            val barColor = badgeColors[position % badgeColors.size]
            if (parent.width > 0) {
                applyBarWidth(pb, parent.width, item.ratio, barColor)
            } else {
                parent.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
                    override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, ol: Int, ot: Int, or2: Int, ob: Int) {
                        applyBarWidth(pb, r - l, item.ratio, barColor)
                        v.removeOnLayoutChangeListener(this)
                    }
                })
            }
        }
    }

    private fun applyBarWidth(bar: View, maxWidth: Int, ratio: Float, color: Int) {
        val lp = bar.layoutParams
        lp.width = (maxWidth * ratio.coerceIn(0.05f, 1f)).toInt()
        bar.layoutParams = lp
        bar.background?.mutate()?.setTint(color)
    }
}
