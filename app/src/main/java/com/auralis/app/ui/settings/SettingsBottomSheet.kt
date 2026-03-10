package com.auralis.app.ui.settings

import android.content.Intent
import android.graphics.drawable.Animatable
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.auralis.app.MainApplication.Companion.getCurrentLanguage
import com.auralis.app.MainApplication.Companion.languages
import com.auralis.app.MainApplication.Companion.setCurrentLanguage
import com.auralis.app.R
import com.auralis.app.api.FirebaseProvider
import com.auralis.app.auth.LoginActivity
import com.auralis.app.auth.TokenManager
import com.auralis.app.databinding.DialogSettingsBinding
import com.auralis.app.ui.common.FragmentUtils.openFragment
import com.auralis.app.ui.download.DownloadFragment
import com.auralis.app.ui.download.DownloadViewModel
import com.auralis.app.soundcapsule.SoundCapsuleActivity
import com.auralis.app.ui.extensions.ExtensionInfoFragment
import com.auralis.app.ui.extensions.ExtensionInfoFragment.Companion.openLink
import com.auralis.app.utils.ContextUtils.getSettings
import com.auralis.app.utils.ContextUtils.observe
import com.auralis.app.extensions.ExtensionLoader
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject
import org.koin.androidx.viewmodel.ext.android.activityViewModel
import kotlin.random.Random

class SettingsBottomSheet : BottomSheetDialogFragment(R.layout.dialog_settings) {
    private val downloadVM by activityViewModel<DownloadViewModel>()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = DialogSettingsBinding.bind(view)

        binding.closeButton.setOnClickListener { dismiss() }
        binding.logoImage.setOnClickListener {
            binding.logoImage.setImageResource(R.drawable.art_splash_anim)
            (binding.logoImage.drawable as Animatable).start()
            when (Random.nextInt(5)) {
                0 -> Toast.makeText(it.context, "Ooo what do we have here?", Toast.LENGTH_SHORT)
                    .show()

                2 -> Toast.makeText(it.context, "Nothing to see here.", Toast.LENGTH_SHORT).show()
            }
        }
        (binding.logoImage.drawable as Animatable).start()

        // Profile card
        val tokenMgr = TokenManager(requireContext())
        binding.profileName.text = tokenMgr.getUsername() ?: "User"
        binding.profileEmail.text = tokenMgr.getEmail() ?: ""
        binding.logoutButton.setOnClickListener {
            lifecycleScope.launch {
                // Clear local data so the next user starts fresh
                val extensionLoader by inject<ExtensionLoader>()
                val unified = extensionLoader.unified.value
                unified.db.clearAllData()
                unified.resetCloudSync()

                FirebaseProvider.signOut(requireContext())
                FirebaseProvider.reset()
                TokenManager(requireContext()).logout()
                startActivity(
                    Intent(requireContext(), LoginActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                )
                requireActivity().finish()
            }
        }

        binding.player.setOnClickListener {
            dismiss()
            requireActivity().openFragment<SettingsPlayerFragment>()
        }

        binding.lookAndFeel.setOnClickListener {
            dismiss()
            requireActivity().openFragment<SettingsLookFragment>()
        }

        binding.downloads.setOnClickListener {
            dismiss()
            requireActivity().openFragment<DownloadFragment>()
        }

        binding.soundCapsule.setOnClickListener {
            dismiss()
            startActivity(android.content.Intent(requireContext(), SoundCapsuleActivity::class.java))
        }

        observe(downloadVM.downloadExtensions) { extensions ->
            val extension = extensions?.firstOrNull()
            binding.downloadSettings.isEnabled = extension != null
            binding.downloadSettings.setOnClickListener {
                dismiss()
                extension ?: return@setOnClickListener
                requireActivity().openFragment<ExtensionInfoFragment>(
                    null, ExtensionInfoFragment.getBundle(extension)
                )
            }
        }

        binding.manageExtension.setOnClickListener {
            // Extensions management hidden
        }

        binding.addExtension.setOnClickListener {
            // Extensions add hidden
        }

        val settings = requireContext().getSettings()
        val language = getCurrentLanguage(settings)
        val languages = mapOf("system" to getString(R.string.system)) + languages
        val langList = languages.entries.toList()
        binding.language.run {
            text = getString(R.string.language_x, languages[language])
            setOnClickListener {
                MaterialAlertDialogBuilder(context)
                    .setSingleChoiceItems(
                        langList.map { it.value }.toTypedArray(),
                        langList.indexOfFirst { it.key == language }
                    ) { dialog, which ->
                        setCurrentLanguage(settings, langList[which].key)
                        dialog.dismiss()
                    }
                    .setNegativeButton(R.string.cancel) { dialog, _ -> dialog.dismiss() }
                    .setTitle(getString(R.string.select_language))
                    .create()
                    .show()
                dismiss()
            }
        }

        val repo = getString(R.string.app_github_repo)
        binding.contributors.setOnClickListener {
            dismiss()
            requireActivity().openLink("https://github.com/ruthvik-01")
        }

        binding.github.setOnClickListener {
            dismiss()
            requireActivity().openLink("https://github.com/$repo")
        }

        // Extension bar hidden — extensions are auto-managed
        binding.extensionBar.visibility = android.view.View.GONE
    }
}