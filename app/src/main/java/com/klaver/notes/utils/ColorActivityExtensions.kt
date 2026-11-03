package com.klaver.notes.utils

import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.GridLayoutManager
import com.klaver.commons.R as CommonsR
import com.klaver.commons.dialogs.ColorPickerDialog
import com.klaver.commons.dialogs.ConfirmationDialog
import com.klaver.notes.R
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.ColorString
import com.klaver.notes.databinding.DialogColorBinding
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.createTextView
import com.klaver.notes.presentation.dp
import com.klaver.notes.presentation.extractColor
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.setLightStatusAndNavBar
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.main.ColorAdapter
import com.klaver.notes.presentation.view.misc.ItemListener
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences

fun AppCompatActivity.showColorSelectDialog(
    colors: Set<ColorString>,
    currentColor: ColorString?,
    setNavigationbarLight: Boolean?,
    callback: (selectedColor: ColorString, oldColor: ColorString?) -> Unit,
    deleteCallback: (colorToDelete: ColorString, newColor: ColorString) -> Unit,
) {
    val preferences = NotesPreferences.getInstance(this)
    val actualColors =
        (colors + preferences.defaultNoteColor.value).toMutableList().apply {
            remove(BaseNote.COLOR_DEFAULT)
            remove(BaseNote.COLOR_NEW)
            add(0, BaseNote.COLOR_NEW)
            add(1, BaseNote.COLOR_DEFAULT)
        }
    val dialog = this.alertDialogBuilder().setTitle(CommonsR.string.change_color).create()
    lateinit var colorAdapter: ColorAdapter
    colorAdapter =
        ColorAdapter(
            actualColors,
            currentColor,
            preferences.defaultNoteColor.value,
            object : ItemListener {
                override fun onClick(position: Int) {
                    dialog.dismiss()
                    val selectedColor = actualColors[position]
                    if (selectedColor == BaseNote.COLOR_NEW) {
                        showEditColorDialog(
                            actualColors,
                            null,
                            setNavigationbarLight,
                            callback,
                            deleteCallback,
                        )
                    } else callback(selectedColor, null)
                }

                override fun onLongClick(position: Int) {
                    val oldColor = actualColors[position]
                    if (oldColor == BaseNote.COLOR_NEW) {
                        return
                    }
                    if (oldColor == BaseNote.COLOR_DEFAULT) {
                        if (oldColor == preferences.defaultNoteColor.value) {
                            showToast(R.string.default_color_hint)
                            return
                        } else {
                            ConfirmationDialog(
                                this@showColorSelectDialog,
                                message = getString(R.string.set_as_default_color_message),
                                positive = R.string.make_default,
                                dialogTitle = getString(R.string.set_as_default_color),
                            ) {
                                preferences.defaultNoteColor.save(oldColor)
                                colorAdapter.defaultColor = oldColor
                                colorAdapter.notifyItemRangeChanged(1, actualColors.size - 1)
                            }
                            return
                        }
                    }
                    dialog.dismiss()
                    showColorActionsDialog(
                        actualColors,
                        oldColor,
                        setNavigationbarLight,
                        callback,
                        deleteCallback,
                    )
                }
            },
        )
    DialogColorBinding.inflate(layoutInflater).apply {
        Message.text =
            "${getString(R.string.change_color_message)}\n${getString(R.string.change_color_default_message)}"
        MainListView.adapter = colorAdapter
        dialog.setView(root)
        dialog.setOnShowListener {
            setNavigationbarLight?.let { dialog.window?.setLightStatusAndNavBar(it) }
        }
        dialog.show()
    }
}

/**
 * Actions on a color of the palette (long press): edit it with the color picker of Commons, make it
 * the default color of new notes, or delete it.
 */
private fun AppCompatActivity.showColorActionsDialog(
    colors: List<ColorString>,
    oldColor: ColorString,
    setNavigationbarLight: Boolean?,
    callback: (selectedColor: ColorString, oldColor: ColorString?) -> Unit,
    deleteCallback: (colorToDelete: ColorString, newColor: ColorString) -> Unit,
) {
    val preferences = NotesPreferences.getInstance(this)
    val isDefault = oldColor == preferences.defaultNoteColor.value
    val actions = buildList {
        add(R.string.edit_color)
        if (!isDefault) add(R.string.make_default)
        add(CommonsR.string.delete)
    }
    alertDialogBuilder()
        .setItems(actions.map { getString(it) }.toTypedArray()) { _, which ->
            when (actions[which]) {
                R.string.edit_color ->
                    showEditColorDialog(
                        colors,
                        oldColor,
                        setNavigationbarLight,
                        callback,
                        deleteCallback,
                    )
                R.string.make_default -> preferences.defaultNoteColor.save(oldColor)
                else ->
                    showDeleteColorDialog(
                        colors,
                        oldColor,
                        setNavigationbarLight,
                        callback,
                        deleteCallback,
                    )
            }
        }
        .setCancelButton()
        .show()
}

/**
 * New color or edition of [oldColor]: color picker of Commons ([ColorPickerDialog]), which edits
 * the stored (light) value of the note color, never its rendered dark variant.
 */
private fun AppCompatActivity.showEditColorDialog(
    colors: List<ColorString>,
    oldColor: ColorString?,
    setNavigationbarLight: Boolean?,
    callback: (selectedColor: ColorString, oldColor: ColorString?) -> Unit,
    deleteCallback: (colorToDelete: ColorString, newColor: ColorString) -> Unit,
) {
    val initialColor =
        oldColor?.let { extractColor(it, darkMode = false) } ?: extractColor(BaseNote.COLOR_DEFAULT)
    ColorPickerDialog(this, initialColor) { wasPositivePressed, color ->
        if (!wasPositivePressed) {
            showColorSelectDialog(
                colors.toSet(),
                oldColor,
                setNavigationbarLight,
                callback,
                deleteCallback,
            )
            return@ColorPickerDialog
        }
        val newColor = color.toColorString()
        when {
            newColor == oldColor -> callback(oldColor, null)
            newColor in colors -> showToast(R.string.color_exists)
            else -> callback(newColor, oldColor)
        }
    }
}

private fun AppCompatActivity.showDeleteColorDialog(
    colors: List<String>,
    oldColor: String,
    setNavigationbarLight: Boolean?,
    callback: (selectedColor: String, oldColor: String?) -> Unit,
    deleteCallback: (colorToDelete: String, newColor: String) -> Unit,
) {
    val dialog =
        this.alertDialogBuilder()
            .setCustomTitle(createTextView(R.string.delete_color_message))
            .setNeutralButton(CommonsR.string.back) { _, _ ->
                showEditColorDialog(
                    colors,
                    oldColor,
                    setNavigationbarLight,
                    callback,
                    deleteCallback,
                )
            }
            .create()
    val selectableColors = colors.filter { it != BaseNote.COLOR_NEW && it != oldColor }
    val colorAdapter =
        ColorAdapter(
            selectableColors,
            null,
            null,
            object : ItemListener {
                override fun onClick(position: Int) {
                    dialog.dismiss()
                    val selectedColor = selectableColors[position]
                    deleteCallback(oldColor, selectedColor)
                }

                override fun onLongClick(position: Int) {}
            },
        )
    DialogColorBinding.inflate(layoutInflater).apply {
        MainListView.apply {
            updatePadding(left = 2.dp, right = 2.dp)
            (layoutManager as? GridLayoutManager)?.let { it.spanCount = 6 }
            adapter = colorAdapter
        }
        Message.isVisible = false
        dialog.setView(root)
        dialog.setOnShowListener {
            setNavigationbarLight?.let { window?.apply { setLightStatusAndNavBar(it, root) } }
        }
        dialog.show()
    }
}

/** Note colors are stored without alpha, as "#RRGGBB". */
private fun Int.toColorString(): ColorString = String.format("#%06X", this and 0xFFFFFF)

private fun ColorString.argbToRgbString(): ColorString = substring(2)
