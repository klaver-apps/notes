package com.klaver.notes.presentation.activity.main.fragment.settings

import android.content.Context
import com.klaver.commons.credits.CreditsComponent
import com.klaver.commons.credits.CreditsInfo
import com.klaver.commons.credits.CreditsLicense
import com.klaver.notes.R
import com.klaver.notes.shared.credits.CreditApp
import com.klaver.notes.shared.credits.CreditLicense
import com.klaver.notes.shared.credits.Credits

/**
 * What the screen "Credits and licenses" of Commons (`CreditsActivity`, Settings) shows for Notes:
 * the credits of `:shared` ([Credits], the same as the Linux app and `CONTRIBUTORS.md`), the
 * components of the Android app only, their texts in the assets (`credits/`, `creditTexts` of
 * `android/build.gradle.kts`).
 */
fun notesCredits(context: Context): CreditsInfo =
    CreditsInfo(
        appName = context.getString(R.string.app_name),
        copyright = context.getString(R.string.credits_copyright),
        origin = context.getString(R.string.credits_origin),
        license = Credits.license.toCommons(),
        sourceUrl = Credits.SOURCE_URL,
        components =
            Credits.of(CreditApp.ANDROID).map { component ->
                CreditsComponent(
                    id = component.id,
                    name = component.name,
                    author = component.author,
                    url = component.url,
                    licenses = component.licenses.map { it.toCommons() },
                    noticeAsset = Credits.noticePath(component),
                )
            },
    )

private fun CreditLicense.toCommons() = CreditsLicense(title, Credits.licensePath(this))
