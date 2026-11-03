package com.klaver.notes.presentation.activity.main.fragment.settings

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.net.Uri
import android.text.method.PasswordTransformationMethod
import android.view.LayoutInflater
import android.view.View
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.isVisible
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputLayout.END_ICON_PASSWORD_TOGGLE
import com.klaver.commons.R as CommonsR
import com.klaver.commons.extensions.getProperBackgroundColor
import com.klaver.commons.extensions.getProperPrimaryColor
import com.klaver.commons.extensions.getProperTextColor
import com.klaver.commons.views.MyMaterialSwitch
import com.klaver.notes.R
import com.klaver.notes.databinding.ChoiceItemBinding
import com.klaver.notes.databinding.DialogNotesSortBinding
import com.klaver.notes.databinding.DialogPreferenceBooleanBinding
import com.klaver.notes.databinding.DialogTextInputBinding
import com.klaver.notes.databinding.PreferenceBinding
import com.klaver.notes.databinding.PreferenceSeekbarBinding
import com.klaver.notes.presentation.alertDialogBuilder
import com.klaver.notes.presentation.checkedTag
import com.klaver.notes.presentation.setCancelButton
import com.klaver.notes.presentation.setTextSizeSp
import com.klaver.notes.presentation.showAndFocus
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.view.misc.MenuDialog
import com.klaver.notes.presentation.viewmodel.main.fragment.SettingsViewModel
import com.klaver.notes.presentation.viewmodel.preference.BiometricLock
import com.klaver.notes.presentation.viewmodel.preference.BooleanPreference
import com.klaver.notes.presentation.viewmodel.preference.Constants.PASSWORD_EMPTY
import com.klaver.notes.presentation.viewmodel.preference.EnumPreference
import com.klaver.notes.presentation.viewmodel.preference.FloatPreference
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences.Companion.EMPTY_PATH
import com.klaver.notes.presentation.viewmodel.preference.NotesSort
import com.klaver.notes.presentation.viewmodel.preference.NotesSortBy
import com.klaver.notes.presentation.viewmodel.preference.NotesSortPreference
import com.klaver.notes.presentation.viewmodel.preference.SortDirection
import com.klaver.notes.presentation.viewmodel.preference.StringPreference
import com.klaver.notes.presentation.viewmodel.preference.TextProvider
import com.klaver.notes.utils.getDocumentFolder
import com.klaver.notes.utils.security.AuthenticatorProvider
import com.klaver.notes.utils.toReadablePath

inline fun <reified T> PreferenceBinding.setup(
    enumPreference: EnumPreference<T>,
    value: T,
    context: Context,
    crossinline onSave: (newValue: T) -> Unit,
) where T : Enum<T>, T : TextProvider {
    Title.setText(enumPreference.titleResId!!)
    Value.text = value.getText(context)
    val enumEntries = T::class.java.enumConstants!!.toList()
    val entries = enumEntries.map { it.getText(context) }.toTypedArray()
    val checked = enumEntries.indexOfFirst { it == value }
    root.setOnClickListener {
        context
            .alertDialogBuilder()
            .setTitle(enumPreference.titleResId)
            .setSingleChoiceItems(entries, checked) { dialog, which ->
                dialog.cancel()
                val newValue = enumEntries[which]
                onSave(newValue)
            }
            .setCancelButton()
            .show()
    }
}

fun PreferenceBinding.setup(
    preference: EnumPreference<BiometricLock>,
    value: BiometricLock,
    context: Context,
    model: SettingsViewModel,
    onEnableSuccess: () -> Unit,
    onDisableSuccess: () -> Unit,
    onNotSetup: () -> Unit,
) {
    Title.setText(preference.titleResId!!)

    Value.text =
        if (value == BiometricLock.ENABLED && model.preferences.biometricLockEncryptsDb.value) {
            context.getString(R.string.biometric_lock_enabled_with_encryption)
        } else {
            value.getText(context)
        }
    val enumEntries = BiometricLock.entries
    val entries = enumEntries.map { context.getString(it.textResId) }.toTypedArray()
    val checked = enumEntries.indexOfFirst { it == value }

    root.setOnClickListener {
        context
            .alertDialogBuilder()
            .setTitle(preference.titleResId)
            .setSingleChoiceItems(entries, checked) { dialog, which ->
                dialog.cancel()
                val newValue = enumEntries[which]
                if (newValue == value) {
                    return@setSingleChoiceItems
                }
                if (newValue == BiometricLock.ENABLED) {
                    when (AuthenticatorProvider.instance.canAuthenticateWithBiometrics(context)) {
                        BiometricManager.BIOMETRIC_SUCCESS -> onEnableSuccess()
                        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> {
                            context.showToast(R.string.biometrics_no_support)
                        }

                        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> onNotSetup()
                    }
                } else {
                    when (AuthenticatorProvider.instance.canAuthenticateWithBiometrics(context)) {
                        BiometricManager.BIOMETRIC_SUCCESS -> onDisableSuccess()
                        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> {
                            context.showToast(R.string.biometrics_no_support)
                            model.savePreference(
                                model.preferences.biometricLock,
                                BiometricLock.DISABLED,
                            )
                        }

                        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                            onNotSetup()
                            model.savePreference(
                                model.preferences.biometricLock,
                                BiometricLock.DISABLED,
                            )
                        }
                    }
                }
            }
            .setCancelButton()
            .show()
    }
}

fun PreferenceBinding.setup(
    preference: NotesSortPreference,
    value: NotesSort,
    context: Context,
    layoutInflater: LayoutInflater,
    model: SettingsViewModel,
) {
    Title.setText(preference.titleResId!!)

    Value.text = value.getText(context)

    root.setOnClickListener {
        val layout = DialogNotesSortBinding.inflate(layoutInflater, null, false)
        NotesSortBy.entries.forEachIndexed { idx, notesSortBy ->
            ChoiceItemBinding.inflate(layoutInflater).root.apply {
                id = idx
                text = context.getString(notesSortBy.textResId)
                tag = notesSortBy
                layout.NotesSortByRadioGroup.addView(this)
                setCompoundDrawablesRelativeWithIntrinsicBounds(notesSortBy.iconResId, 0, 0, 0)
                if (notesSortBy == value.sortedBy) {
                    layout.NotesSortByRadioGroup.check(this.id)
                }
            }
        }

        SortDirection.entries.forEachIndexed { idx, sortDir ->
            ChoiceItemBinding.inflate(layoutInflater).root.apply {
                id = idx
                text = context.getString(sortDir.textResId)
                tag = sortDir
                setCompoundDrawablesRelativeWithIntrinsicBounds(sortDir.iconResId, 0, 0, 0)
                layout.NotesSortDirectionRadioGroup.addView(this)
                if (sortDir == value.sortDirection) {
                    layout.NotesSortDirectionRadioGroup.check(this.id)
                }
            }
        }

        context
            .alertDialogBuilder()
            .setTitle(preference.titleResId)
            .setView(layout.root)
            .setPositiveButton(CommonsR.string.save) { dialog, _ ->
                dialog.cancel()
                val newSortBy = layout.NotesSortByRadioGroup.checkedTag() as NotesSortBy
                val newSortDirection =
                    layout.NotesSortDirectionRadioGroup.checkedTag() as SortDirection
                model.savePreference(
                    model.preferences.notesSorting,
                    NotesSort(newSortBy, newSortDirection),
                )
            }
            .setCancelButton()
            .show()
    }
}

/** Interrupteur Ardoise de Commons (couleurs posées par setColors, comme dans Messages). */
private fun PreferenceBinding.inflateSwitch(): MyMaterialSwitch =
    (SwitchStub.inflate() as MyMaterialSwitch).apply {
        setColors(
            context.getProperTextColor(),
            context.getProperPrimaryColor(),
            context.getProperBackgroundColor(),
        )
    }

/**
 * Boolean preference displayed with a switch: tapping the row toggles it directly. [messageResId]
 * is displayed as summary.
 */
fun PreferenceBinding.setup(
    preference: BooleanPreference,
    value: Boolean,
    context: Context,
    layoutInflater: LayoutInflater,
    messageResId: Int? = null,
    enabled: Boolean = true,
    disabledTextResId: Int? = null,
    onSave: (newValue: Boolean) -> Unit,
) {
    Title.setText(preference.titleResId!!)

    val summaryResId = if (enabled) messageResId else disabledTextResId ?: messageResId
    summaryResId?.let { Value.setText(it) }
    Value.isVisible = summaryResId != null
    val switch = root.findViewById<MyMaterialSwitch>(R.id.Switch) ?: inflateSwitch()
    switch.apply {
        isChecked = value
        isEnabled = enabled
    }
    root.isEnabled = enabled
    root.setOnClickListener { onSave.invoke(!value) }
    ViewCompat.setAccessibilityDelegate(
        root,
        object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View,
                info: AccessibilityNodeInfoCompat,
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.Switch::class.java.name
                info.isCheckable = true
                info.isChecked = value
            }
        },
    )
}

/** Row with a switch, not bound to a [BooleanPreference]: tapping the row toggles it. */
fun PreferenceBinding.setupSwitch(
    title: String,
    summary: String?,
    checked: Boolean,
    enabled: Boolean = true,
    onToggle: (newValue: Boolean) -> Unit,
) {
    Title.text = title
    Value.text = summary
    Value.isVisible = summary != null
    val switch = root.findViewById<MyMaterialSwitch>(R.id.Switch) ?: inflateSwitch()
    switch.apply {
        isChecked = checked
        isEnabled = enabled
    }
    root.isEnabled = enabled
    root.setOnClickListener { onToggle(!checked) }
    ViewCompat.setAccessibilityDelegate(
        root,
        object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View,
                info: AccessibilityNodeInfoCompat,
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.Switch::class.java.name
                info.isCheckable = true
                info.isChecked = checked
            }
        },
    )
}

fun PreferenceBinding.setupPeriodicBackup(
    value: Boolean,
    context: Context,
    layoutInflater: LayoutInflater,
    enabled: Boolean,
    onSave: (newValue: Boolean) -> Unit,
) {
    Title.setText(R.string.backup_periodic)
    val enabledText = context.getString(R.string.enabled)
    val disabledText = context.getString(R.string.disabled)
    val text =
        if (enabled) {
            if (value) enabledText else disabledText
        } else context.getString(R.string.auto_backups_folder_set)
    Value.text = text
    root.isEnabled = enabled
    root.setOnClickListener {
        val layout =
            DialogPreferenceBooleanBinding.inflate(layoutInflater, null, false).apply {
                Title.setText(R.string.backup_periodic)
                Message.setText(R.string.backup_periodic_hint)
                if (value) {
                    EnabledButton.isChecked = true
                } else {
                    DisabledButton.isChecked = true
                }
            }
        val dialog = context.alertDialogBuilder().setView(layout.root).setCancelButton().show()
        layout.apply {
            EnabledButton.setOnClickListener {
                dialog.cancel()
                if (!value) {
                    onSave.invoke(true)
                }
            }
            DisabledButton.setOnClickListener {
                dialog.cancel()
                if (value) {
                    onSave.invoke(false)
                }
            }
        }
    }
}

fun PreferenceBinding.setupBackupPassword(
    preference: StringPreference,
    password: String,
    context: Context,
    layoutInflater: LayoutInflater,
    onSave: (newValue: String) -> Unit,
) {
    Title.setText(preference.titleResId!!)

    Value.transformationMethod =
        if (password != PASSWORD_EMPTY) PasswordTransformationMethod.getInstance() else null
    Value.text =
        if (password != PASSWORD_EMPTY) password else context.getText(R.string.tap_to_set_up)
    root.setOnClickListener {
        val layout = DialogTextInputBinding.inflate(layoutInflater, null, false)
        layout.InputText.apply {
            if (password != PASSWORD_EMPTY) {
                setText(password)
            }
            transformationMethod = PasswordTransformationMethod.getInstance()
        }
        layout.InputTextLayout.endIconMode = END_ICON_PASSWORD_TOGGLE
        layout.Message.apply {
            setText(R.string.backup_password_hint)
            visibility = View.VISIBLE
        }
        context
            .alertDialogBuilder()
            .setTitle(preference.titleResId)
            .setView(layout.root)
            .setPositiveButton(CommonsR.string.save) { dialog, _ ->
                dialog.cancel()
                val updatedPassword = layout.InputText.text.toString()
                onSave(updatedPassword)
            }
            .setCancelButton()
            .setNeutralButton(CommonsR.string.clear) { dialog, _ ->
                dialog.cancel()
                onSave(PASSWORD_EMPTY)
            }
            .showAndFocus(allowFullSize = true)
    }
}

fun PreferenceBinding.setupBackupsFolder(
    value: String,
    context: Context,
    chooseBackupFolder: () -> Unit,
    onDisable: () -> Unit,
) {
    Title.setText(R.string.auto_backups_folder)

    if (value == EMPTY_PATH) {
        Value.setText(R.string.tap_to_set_up)

        root.setOnClickListener { chooseBackupFolder() }
    } else {
        val uri = Uri.parse(value)
        val folder = context.getDocumentFolder(uri)
        if (folder != null && folder.exists()) {
            val path = context.toReadablePath(uri)
            Value.text = path
        } else Value.setText(R.string.cant_find_folder)

        root.setOnClickListener {
            MenuDialog(context)
                .add(CommonsR.string.clear) { onDisable() }
                .add(R.string.choose_another_folder) { chooseBackupFolder() }
                .show()
        }
    }
}

fun PreferenceSeekbarBinding.setup(
    value: Int,
    titleResId: Int,
    min: Int,
    max: Int,
    context: Context,
    enabled: Boolean = true,
    tooltipResId: Int? = null,
    onChange: (newValue: Int) -> Unit,
) {
    Title.apply {
        setText(titleResId)
        tooltipResId?.let { tooltipText = context.getString(tooltipResId) }
    }
    val valueInBoundaries = (if (value < min) min else if (value > max) max else value).toFloat()
    Slider.apply {
        isEnabled = enabled
        valueTo = max.toFloat()
        valueFrom = min.toFloat()
        this@apply.value = valueInBoundaries
        clearOnSliderTouchListeners()
        addOnSliderTouchListener(
            object : Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: Slider) {}

                override fun onStopTrackingTouch(slider: Slider) {
                    onChange(slider.value.toInt())
                }
            }
        )
        contentDescription = context.getString(titleResId)
    }
}

fun PreferenceSeekbarBinding.setupTextSizePreference(
    preference: FloatPreference,
    context: Context,
    value: Float = preference.value,
    tooltipResId: Int? = null,
    onChange: (newValue: Float) -> Unit,
) {
    setup(
        value.toInt(),
        preference.titleResId!!,
        preference.min.toInt(),
        preference.max.toInt(),
        context,
        tooltipResId = tooltipResId,
    ) { newValue ->
        onChange(newValue.toFloat())
    }
    PreviewText.apply {
        isVisible = false
        setTextSizeSp(value)
    }
    Slider.apply {
        addOnChangeListener { _, newValue, _ -> PreviewText.setTextSizeSp(newValue) }
        addOnSliderTouchListener(
            object : Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: Slider) {
                    PreviewText.isVisible = true
                }

                override fun onStopTrackingTouch(slider: Slider) {
                    PreviewText.isVisible = false
                }
            }
        )
    }
}
