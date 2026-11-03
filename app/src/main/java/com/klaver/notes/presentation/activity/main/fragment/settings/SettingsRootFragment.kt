package com.klaver.notes.presentation.activity.main.fragment.settings

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.navigation.navOptions
import com.klaver.commons.activities.BaseSimpleActivity
import com.klaver.commons.helpers.LICENSE_ANDROID_FAST_SCROLL
import com.klaver.commons.helpers.LICENSE_COMMONMARK
import com.klaver.commons.helpers.LICENSE_CUSTOM_ACTIVITY_ON_CRASH
import com.klaver.commons.helpers.LICENSE_GLIDE
import com.klaver.commons.helpers.LICENSE_JSOUP
import com.klaver.commons.helpers.LICENSE_KOIN
import com.klaver.commons.helpers.LICENSE_PRETTYTIME
import com.klaver.commons.helpers.LICENSE_SIMPLE_XML
import com.klaver.commons.helpers.LICENSE_SQLCIPHER
import com.klaver.commons.helpers.LICENSE_SUBSAMPLING
import com.klaver.commons.helpers.LICENSE_ZIP4J
import com.klaver.commons.helpers.LICENSE_ZSTD_JNI
import com.klaver.commons.models.AboutConfig
import com.klaver.commons.models.FAQItem
import com.klaver.notes.BuildConfig
import com.klaver.notes.R
import com.klaver.notes.databinding.FragmentSettingsRootBinding
import com.klaver.notes.databinding.SettingsCategoryItemBinding

/**
 * Root page of the settings: a few categories with an icon and a summary, so that each setting is
 * easy to find. Language and notifications are managed by the system settings of the app.
 */
class SettingsRootFragment : Fragment() {

    companion object {
        /**
         * Bibliothèques de Notes affichées par l'écran des licences de Commons (Kotlin et Figtree y
         * sont toujours).
         */
        private const val NOTES_LICENSES =
            LICENSE_GLIDE or
                LICENSE_SUBSAMPLING or
                LICENSE_ZIP4J or
                LICENSE_JSOUP or
                LICENSE_COMMONMARK or
                LICENSE_KOIN or
                LICENSE_SQLCIPHER or
                LICENSE_PRETTYTIME or
                LICENSE_SIMPLE_XML or
                LICENSE_CUSTOM_ACTIVITY_ON_CRASH or
                LICENSE_ZSTD_JNI or
                LICENSE_ANDROID_FAST_SCROLL
    }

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
                if (category == SettingsCategory.APPEARANCE) {
                    Trailing.setImageResource(R.drawable.open_in_new)
                    Trailing.isVisible = true
                }
                root.setOnClickListener { openCategory(category) }
            }
        }
        binding.SystemSettings.apply {
            Icon.setImageResource(R.drawable.translate)
            Title.setText(R.string.language_and_notifications)
            Trailing.setImageResource(R.drawable.open_in_new)
            root.setOnClickListener { openSystemSettings() }
        }
        binding.Help.apply {
            Icon.setImageResource(SettingsCategory.HELP.iconResId)
            Title.setText(SettingsCategory.HELP.titleResId)
            Trailing.setImageResource(R.drawable.chevron_right)
            root.setOnClickListener { openCategory(SettingsCategory.HELP) }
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
            binding.VersionText.text =
                getString(
                    R.string.version_number,
                    getString(R.string.version_with_commons, version, BuildConfig.COMMONS_REV),
                )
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
        when (category) {
            SettingsCategory.APPEARANCE -> {
                // Écran Apparence de Commons, le même que dans Messages
                (activity as? BaseSimpleActivity)?.startCustomizationActivity()
                return
            }
            SettingsCategory.ABOUT -> {
                openAbout()
                return
            }
            else -> {}
        }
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

    /**
     * À propos, licences et FAQ : écrans de Commons. Ni lien Fossify ni lien vers NotallyX : pas de
     * dépôt public, de politique de confidentialité ni d'adresse de contact pour l'instant
     * (AboutConfig vide).
     */
    private fun openAbout() {
        val activity = activity as? BaseSimpleActivity ?: return
        activity.startAboutActivity(
            appNameId = R.string.app_name,
            licenseMask = NOTES_LICENSES,
            versionName =
                getString(
                    R.string.version_with_commons,
                    BuildConfig.VERSION_NAME,
                    BuildConfig.COMMONS_REV,
                ),
            faqItems =
                arrayListOf(
                    FAQItem(R.string.faq_backups_title, R.string.faq_backups_text),
                    FAQItem(R.string.faq_restore_title, R.string.faq_restore_text),
                    FAQItem(R.string.faq_biometric_title, R.string.faq_biometric_text),
                ),
            showFAQBeforeMail = false,
            aboutConfig = AboutConfig(),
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
