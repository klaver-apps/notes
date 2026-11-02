package com.philkes.notallyx.presentation.activity.main.fragment.settings

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.net.toUri
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.navigation.navOptions
import com.philkes.notallyx.R
import com.philkes.notallyx.databinding.FragmentSettingsRootBinding
import com.philkes.notallyx.databinding.SettingsCategoryItemBinding

/**
 * Root page of the settings: a few categories with an icon and a summary, so that each setting is
 * easy to find. Language and notifications are managed by the system settings of the app.
 */
class SettingsRootFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val binding = FragmentSettingsRootBinding.inflate(inflater, container, false)
        SettingsCategory.MAIN.forEach { category ->
            SettingsCategoryItemBinding.inflate(inflater, binding.Categories, true).apply {
                Icon.setImageResource(category.iconResId)
                Title.setText(category.titleResId)
                Summary.setText(category.summaryResId)
                root.setOnClickListener { openCategory(category) }
            }
        }
        binding.SystemSettings.apply {
            Icon.setImageResource(R.drawable.translate)
            Title.setText(R.string.language_and_notifications)
            Trailing.setImageResource(R.drawable.open_in_new)
            root.setOnClickListener { openSystemSettings() }
        }
        binding.Advanced.apply {
            Icon.setImageResource(SettingsCategory.ADVANCED.iconResId)
            Title.setText(SettingsCategory.ADVANCED.titleResId)
            Trailing.setImageResource(R.drawable.chevron_right)
            root.setOnClickListener { openCategory(SettingsCategory.ADVANCED) }
        }
        try {
            val context = requireContext()
            val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
            binding.VersionText.text = getString(R.string.app_version, version)
        } catch (_: PackageManager.NameNotFoundException) {}
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // After restarting to refresh the backups folder, continue in the backups category
        val intent = activity?.intent
        if (
            intent?.getBooleanExtra(SettingsFragment.EXTRA_SHOW_IMPORT_BACKUPS_FOLDER, false) ==
                true
        ) {
            intent.removeExtra(SettingsFragment.EXTRA_SHOW_IMPORT_BACKUPS_FOLDER)
            openCategory(
                SettingsCategory.BACKUPS,
                Bundle().apply {
                    putBoolean(SettingsFragment.EXTRA_SHOW_IMPORT_BACKUPS_FOLDER, true)
                },
            )
        }
    }

    private fun openCategory(category: SettingsCategory, extras: Bundle = Bundle()) {
        val args =
            Bundle(extras).apply {
                putString(SettingsFragment.ARG_CATEGORY, category.name)
                putString(SettingsFragment.ARG_TITLE, getString(category.titleResId))
            }
        findNavController()
            .navigate(
                R.id.SettingsCategory,
                args,
                navOptions {
                    anim {
                        enter = R.anim.fade_through_enter
                        exit = R.anim.fade_through_exit
                        popEnter = R.anim.fade_through_enter
                        popExit = R.anim.fade_through_exit
                    }
                },
            )
    }

    /** The app info page of the system gives access to the language and the notifications. */
    private fun openSystemSettings() {
        val context = requireContext()
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData("package:${context.packageName}".toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
