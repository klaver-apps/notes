package com.philkes.notallyx.presentation.view.note.action

import android.content.Context
import android.text.format.DateUtils
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.philkes.notallyx.R
import com.philkes.notallyx.data.model.Folder
import com.philkes.notallyx.presentation.activity.note.NoteActionHandler
import com.philkes.notallyx.presentation.dp
import com.philkes.notallyx.presentation.getColorFromAttr
import com.philkes.notallyx.presentation.viewmodel.edit.NoteModel
import com.philkes.notallyx.presentation.viewmodel.preference.EditAction

/**
 * "More options" sheet of the editor: the dates of the note, 3 tiles for the frequent actions and
 * the other actions in fixed groups. Pin (top bar) and color (bottom bar) have their own buttons.
 */
open class MoreNoteBottomSheet(
    private val model: NoteModel,
    private val actionHandler: NoteActionHandler,
    extraActions: List<Action> = listOf(),
) : ActionBottomSheet(createActions(model, actionHandler) + extraActions) {

    override fun createHeaderView(inflater: LayoutInflater, parent: ViewGroup): View {
        val context = requireContext()
        val header =
            LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, 0, 8.dp)
            }
        if (model.id != 0L) {
            header.addView(
                TextView(context).apply {
                    text = context.formatNoteDates(model.timestamp, model.modifiedTimestamp)
                    gravity = Gravity.CENTER
                    setTextAppearance(
                        com.google.android.material.R.style.TextAppearance_Material3_BodySmall
                    )
                    setTextColor(
                        context.getColorFromAttr(
                            com.google.android.material.R.attr.colorOnSurfaceVariant
                        )
                    )
                    setPadding(16.dp, 0, 16.dp, 12.dp)
                }
            )
        }
        val tiles =
            LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(4.dp, 0, 4.dp, 4.dp)
            }
        tileActions(model.folder).forEach { editAction ->
            val (title, icon) =
                editAction.getTitleAndIcon(
                    model.pinned,
                    model.folder,
                    model.type,
                    model.isPinnedToStatus,
                )
            val tile =
                inflater.inflate(R.layout.bottom_sheet_action_tile, tiles, false) as MaterialButton
            tile.apply {
                setText(title)
                setIconResource(icon)
                setOnClickListener {
                    dismiss()
                    actionHandler.handleAction(editAction)
                }
            }
            tiles.addView(tile)
        }
        header.addView(tiles)
        return header
    }

    companion object {
        const val TAG = "MoreNoteBottomSheet"

        /** Frequent actions displayed as tiles at the top of the sheet. */
        internal fun tileActions(folder: Folder) =
            if (folder == Folder.DELETED) {
                listOf(EditAction.SEARCH, EditAction.SHARE, EditAction.EXPORT)
            } else {
                listOf(EditAction.SEARCH, EditAction.SHARE, EditAction.REMINDERS)
            }

        internal fun actionGroups(folder: Folder): List<List<EditAction>> =
            if (folder == Folder.DELETED) {
                listOf(listOf(EditAction.RESTORE, EditAction.DELETE_FOREVER))
            } else {
                listOf(
                    // "Duplicate" is in the selection actions of the overview
                    listOf(EditAction.LABELS, EditAction.CONVERT),
                    listOf(EditAction.EXPORT, EditAction.PIN_TO_STATUS),
                    listOf(EditAction.ARCHIVE, EditAction.DELETE),
                )
            }

        internal fun createActions(
            model: NoteModel,
            actionHandler: NoteActionHandler,
        ): List<Action> {
            return actionGroups(model.folder).flatMapIndexed { groupIndex, group ->
                group.mapIndexed { index, editAction ->
                    val (title, icon) =
                        editAction.getTitleAndIcon(
                            model.pinned,
                            model.folder,
                            model.type,
                            model.isPinnedToStatus,
                        )
                    Action(
                        title,
                        icon,
                        showDividerAbove = index == 0,
                        isDanger =
                            editAction == EditAction.DELETE ||
                                editAction == EditAction.DELETE_FOREVER,
                    ) { _ ->
                        actionHandler.handleAction(editAction)
                        true
                    }
                }
            }
        }

        /** "Modified 2 min ago · Created Oct 12", in the format of the language of the device. */
        fun Context.formatNoteDates(created: Long, modified: Long): String {
            val now = System.currentTimeMillis()
            val modifiedText =
                when {
                    now - modified < DateUtils.MINUTE_IN_MILLIS ->
                        getString(R.string.modified_just_now)
                    DateUtils.isToday(modified) ->
                        getString(
                            R.string.modified_relative,
                            DateUtils.getRelativeTimeSpanString(
                                modified,
                                now,
                                DateUtils.MINUTE_IN_MILLIS,
                                DateUtils.FORMAT_ABBREV_RELATIVE,
                            ),
                        )
                    DateUtils.isToday(modified + DateUtils.DAY_IN_MILLIS) ->
                        getString(R.string.modified_yesterday)
                    else -> getString(R.string.modified_on, formatShortDate(modified))
                }
            return getString(R.string.note_dates, modifiedText, formatShortDate(created))
        }

        private fun Context.formatShortDate(timestamp: Long) =
            DateUtils.formatDateTime(
                this,
                timestamp,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH,
            )
    }
}
