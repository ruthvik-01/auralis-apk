package com.auralis.app.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.auralis.app.R
import com.auralis.app.databinding.FragmentAudioFxBinding
import com.auralis.app.databinding.FragmentGenericCollapsableBinding
import com.auralis.app.playback.listener.EffectsListener.Companion.deleteGlobalFx
import com.auralis.app.playback.listener.EffectsListener.Companion.globalFx
import com.auralis.app.ui.common.UiViewModel.Companion.applyContentInsets
import com.auralis.app.ui.common.UiViewModel.Companion.applyInsets
import com.auralis.app.ui.extensions.login.LoginFragment.Companion.bind
import com.auralis.app.ui.player.audiofx.AudioEffectsBottomSheet.Companion.bind
import com.auralis.app.ui.player.audiofx.AudioEffectsBottomSheet.Companion.onEqualizerClicked
import com.auralis.app.utils.ui.AutoClearedValue.Companion.autoCleared
import com.auralis.app.utils.ui.FastScrollerHelper

class AudioEffectsFragment : Fragment() {

    private var binding: FragmentGenericCollapsableBinding by autoCleared()
    private val fragment = AudioFxFragment()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = FragmentGenericCollapsableBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.bind(this)
        binding.extensionIcon.isVisible = false
        binding.toolBar.title = getString(R.string.audio_fx)
        childFragmentManager.beginTransaction().replace(R.id.genericFragmentContainer, fragment)
            .commit()

        binding.toolBar.inflateMenu(R.menu.refresh_menu)
        binding.toolBar.setOnMenuItemClickListener {
            val context = requireContext()
            context.deleteGlobalFx()
            fragment.bind()
            true
        }
    }

    class AudioFxFragment : Fragment() {
        var binding by autoCleared<FragmentAudioFxBinding>()

        override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?
        ): View {
            binding = FragmentAudioFxBinding.inflate(inflater, container, false)
            return binding.root
        }

        fun bind() = binding.bind(requireContext().globalFx()) { onEqualizerClicked() }

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            bind()
            binding.root.apply {
                clipToPadding = false
                applyInsets { applyContentInsets(it) }
                isVerticalScrollBarEnabled = false
                FastScrollerHelper.applyTo(this)
            }
        }
    }

    companion object {
        const val AUDIO_FX = "audio_fx"
    }
}