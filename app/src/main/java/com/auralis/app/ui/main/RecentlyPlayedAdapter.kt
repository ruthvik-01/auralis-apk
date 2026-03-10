package com.auralis.app.ui.main

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.recyclerview.widget.RecyclerView
import coil3.load
import coil3.request.crossfade
import com.auralis.app.R
import com.auralis.app.api.FirebaseProvider
import dev.brahmkshatriya.echo.common.models.Artist
import dev.brahmkshatriya.echo.common.models.ImageHolder
import dev.brahmkshatriya.echo.common.models.Track
import com.auralis.app.databinding.ItemRecentlyPlayedSectionBinding
import com.auralis.app.databinding.ItemRecentlyPlayedTrackBinding
import com.auralis.app.extensions.builtin.unified.UnifiedExtension.Companion.EXTENSION_ID
import com.auralis.app.ui.common.GridAdapter
import com.auralis.app.utils.ui.scrolling.ScrollAnimRecyclerAdapter
import com.auralis.app.utils.ui.scrolling.ScrollAnimViewHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shows a horizontal "Recently Played" section at the top of the home feed.
 * Fetches recent tracks from Supabase and displays them as a scrollable row.
 */
class RecentlyPlayedAdapter(
    private val lifecycleScope: LifecycleCoroutineScope,
    private val contextProvider: () -> android.content.Context,
    private val extensionIdProvider: () -> String?,
    private val onTrackClick: (List<Track>, Int) -> Unit = { _, _ -> }
) : ScrollAnimRecyclerAdapter<RecentlyPlayedAdapter.SectionViewHolder>(), GridAdapter {

    override val adapter = this
    override fun getSpanSize(position: Int, width: Int, count: Int) = count
    override fun getItemCount() = if (tracks.isNotEmpty()) 1 else 0

    private var tracks: List<FirebaseProvider.RecentTrack> = emptyList()

    fun load() {
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    FirebaseProvider.getRecentlyPlayed(contextProvider(), 15)
                }
                if (result.isNotEmpty()) {
                    tracks = result
                    notifyItemInserted(0)
                }
            } catch (_: Exception) { }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SectionViewHolder {
        val binding = ItemRecentlyPlayedSectionBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return SectionViewHolder(binding)
    }

    /** Convert Firebase RecentTrack list to common Track model list. */
    private fun toTracks(recent: List<FirebaseProvider.RecentTrack>): List<Track> {
        val extId = extensionIdProvider() ?: return emptyList()
        return recent.map { rt ->
            Track(
                id = rt.songId,
                title = rt.songTitle,
                artists = rt.artist.split(", ").filter { it.isNotBlank() }.map { Artist(it, it) },
                cover = rt.imageUrl.takeIf { it.isNotBlank() }
                    ?.let { ImageHolder.ResourceUriImageHolder(it, true) },
                extras = mapOf(EXTENSION_ID to extId)
            )
        }
    }

    override fun onBindViewHolder(holder: SectionViewHolder, position: Int) {
        super.onBindViewHolder(holder, position)
        holder.bind(tracks, toTracks(tracks), onTrackClick)
    }

    class SectionViewHolder(
        private val binding: ItemRecentlyPlayedSectionBinding
    ) : ScrollAnimViewHolder(binding.root) {
        fun bind(
            tracks: List<FirebaseProvider.RecentTrack>,
            modelTracks: List<Track>,
            onTrackClick: (List<Track>, Int) -> Unit
        ) {
            binding.recentlyPlayedList.adapter = TrackAdapter(tracks, modelTracks, onTrackClick)
        }
    }

    class TrackAdapter(
        private val tracks: List<FirebaseProvider.RecentTrack>,
        private val modelTracks: List<Track>,
        private val onTrackClick: (List<Track>, Int) -> Unit
    ) : RecyclerView.Adapter<TrackAdapter.TrackViewHolder>() {

        override fun getItemCount() = tracks.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TrackViewHolder {
            val binding = ItemRecentlyPlayedTrackBinding.inflate(
                LayoutInflater.from(parent.context), parent, false
            )
            return TrackViewHolder(binding)
        }

        override fun onBindViewHolder(holder: TrackViewHolder, position: Int) {
            holder.bind(tracks[position], modelTracks, position, onTrackClick)
        }

        class TrackViewHolder(
            private val binding: ItemRecentlyPlayedTrackBinding
        ) : RecyclerView.ViewHolder(binding.root) {
            fun bind(
                track: FirebaseProvider.RecentTrack,
                modelTracks: List<Track>,
                position: Int,
                onTrackClick: (List<Track>, Int) -> Unit
            ) {
                binding.recentTitle.text = track.songTitle
                binding.recentArtist.text = track.artist
                if (track.imageUrl.isNotBlank()) {
                    binding.recentCover.load(track.imageUrl) { crossfade(true) }
                } else {
                    binding.recentCover.setImageResource(R.drawable.art_music)
                }
                binding.root.setOnClickListener {
                    onTrackClick(modelTracks, position)
                }
            }
        }
    }
}
