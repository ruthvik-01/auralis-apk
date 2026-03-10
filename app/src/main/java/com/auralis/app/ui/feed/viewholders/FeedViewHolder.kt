package com.auralis.app.ui.feed.viewholders

import android.view.View
import com.auralis.app.playback.PlayerState
import com.auralis.app.ui.feed.FeedType
import com.auralis.app.utils.ui.scrolling.ScrollAnimViewHolder

sealed class FeedViewHolder<T : FeedType>(view: View) : ScrollAnimViewHolder(view) {
    abstract fun bind(feed: T)
    open fun canBeSwiped(): Boolean = false
    open fun onSwipe(): T? = null
    open fun onCurrentChanged(current: PlayerState.Current?) {}
}