package com.auralis.app.ui.player.more.lyrics

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.paging.LoadState
import androidx.recyclerview.widget.DiffUtil
import dev.brahmkshatriya.echo.common.models.Lyrics
import dev.brahmkshatriya.echo.common.models.Tab
import com.auralis.app.databinding.ItemLoadingSmallBinding
import com.auralis.app.databinding.ItemShelfCategoryBinding
import com.auralis.app.ui.common.GridAdapter
import com.auralis.app.ui.feed.EmptyAdapter
import com.auralis.app.ui.feed.FeedAdapter.LoadingViewHolder
import com.auralis.app.ui.feed.FeedLoadingAdapter
import com.auralis.app.ui.feed.FeedLoadingAdapter.Companion.createListener
import com.auralis.app.ui.feed.TabsAdapter
import com.auralis.app.utils.ContextUtils.observe
import com.auralis.app.utils.ui.scrolling.ScrollAnimPagingAdapter
import com.auralis.app.utils.ui.scrolling.ScrollAnimViewHolder
import kotlinx.coroutines.flow.combine

class LyricsItemAdapter(
    private val listener: Listener
) : ScrollAnimPagingAdapter<Lyrics, LyricsItemAdapter.ViewHolder>(DiffCallback), GridAdapter {

    object DiffCallback : DiffUtil.ItemCallback<Lyrics>() {
        override fun areItemsTheSame(oldItem: Lyrics, newItem: Lyrics) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Lyrics, newItem: Lyrics) = oldItem == newItem
    }

    fun interface Listener {
        fun onLyricsSelected(lyrics: Lyrics)
    }

    class ViewHolder(val binding: ItemShelfCategoryBinding) : ScrollAnimViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val binding = ItemShelfCategoryBinding.inflate(inflater, parent, false)
        binding.icon.isVisible = false
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val lyrics = getItem(position) ?: return
        holder.binding.run {
            root.setOnClickListener { listener.onLyricsSelected(lyrics) }
            title.text = lyrics.title
            subtitle.text = lyrics.subtitle
            subtitle.isVisible = !lyrics.subtitle.isNullOrBlank()
        }
    }

    data class Loading(
        val parent: ViewGroup,
        val binding: ItemLoadingSmallBinding = ItemLoadingSmallBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
    ) : FeedLoadingAdapter.ViewHolder(binding.root)

    fun withLoaders(fragment: Fragment, viewModel: LyricsViewModel): GridAdapter {
        val tabs = TabsAdapter<Tab>({ title }) { view, index, tab ->
            viewModel.selectedTabIndexFlow.value = index
        }
        fragment.observe(viewModel.tabsFlow) { tabs.data = it }
        fragment.observe(viewModel.selectedTabIndexFlow) { tabs.selected = it }
        val loadStateListener = fragment.createListener { retry() }
        val header = FeedLoadingAdapter(loadStateListener) { LoadingViewHolder(it) }
        val footer = FeedLoadingAdapter(loadStateListener) { LoadingViewHolder(it) }
        val empty = EmptyAdapter()
        fragment.observe(
            loadStateFlow.combine(viewModel.shouldShowEmpty) { a, b -> a to b }
        ) { (loadStates, shouldShowEmpty) ->
            val isEmpty =
                shouldShowEmpty && itemCount == 0 && loadStates.append is LoadState.NotLoading
            empty.loadState = if (isEmpty) LoadState.Loading else LoadState.NotLoading(false)
        }
        addLoadStateListener { loadStates ->
            header.loadState = loadStates.refresh
            footer.loadState = loadStates.append
        }
        return GridAdapter.Concat(tabs, header, empty, this, footer)
    }

    override val adapter = this
    override fun getSpanSize(position: Int, width: Int, count: Int) = count

}