package com.klaver.notes.presentation.activity.main.fragment.settings

import android.content.Context
import android.graphics.Color
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.format.Formatter
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import com.google.android.material.color.MaterialColors
import com.klaver.notes.R
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.viewmodel.preference.DocumentExportQuality

/**
 * The dialog of the quality of the export by default (design M8 A): one choice among Low, Balanced
 * and High, each with its use and its weight a page under it; "OK" keeps the choice.
 */
fun showDocumentExportQualityDialog(
    context: Context,
    current: DocumentExportQuality,
    onChoose: (DocumentExportQuality) -> Unit,
) {
    val qualities = DocumentExportQuality.entries
    var chosen = qualities.indexOf(current)
    context
        .alertDialogBuilder()
        .setTitle(R.string.default_export_quality)
        .setSingleChoiceItems(
            qualities.map { qualityChoice(context, it) }.toTypedArray(),
            chosen,
        ) { _, which ->
            chosen = which
        }
        .setPositiveButton(android.R.string.ok) { _, _ ->
            qualities[chosen].takeIf { it != current }?.let(onChoose)
        }
        .setCancelButton()
        .show()
}

/** "Balanced", then under it "Sharp on screen · ≈ 300 kB a page", smaller and secondary. */
internal fun qualityChoice(context: Context, quality: DocumentExportQuality): CharSequence {
    val summary =
        context.getString(
            R.string.export_quality_per_page,
            context.getString(quality.summaryResId),
            Formatter.formatShortFileSize(context, quality.bytesPerPage),
        )
    val secondary = MaterialColors.getColor(context, android.R.attr.textColorSecondary, Color.GRAY)
    return SpannableStringBuilder(context.getString(quality.textResId)).apply {
        append('\n')
        val start = length
        append(summary)
        setSpan(RelativeSizeSpan(0.85f), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(ForegroundColorSpan(secondary), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}
