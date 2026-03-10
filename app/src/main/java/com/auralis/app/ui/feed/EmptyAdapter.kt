package com.auralis.app.ui.feed

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.paging.LoadState
import com.auralis.app.databinding.ItemShelfEmptyBinding
import com.auralis.app.ui.common.GridAdapter
import com.auralis.app.utils.ui.scrolling.ScrollAnimLoadStateAdapter
import com.auralis.app.utils.ui.scrolling.ScrollAnimViewHolder

class EmptyAdapter : ScrollAnimLoadStateAdapter<EmptyAdapter.ViewHolder>(), GridAdapter {
    class ViewHolder(val binding: ItemShelfEmptyBinding) : ScrollAnimViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, loadState: LoadState): ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val binding = ItemShelfEmptyBinding.inflate(inflater, parent, false)
        return ViewHolder(binding)
    }

    override val adapter = this
    override fun getSpanSize(position: Int, width: Int, count: Int) = count
}