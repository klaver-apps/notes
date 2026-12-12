package com.klaver.notes.presentation

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.ContextWrapper
import android.content.DialogInterface
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.Spannable
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.BackgroundColorSpan
import android.text.style.CharacterStyle
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.SuggestionSpan
import android.text.style.TypefaceSpan
import android.text.style.URLSpan
import android.text.style.UnderlineSpan
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.View.GONE
import android.view.View.VISIBLE
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowManager
import android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.view.menu.MenuBuilder
import androidx.appcompat.widget.AppCompatTextView
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.text.getSpans
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.forEach
import androidx.core.view.marginBottom
import androidx.core.view.marginTop
import androidx.core.view.setPadding
import androidx.core.view.updatePadding
import androidx.core.view.updatePaddingRelative
import androidx.core.widget.TextViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.attachFastScroller
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.klaver.commons.R as CommonsR
import com.klaver.commons.extensions.applyArdoiseStyle
import com.klaver.commons.extensions.getAlertDialogBuilder
import com.klaver.commons.views.ScrollThumbDrawable
import com.klaver.notes.R
import com.klaver.notes.data.imports.ImportProgress
import com.klaver.notes.data.imports.ImportStage
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Header
import com.klaver.notes.data.model.Item
import com.klaver.notes.data.model.NoteSection
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.darkVariantOf
import com.klaver.notes.data.model.findNextNotificationDate
import com.klaver.notes.data.model.haveAnyRepetition
import com.klaver.notes.databinding.DialogInputBinding
import com.klaver.notes.databinding.DialogProgressBinding
import com.klaver.notes.databinding.LabelBinding
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.view.misc.Progress
import com.klaver.notes.presentation.view.misc.StylableEditTextWithHistory
import com.klaver.notes.presentation.view.misc.highlightableview.HighlightSpan
import com.klaver.notes.presentation.view.misc.replaceTypedArrow
import com.klaver.notes.presentation.view.note.listitem.ListManager
import com.klaver.notes.presentation.view.note.listitem.adapter.ListItemVH
import com.klaver.notes.presentation.viewmodel.edit.EditActivityViewModel
import com.klaver.notes.presentation.viewmodel.main.fragment.LabelsViewModel
import com.klaver.notes.presentation.viewmodel.preference.DateFormat
import com.klaver.notes.presentation.viewmodel.preference.TimeFormat
import com.klaver.notes.presentation.viewmodel.preference.displayBodySize
import com.klaver.notes.presentation.viewmodel.preference.displayMetaSize
import com.klaver.notes.presentation.viewmodel.preference.systemTimeFormat
import com.klaver.notes.utils.backup.NotesAndAttachments
import com.klaver.notes.utils.changehistory.ChangeHistory
import com.klaver.notes.utils.changehistory.EditTextState
import com.klaver.notes.utils.changehistory.EditTextWithHistoryChange
import com.klaver.notes.utils.getUrl
import com.klaver.notes.utils.isSystemInDarkMode
import java.util.Date
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import me.zhanghai.android.fastscroll.FastScrollNestedScrollView
import me.zhanghai.android.fastscroll.FastScroller
import me.zhanghai.android.fastscroll.FastScrollerBuilder
import me.zhanghai.android.fastscroll.PopupStyles

/**
 * Replaces [before], the text of this editable, by [after] only where they differ (their common
 * start and end kept): the selection and the spans stay on the text around the difference
 * (sous-étape 27: a version of the note received from another device, shown in the editor). Returns
 * where the difference starts.
 */
fun Editable.replaceDifference(before: String, after: String): Int {
    val common = minOf(before.length, after.length)
    var start = 0
    while (start < common && before[start] == after[start]) start++
    var end = 0
    while (
        end < common - start && before[before.length - 1 - end] == after[after.length - 1 - end]
    ) {
        end++
    }
    replace(start, before.length - end, after, start, after.length - end)
    return start
}

/**
 * The formatting of [body] in this editable becomes [representations] (those of the note), the
 * other spans (selection, search, composition) kept.
 */
fun Editable.replaceFormatting(body: String, representations: List<SpanRepresentation>) {
    getSpans(0, length, CharacterStyle::class.java)
        .filter {
            it is StyleSpan || it is URLSpan || it is TypefaceSpan || it is StrikethroughSpan
        }
        .forEach(::removeSpan)
    val styled = body.applySpans(representations)
    styled.getSpans(0, styled.length, CharacterStyle::class.java).forEach { span ->
        val start = styled.getSpanStart(span).coerceIn(0, length)
        val end = styled.getSpanEnd(span).coerceIn(start, length)
        setSpan(span, start, end, styled.getSpanFlags(span))
    }
}

/**
 * For some reason, this method crashes sometimes with an IndexOutOfBoundsException that I've not
 * been able to replicate. When this happens, to prevent the entire app from crashing and becoming
 * unusable, the exception is suppressed.
 */
fun String.applySpans(representations: List<SpanRepresentation>): Editable {
    val editable = Editable.Factory.getInstance().newEditable(this)
    representations.forEach { (start, end, bold, link, linkData, italic, monospace, strikethrough)
        ->
        try {
            if (bold) {
                editable.setSpan(createBoldSpan(), start, end)
            }
            if (italic) {
                editable.setSpan(StyleSpan(Typeface.ITALIC), start, end)
            }
            if (link) {
                val url = linkData ?: getUrl(start, end)
                editable.setSpan(URLSpan(url), start, end)
            }
            if (monospace) {
                editable.setSpan(TypefaceSpan("monospace"), start, end)
            }
            if (strikethrough) {
                editable.setSpan(StrikethroughSpan(), start, end)
            }
        } catch (exception: Exception) {
            exception.printStackTrace()
        }
    }
    return editable
}

fun createBoldSpan() = StyleSpan(Typeface.BOLD, 700)

/**
 * Adjusts or removes spans based on the selection range.
 *
 * @param selectionStart the start index of the selection
 * @param selectionEnd the end index of the selection
 * @param spans the spans to take off the selection: by default all, except the highlights of a
 *   search in the note, which are not a formatting (only removed by the search itself, which keeps
 *   track of them)
 */
fun Editable.removeSelectionFromSpans(
    selectionStart: Int,
    selectionEnd: Int,
    spans: Collection<CharacterStyle> =
        getSpans(selectionStart, selectionEnd, CharacterStyle::class.java).filterNot {
            it is HighlightSpan
        },
) {
    for (span in spans) {
        val spanStart = getSpanStart(span)
        val spanEnd = getSpanEnd(span)

        when {
            // Case 1: Selection is exactly the span's range (remove entire span)
            selectionStart <= spanStart && selectionEnd >= spanEnd -> {
                removeSpan(span)
            }
            // Case 2: Selection is part of the span (split the span)
            selectionStart > spanStart && selectionEnd < spanEnd -> {
                // Remove the original span
                removeSpan(span)
                // Reapply two spans: the span itself for the part before the selection, and a copy
                // of it for the part after (a span is only once in a text: set again, the span
                // itself would be moved there, and the part before would lose its style)
                setSpan(span, spanStart, selectionStart, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                span.copyOrNull()?.let {
                    setSpan(it, selectionEnd, spanEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            // Case 3: Selection overlaps the start of the span (trim the span)
            selectionStart <= spanStart && selectionEnd < spanEnd -> {
                removeSpan(span)
                setSpan(span, selectionEnd, spanEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            // Case 4: Selection overlaps the end of the span (trim the span)
            else -> {
                removeSpan(span)
                setSpan(span, spanStart, selectionStart, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }
}

/**
 * A new span with the same style, for the styles of the editor; `null` for any other span (spell
 * checking, text being composed by the keyboard, highlight of a search: a copy would not be removed
 * with the search), only kept before the selection.
 */
private fun CharacterStyle.copyOrNull(): CharacterStyle? =
    when (javaClass) {
        StyleSpan::class.java ->
            (this as StyleSpan).let { StyleSpan(it.style, it.fontWeightAdjustment) }
        URLSpan::class.java -> URLSpan((this as URLSpan).url)
        TypefaceSpan::class.java ->
            (this as TypefaceSpan).let { span ->
                span.family?.let { TypefaceSpan(it) } ?: span.typeface?.let { TypefaceSpan(it) }
            }
        StrikethroughSpan::class.java -> StrikethroughSpan()
        UnderlineSpan::class.java -> UnderlineSpan()
        ForegroundColorSpan::class.java ->
            ForegroundColorSpan((this as ForegroundColorSpan).foregroundColor)
        BackgroundColorSpan::class.java ->
            BackgroundColorSpan((this as BackgroundColorSpan).backgroundColor)
        else -> null
    }

private fun Spannable.setSpan(span: Any, start: Int, end: Int) {
    if (end <= length) {
        setSpan(span, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    } else setSpan(span, start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}

fun EditText.setOnNextAction(onNext: () -> Unit) {
    setRawInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)

    setOnKeyListener { v, keyCode, event ->
        if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_ENTER) {
            onNext()
            return@setOnKeyListener true
        } else return@setOnKeyListener false
    }

    setOnEditorActionListener { v, actionId, event ->
        if (actionId == EditorInfo.IME_ACTION_NEXT) {
            onNext()
            return@setOnEditorActionListener true
        } else return@setOnEditorActionListener false
    }
}

fun Menu.add(
    title: Int,
    drawable: Int,
    showAsAction: Int = MenuItem.SHOW_AS_ACTION_IF_ROOM,
    groupId: Int = Menu.NONE,
    itemId: Int = Menu.NONE,
    order: Int = Menu.NONE,
    onClick: (item: MenuItem) -> Unit,
): MenuItem {
    val menuItem =
        add(groupId, itemId, order, title).setIcon(drawable).setOnMenuItemClickListener { item ->
            onClick(item)
            item.isChecked = true
            return@setOnMenuItemClickListener false
        }
    menuItem.setShowAsAction(showAsAction)
    return menuItem
}

/**
 * Tints the icons of a toolbar menu: the Ardoise symbols are white and take the colour of the
 * controls of the theme (colorControlNormal), or [color].
 */
/**
 * Shows the icons of the entries of the ⋮ menu, left of their words (AppCompat hides them by
 * default). The flag lives on the MenuBuilder of the toolbar.
 */
@SuppressLint("RestrictedApi")
fun Menu.showOptionalIcons() {
    (this as? MenuBuilder)?.setOptionalIconsVisible(true)
}

fun Menu.tintIcons(context: Context, @ColorInt color: Int? = null) {
    val tint = color ?: context.getColorFromAttr(androidx.appcompat.R.attr.colorControlNormal)
    forEach { item -> item.icon?.mutate()?.setTint(tint) }
}

fun ViewGroup.addIconButton(
    title: Int,
    drawable: Int,
    colorInt: Int,
    marginStart: Int = 10,
    onLongClick: View.OnLongClickListener? = null,
    onClick: View.OnClickListener? = null,
): ImageButton {
    val view =
        ImageButton(ContextThemeWrapper(context, R.style.AppTheme)).apply {
            setImageResource(drawable)
            val titleText = context.getString(title)
            contentDescription = titleText
            tooltipText = titleText
            val outValue = TypedValue()
            context.theme.resolveAttribute(android.R.attr.actionBarItemBackground, outValue, true)
            setBackgroundResource(outValue.resourceId)
            setOnLongClickListener(onLongClick)
            setOnClickListener(onClick)

            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            layoutParams =
                LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.MATCH_PARENT,
                    )
                    .apply { setMargins(marginStart.dp, marginTop, 0, marginBottom) }
            setPadding(8.dp)
            setControlsContrastColorForAllViews(colorInt)
        }
    addView(view)
    return view
}

fun TextView.displayFormattedTimestamp(
    timestamp: Long?,
    dateFormat: DateFormat,
    timeFormat: TimeFormat,
    prefixResId: Int? = null,
) {
    if ((dateFormat != DateFormat.NONE || timeFormat != TimeFormat.NONE) && timestamp != null) {
        visibility = View.VISIBLE
        text =
            "${prefixResId?.let { getString(it) } ?: ""} ${Date(timestamp).format(dateFormat, timeFormat)}"
                .trim()
    } else visibility = View.GONE
}

fun TextView.setTextSizeSp(textSizeSp: Float) {
    setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
}

val Int.dp: Int
    get() = (this * Resources.getSystem().displayMetrics.density + 0.5f).toInt()

val Float.dp: Int
    get() = (this * Resources.getSystem().displayMetrics.density + 0.5f).toInt()

/**
 * Creates a TextWatcher for an EditText that is part of a list. Everytime the text is changed, a
 * Change is added to the ChangeHistory.
 *
 * @param positionGetter Function to determine the current position of the EditText in the list
 *   (e.g. the current absoluteAdapterPosition when using RecyclerViewer.Adapter)
 * @param typedArrows whether the alias of an arrow typed becomes its arrow ([replaceTypedArrow]),
 *   as a change of its own
 * @param onTextChanged optional text change handler. Returns whether or not the original change
 *   should be ignored or not.
 */
fun EditText.createListTextWatcherWithHistory(
    listManager: ListManager,
    positionGetter: () -> Int,
    typedArrows: Boolean = false,
    onTextChanged: ((text: CharSequence, start: Int, count: Int) -> Boolean)? = null,
) =
    object : TextWatcher {
        private var ignoreOriginalChange: Boolean = false
        private lateinit var textBefore: Editable
        private var selectionBefore = Pair(-1, -1)

        /** The watcher replaces the alias of an arrow: its own change, which it tells itself. */
        private var replacingArrow = false

        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
            if (replacingArrow) return
            textBefore = text.clone()
            selectionBefore = Pair(selectionStart, selectionEnd)
        }

        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            if (replacingArrow) return
            ignoreOriginalChange = onTextChanged?.invoke(s!!, start, count) ?: false
        }

        override fun afterTextChanged(s: Editable?) {
            if (replacingArrow) return
            val textAfter = s!!.clone()
            if (textAfter.hasNotChanged(textBefore)) {
                return
            }
            if (!ignoreOriginalChange) {
                listManager.changeText(
                    positionGetter.invoke(),
                    EditTextState(textAfter, selectionStart),
                )
                if (typedArrows) replaceArrow(s)
            }
        }

        /** The alias typed becomes its arrow, a change of the item of its own. */
        private fun replaceArrow(text: Editable) {
            val cursorTyped = selectionStart
            replacingArrow = true
            val replaced =
                try {
                    replaceTypedArrow(
                        { textBefore },
                        selectionBefore.first,
                        selectionBefore.second,
                        text,
                    )
                } finally {
                    replacingArrow = false
                }
            if (replaced) {
                listManager.changeText(
                    positionGetter.invoke(),
                    EditTextState(text.clone(), selectionStart),
                    cursorBefore = cursorTyped,
                )
            }
        }
    }

/**
 * Creates the TextWatcher of a field of the editor: every change of its text is pushed to
 * [changeHistory], and given to [updateModel].
 *
 * @param typedArrows whether the alias of an arrow typed becomes its arrow ([replaceTypedArrow]),
 *   as a change of its own: "Undo" gives back the alias typed
 */
fun StylableEditTextWithHistory.createTextWatcherWithHistory(
    changeHistory: ChangeHistory,
    typedArrows: Boolean = false,
    onTextChanged: ((text: CharSequence, start: Int, count: Int) -> Unit)? = null,
    updateModel: (text: Editable) -> Unit,
) =
    object : TextWatcher {
        private lateinit var stateBefore: EditTextState
        private var selectionEndBefore = -1

        /** The watcher replaces the alias of an arrow: its own change, which it pushes itself. */
        private var replacingArrow = false

        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
            if (replacingArrow) return
            stateBefore = EditTextState(getTextClone(), selectionStart)
            selectionEndBefore = selectionEnd
        }

        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            if (replacingArrow) return
            onTextChanged?.invoke(s!!, start, count)
        }

        override fun afterTextChanged(s: Editable?) {
            if (replacingArrow) return
            val text = requireNotNull(s, { "afterTextChanged: Editable is null" })
            val textAfter = text.clone()
            if (textAfter.hasNotChanged(stateBefore.getEditableText())) {
                return
            }
            updateModel.invoke(textAfter)
            val stateAfter = EditTextState(textAfter, selectionStart)
            changeHistory.push(
                EditTextWithHistoryChange(
                    this@createTextWatcherWithHistory,
                    stateBefore,
                    stateAfter,
                    updateModel,
                )
            )
            if (typedArrows) replaceArrow(text, stateAfter)
        }

        /** The alias typed ([typed]) becomes its arrow, a change of the history of its own. */
        private fun replaceArrow(text: Editable, typed: EditTextState) {
            val field = this@createTextWatcherWithHistory
            replacingArrow = true
            val replaced =
                try {
                    field.replaceTypedArrow(
                        { stateBefore.getEditableText() },
                        stateBefore.cursorPos,
                        selectionEndBefore,
                        text,
                    )
                } finally {
                    replacingArrow = false
                }
            if (!replaced) return
            val textArrow = text.clone()
            updateModel.invoke(textArrow)
            changeHistory.push(
                EditTextWithHistoryChange(
                    field,
                    typed,
                    EditTextState(textArrow, field.selectionStart),
                    updateModel,
                )
            )
        }
    }

fun Editable.hasNotChanged(before: Editable): Boolean {
    return toString() == before.toString() && getSpans<SuggestionSpan>().isNotEmpty()
}

fun Editable.clone(): Editable = Editable.Factory.getInstance().newEditable(this)

fun View.getString(id: Int, vararg formatArgs: String): String {
    return context.resources.getString(id, *formatArgs)
}

fun View.getQuantityString(id: Int, quantity: Int, vararg formatArgs: Any): String {
    return context.getQuantityString(id, quantity, *formatArgs)
}

/** Message of notes hidden (`true`), or shown again (`false`). */
fun Boolean.hiddenToResId(): Int =
    if (this) R.plurals.hidden_selected_notes else R.plurals.shown_selected_notes

fun Folder.movedToResId(): Int {
    return when (this) {
        Folder.DELETED -> R.plurals.moved_to_bin_selected_notes
        Folder.ARCHIVED -> R.plurals.archived_selected_notes
        Folder.NOTES -> R.plurals.restored_selected_notes
    }
}

fun Context.showKeyboard(view: View) {
    ContextCompat.getSystemService(this, InputMethodManager::class.java)
        ?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
}

/** Runs [action] once the window of this view has the focus (immediately if it already has). */
fun View.doOnWindowFocus(action: () -> Unit) {
    if (hasWindowFocus()) {
        action()
        return
    }
    val observer = viewTreeObserver
    observer.addOnWindowFocusChangeListener(
        object : ViewTreeObserver.OnWindowFocusChangeListener {
            override fun onWindowFocusChanged(hasFocus: Boolean) {
                if (hasFocus) {
                    if (observer.isAlive) observer.removeOnWindowFocusChangeListener(this)
                    action()
                }
            }
        }
    )
}

fun Context.hideKeyboard(view: View) {
    ContextCompat.getSystemService(this, InputMethodManager::class.java)
        ?.hideSoftInputFromWindow(view.windowToken, 0)
}

inline fun LifecycleOwner.repeatOnLifecycleScope(
    state: Lifecycle.State = Lifecycle.State.STARTED,
    crossinline block: suspend CoroutineScope.() -> Unit,
) = lifecycleScope.launch { repeatOnLifecycle(state) { block() } }

inline fun <T> Flow<T>.collectIn(
    owner: LifecycleOwner,
    minActiveState: Lifecycle.State = Lifecycle.State.STARTED,
    crossinline action: suspend (value: T) -> Unit,
) {
    owner.lifecycleScope.launch {
        owner.repeatOnLifecycle(minActiveState) { collect { action(it) } }
    }
}

@JvmName("setupProgressDialogStateFlow")
fun StateFlow<out Progress?>.setupProgressDialog(activity: Activity) {
    setupProgressDialog(activity, activity.layoutInflater, activity as LifecycleOwner)
}

@JvmName("setupImportProgressDialogStateFlow")
fun StateFlow<out Progress?>.setupImportProgressDialog(fragment: Fragment) {
    setupProgressDialog(
        fragment.requireContext(),
        fragment.layoutInflater,
        fragment.viewLifecycleOwner,
    ) { context, binding, progress ->
        val importProgress = progress as ImportProgress
        val stageStr =
            context.getString(
                when (importProgress.stage) {
                    ImportStage.IMPORT_NOTES -> R.string.imported_notes
                    ImportStage.EXTRACT_FILES -> R.string.extracted_files
                    ImportStage.IMPORT_FILES -> R.string.imported_files
                }
            )
        binding.Count.text =
            "${context.getString(R.string.count, importProgress.current, importProgress.total)} $stageStr"
    }
}

private fun <T : Progress> StateFlow<T?>.setupProgressDialog(
    context: Context,
    layoutInflater: LayoutInflater,
    viewLifecycleOwner: LifecycleOwner,
    renderProgress: ((context: Context, binding: DialogProgressBinding, progress: T) -> Unit)? =
        null,
) {
    val dialogBinding = DialogProgressBinding.inflate(layoutInflater)
    val dialog =
        context.alertDialogBuilder().setView(dialogBinding.root).setCancelable(false).create()

    viewLifecycleOwner.repeatOnLifecycleScope {
        collect { progress ->
            if (progress == null) {
                dialog.dismiss()
                return@collect
            }
            dialog.setTitle(progress.titleId)
            if (progress.inProgress) {
                if (progress.indeterminate) {
                    dialogBinding.apply {
                        ProgressBar.isIndeterminate = true
                        Count.setText(R.string.calculating)
                    }
                } else {
                    dialogBinding.apply {
                        ProgressBar.apply {
                            isIndeterminate = false
                            max = progress.total
                            setProgressCompat(progress.current, true)
                        }
                        if (renderProgress == null) {
                            Count.text =
                                context.getString(
                                    R.string.count,
                                    progress.current,
                                    progress.total,
                                ) + (progress.countSuffix?.let { " $it" } ?: "")
                        } else renderProgress.invoke(context, this, progress)
                    }
                }
                dialog.show()
            } else dialog.dismiss()
        }
    }
}

fun Activity.checkNotificationPermission(
    requestCode: Int,
    alsoCheckAlarmPermission: Boolean = false,
    alarmPermissionResultLauncher: ActivityResultLauncher<Intent>? = null,
    onSuccess: () -> Unit,
) {
    val permission = Manifest.permission.POST_NOTIFICATIONS
    if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
        if (shouldShowRequestPermissionRationale(permission)) {
            this.alertDialogBuilder()
                .setMessage(R.string.please_grant_app_notification)
                .setCancelButton()
                .setPositiveButton(R.string.continue_) { _, _ ->
                    requestPermissions(arrayOf(permission), requestCode)
                }
                .show()
        } else requestPermissions(arrayOf(permission), requestCode)
    } else if (alsoCheckAlarmPermission)
        checkAlarmPermission(alarmPermissionResultLauncher, onSuccess)
    else onSuccess()
}

fun Activity.checkAlarmPermission(
    resultLauncher: ActivityResultLauncher<Intent>?,
    onSuccess: () -> Unit,
) {
    if (getSystemService<AlarmManager>()!!.canScheduleExactAlarms()) {
        onSuccess()
    } else {
        this.alertDialogBuilder()
            .setMessage(R.string.please_grant_app_alarm)
            .setCancelButton()
            .setPositiveButton(R.string.continue_) { _, _ ->
                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                intent.data = Uri.parse("package:$packageName")
                if (resultLauncher != null) {
                    resultLauncher.launch(intent)
                } else {
                    startActivity(intent)
                }
            }
            .show()
    }
}

fun Activity.setEnabledSecureFlag(enabled: Boolean) {
    if (enabled) {
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
}

fun Fragment.displayEditLabelDialog(
    oldValue: String,
    viewModel: LabelsViewModel,
    onUpdateLabel: ((oldLabel: String, newLabel: String) -> Unit)? = null,
) {
    requireContext().displayEditLabelDialog(oldValue, viewModel, layoutInflater, onUpdateLabel)
}

fun Activity.displayEditLabelDialog(
    oldValue: String,
    viewModel: EditActivityViewModel,
    onUpdateLabel: ((oldLabel: String, newLabel: String) -> Unit)? = null,
) {
    displayEditLabelDialog(oldValue, viewModel, layoutInflater, onUpdateLabel)
}

fun Context.displayEditLabelDialog(
    oldValue: String,
    viewModel: LabelsViewModel,
    layoutInflater: LayoutInflater,
    onUpdateLabel: ((oldLabel: String, newLabel: String) -> Unit)? = null,
) {
    displayEditLabelDialog(oldValue, viewModel::updateLabel, layoutInflater, onUpdateLabel)
}

fun Context.displayEditLabelDialog(
    oldValue: String,
    viewModel: EditActivityViewModel,
    layoutInflater: LayoutInflater,
    onUpdateLabel: ((oldLabel: String, newLabel: String) -> Unit)? = null,
) {
    displayEditLabelDialog(oldValue, viewModel::updateLabel, layoutInflater, onUpdateLabel)
}

fun Context.displayEditLabelDialog(
    oldValue: String,
    updateLabel: (oldValue: String, newValue: String, onComplete: (Boolean) -> Unit) -> Unit,
    layoutInflater: LayoutInflater,
    onUpdateLabel: ((oldLabel: String, newLabel: String) -> Unit)? = null,
) {
    val dialogBinding = DialogInputBinding.inflate(layoutInflater)
    dialogBinding.EditText.setText(oldValue)
    this.alertDialogBuilder()
        .setView(dialogBinding.root)
        .setTitle(R.string.edit_label)
        .setCancelButton()
        .setPositiveButton(CommonsR.string.save) { dialog, _ ->
            val value = dialogBinding.EditText.text.toString().trim()
            if (value.isNotEmpty()) {
                updateLabel(oldValue, value) { success ->
                    if (success) {
                        onUpdateLabel?.invoke(oldValue, value)
                        dialog.dismiss()
                    } else showToast(R.string.label_exists)
                }
            }
        }
        .showAndFocus(dialogBinding.EditText, allowFullSize = true) { positiveButton ->
            dialogBinding.EditText.doAfterTextChanged { text ->
                positiveButton.isEnabled = !text.isNullOrEmpty()
            }
            positiveButton.isEnabled = oldValue.isNotEmpty()
        }
}

fun Date.format(
    dateFormat: DateFormat = DateFormat.DD_MM_YY_GER,
    timeFormat: TimeFormat = TimeFormat.TWENTY_FOUR_H,
    ensureFullFormat: Boolean = false,
): String {
    val (effectiveDateFormat, effectiveTimeFormat) =
        if (ensureFullFormat && dateFormat != DateFormat.RELATIVE) {
            Pair(
                dateFormat.takeIf { it != DateFormat.NONE } ?: DateFormat.MEDIUM,
                timeFormat.takeIf { it != TimeFormat.NONE } ?: TimeFormat.TWENTY_FOUR_H,
            )
        } else Pair(dateFormat, timeFormat)
    if (effectiveDateFormat == DateFormat.NONE && effectiveTimeFormat == TimeFormat.NONE) {
        return ""
    }
    val datePart = effectiveDateFormat.format(this)
    val timePart = effectiveTimeFormat.format(this)

    return if (datePart.isNotEmpty() && timePart.isNotEmpty()) {
        "$datePart $timePart"
    } else {
        datePart + timePart
    }
}

/**
 * Removes the insets around a dialog of Commons (MaterialAlertDialogBuilder under the type
 * [AlertDialog.Builder] of getAlertDialogBuilder), vertically and optionally horizontally.
 */
fun AlertDialog.Builder.removeBackgroundInsets(horizontal: Boolean = false): AlertDialog.Builder =
    apply {
        (this as? MaterialAlertDialogBuilder)?.apply {
            setBackgroundInsetTop(0)
            setBackgroundInsetBottom(0)
            if (horizontal) {
                setBackgroundInsetStart(0)
                setBackgroundInsetEnd(0)
            }
        }
    }

fun AlertDialog.Builder.showAndFocus(
    viewToFocus: View? = null,
    selectAll: Boolean = false,
    allowFullSize: Boolean = false,
    onShowListener: DialogInterface.OnShowListener? = null,
    applyToPositiveButton: ((positiveButton: Button) -> Unit)? = null,
): AlertDialog {
    if (allowFullSize) {
        removeBackgroundInsets(horizontal = true)
    }
    return create().apply {
        viewToFocus?.requestFocus()
        if (viewToFocus is EditText) {
            if (selectAll) {
                viewToFocus.selectAll()
            }
            window?.setSoftInputMode(SOFT_INPUT_STATE_VISIBLE)
        }
        if (allowFullSize) {
            window?.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
            )
        }
        onShowListener?.let { setOnShowListener(it) }
        show()
        applyToPositiveButton?.let {
            getButton(AlertDialog.BUTTON_POSITIVE)?.let { positiveButton -> it(positiveButton) }
        }
    }
}

fun Context.getQuantityString(id: Int, quantity: Int, vararg formatArgs: Any): String {
    return resources.getQuantityString(id, quantity, quantity, *formatArgs)
}

fun Context.getQuantityStringPlain(id: Int, quantity: Int): String {
    return resources.getQuantityString(id, quantity)
}

@ColorInt
fun @receiver:ColorInt Int.withAlpha(alpha: Float): Int {
    return android.graphics.Color.argb(
        (255 * alpha).toInt(),
        android.graphics.Color.red(this),
        android.graphics.Color.green(this),
        android.graphics.Color.blue(this),
    )
}

/**
 * Opaque equivalent of this color at [alpha] over [background]. Needed by the Material progress
 * indicators: they draw each rounded end as a rect plus a circle that overlap, which shows up as a
 * darker half circle when the color is translucent.
 */
@ColorInt
fun @receiver:ColorInt Int.withAlphaOver(alpha: Float, @ColorInt background: Int): Int {
    return androidx.core.graphics.ColorUtils.compositeColors(withAlpha(alpha), background)
}

fun Context.getColorFromAttr(@AttrRes attr: Int): Int {
    val typedValue = TypedValue()
    val resolved = theme.resolveAttribute(attr, typedValue, true)
    if (!resolved) {
        throw IllegalArgumentException("Attribute not found in current theme")
    }
    return if (typedValue.resourceId != 0) {
        // It's a reference (@color/something), resolve it properly
        ContextCompat.getColor(this, typedValue.resourceId)
    } else {
        // It's a direct color value
        typedValue.data
    }
}

fun View.setControlsContrastColorForAllViews(
    @ColorInt backgroundColor: Int,
    overwriteBackground: Boolean = true,
) {
    val controlsColor = context.getContrastFontColor(backgroundColor)
    setControlsColorForAllViews(controlsColor, backgroundColor, overwriteBackground)
}

var counter = 0

fun View.setControlsColorForAllViews(
    @ColorInt controlsColor: Int,
    @ColorInt backgroundColor: Int,
    overwriteBackground: Boolean = true,
) {
    if (this is ViewGroup) {
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            child.setControlsColorForAllViews(
                controlsColor,
                backgroundColor,
                overwriteBackground,
            ) // Recursive call for nested layouts
        }
        if (this is MaterialCardView) {
            checkedIconTint = ColorStateList.valueOf(controlsColor)
            val colorStateList =
                ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(controlsColor, controlsColor.withAlpha(0.3f)),
                )
            setStrokeColor(colorStateList)
        }
        if (this is FastScrollNestedScrollView) {
            this.addFastScroll(context, controlsColor)
        }
    } else {
        val controlsStateList =
            ColorStateList(
                arrayOf(
                    intArrayOf(android.R.attr.state_enabled),
                    intArrayOf(-android.R.attr.state_enabled),
                ),
                intArrayOf(controlsColor, controlsColor.withAlpha(0.3f)),
            )
        if (this is Chip) {
            setTextColor(controlsStateList)
            setLinkTextColor(controlsStateList)
            val chipColor = backgroundColor.getSlightContrastColor()
            chipBackgroundColor = ColorStateList.valueOf(chipColor)
            chipIconTint = controlsStateList
            chipStrokeColor = controlsStateList
            closeIconTint = controlsStateList
            checkedIconTint = controlsStateList
            return
        }
        if (this is TextView) {
            setCompoundDrawableTint(controlsColor)
            setTextColor(controlsStateList)
            setLinkTextColor(controlsStateList)
            if (isTextSelectable || this is EditText) {
                val highlight = controlsColor.withAlpha(0.4f)
                setHintTextColor(highlight)
                highlightColor = highlight
                setSelectionHandleColor(controlsColor.withAlpha(0.8f))
            }
        }
        if (this is CompoundButton) {
            buttonTintList = controlsStateList
        }
        if (this is MaterialButton) {
            iconTint = controlsStateList
        }
        if (this is ImageButton) {
            imageTintList = controlsStateList
        }
        if (this is MaterialCheckBox) {
            buttonIconTintList = ColorStateList.valueOf(backgroundColor)
        }
        if (overwriteBackground) {
            backgroundTintList = ColorStateList.valueOf(controlsColor)
        }
    }
}

fun TextView.setSelectionHandleColor(@ColorInt color: Int) {
    try {
        textSelectHandleLeft?.withTint(color)?.let { setTextSelectHandleLeft(it) }
        textSelectHandleRight?.withTint(color)?.let { setTextSelectHandleRight(it) }
        textSelectHandle?.withTint(color)?.let { setTextSelectHandle(it) }
        textCursorDrawable?.let { DrawableCompat.setTint(it, color) }
    } catch (_: Exception) {}
}

/**
 * This uses light-graylisted Android APIs. Verified that it works in devices running APIs 21
 * and 28. Source: https://gist.github.com/carranca/7e3414622ad7fc6ef375c8cd8dc840c9
 */
private fun TextView.setSelectHandleColor(@ColorInt color: Int) {
    // Retrieve a reference to this text field's android.widget.Editor
    val editor = getEditor()

    handles.forEach {
        // Retrieve the field pointing to the drawable currently being used for the select handle
        val resourceField = TextView::class.java.getDeclaredField(it.resourceFieldName)
        resourceField.isAccessible = true

        // Retrieve the drawable resource from that field
        val drawableId = resourceField.getInt(this)
        val drawable = ContextCompat.getDrawable(context, drawableId)

        // Apply a filter on that drawable with the desired colour
        drawable?.setColorFilter(color, PorterDuff.Mode.SRC_IN)

        // Override the drawable being used by the Editor with our coloured drawable
        val selectHandleField = editor.javaClass.getDeclaredField(it.selectHandleFieldName)
        selectHandleField.isAccessible = true
        selectHandleField.set(editor, drawable)
    }
}

private class HandleDescriptor(val resourceFieldName: String, val selectHandleFieldName: String)

private val handles =
    arrayOf(
        HandleDescriptor(
            resourceFieldName = "mTextSelectHandleRes",
            selectHandleFieldName = "mSelectHandleCenter",
        ),
        HandleDescriptor(
            resourceFieldName = "mTextSelectHandleLeftRes",
            selectHandleFieldName = "mSelectHandleLeft",
        ),
        HandleDescriptor(
            resourceFieldName = "mTextSelectHandleRightRes",
            selectHandleFieldName = "mSelectHandleRight",
        ),
    )

private fun TextView.getEditor(): Any {
    val editorField = TextView::class.java.getDeclaredField("mEditor")
    editorField.isAccessible = true
    return editorField.get(this)
}

fun TextView.setCompoundDrawableTint(@ColorInt color: Int) {
    compoundDrawablesRelative.forEach { drawable ->
        drawable?.let { DrawableCompat.setTint(DrawableCompat.wrap(it), color) }
    }
    compoundDrawables.forEach { drawable ->
        drawable?.let { DrawableCompat.setTint(DrawableCompat.wrap(it), color) }
    }
    (background as? MaterialShapeDrawable)?.setStrokeTint(color)
}

fun Drawable.withTint(@ColorInt color: Int): Drawable {
    val oldDrawable = DrawableCompat.unwrap<Drawable>(this)
    val newDrawable = oldDrawable.constantState?.newDrawable()?.mutate() ?: oldDrawable.mutate()
    val wrappedDrawable = DrawableCompat.wrap(newDrawable)
    DrawableCompat.setTint(wrappedDrawable, color)
    return wrappedDrawable
}

/**
 * Text readable on a note colour: the Ardoise token `ink` of the light theme on a light note, the
 * one of the dark theme on a dark note, whatever the theme of the app.
 */
@ColorInt
fun Context.getContrastFontColor(@ColorInt backgroundColor: Int): Int =
    ardoiseInk(night = !backgroundColor.isLightColor())

private val ardoiseInkCache = mutableMapOf<Boolean, Int>()

@ColorInt
private fun Context.ardoiseInk(night: Boolean): Int =
    ardoiseInkCache.getOrPut(night) {
        val configuration =
            Configuration(resources.configuration).apply {
                uiMode =
                    (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                        if (night) Configuration.UI_MODE_NIGHT_YES
                        else Configuration.UI_MODE_NIGHT_NO
            }
        createConfigurationContext(configuration).getColor(CommonsR.color.ardoise_ink)
    }

fun @receiver:ColorInt Int.isLightColor() = ColorUtils.calculateLuminance(this) > 0.5

@ColorInt
fun @receiver:ColorInt Int.getSlightContrastColor(): Int {
    val overlayColor = if (this.isLightColor()) Color.BLACK else Color.WHITE
    // Composite black/white over the background color
    return ColorUtils.compositeColors(
        ColorUtils.setAlphaComponent(overlayColor, 15), // ~10% alpha
        this,
    )
}

/**
 * Ardoise dialog of Commons ([getAlertDialogBuilder]: theme materialAlertDialogTheme of
 * AppTheme.Ardoise) from an activity context (fragment, view, preference).
 */
fun Context.alertDialogBuilder(): AlertDialog.Builder =
    requireNotNull(findActivity()) { "Dialogs need an activity context" }.getAlertDialogBuilder()

internal tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

fun AlertDialog.Builder.setCancelButton(listener: DialogInterface.OnClickListener? = null) =
    setNegativeButton(CommonsR.string.cancel, listener)

fun Fragment.showDialog(
    messageResId: Int,
    positiveButtonTextResId: Int,
    onPositiveButtonClickListener: DialogInterface.OnClickListener,
    neutralButtonTextResId: Int? = null,
    onNeutralButtonClickListener: DialogInterface.OnClickListener? = null,
    fullSize: Boolean = false,
) =
    requireContext()
        .showDialog(
            messageResId,
            positiveButtonTextResId,
            onPositiveButtonClickListener,
            neutralButtonTextResId,
            onNeutralButtonClickListener,
            fullSize,
        )

fun Fragment.showDialog(
    message: String,
    positiveButtonTextResId: Int,
    onPositiveButtonClickListener: DialogInterface.OnClickListener,
    neutralButtonTextResId: Int? = null,
    onNeutralButtonClickListener: DialogInterface.OnClickListener? = null,
    fullSize: Boolean = false,
) =
    requireContext()
        .showDialog(
            message,
            positiveButtonTextResId,
            onPositiveButtonClickListener,
            neutralButtonTextResId,
            onNeutralButtonClickListener,
            fullSize,
        )

fun Context.showDialog(
    messageResId: Int,
    positiveButtonTextResId: Int,
    onPositiveButtonClickListener: DialogInterface.OnClickListener,
    neutralButtonTextResId: Int? = null,
    onNeutralButtonClickListener: DialogInterface.OnClickListener? = null,
    fullSize: Boolean = false,
) {
    this.alertDialogBuilder().apply {
        setMessage(messageResId)
        setPositiveButton(positiveButtonTextResId, onPositiveButtonClickListener)
        setCancelButton()
        neutralButtonTextResId?.let { setNeutralButton(it, onNeutralButtonClickListener) }
        if (fullSize) {
            showAndFocus(allowFullSize = true)
        } else {
            show()
        }
    }
}

fun Context.showDialog(
    message: String,
    positiveButtonTextResId: Int,
    onPositiveButtonClickListener: DialogInterface.OnClickListener,
    neutralButtonTextResId: Int? = null,
    onNeutralButtonClickListener: DialogInterface.OnClickListener? = null,
    fullSize: Boolean = false,
) {
    this.alertDialogBuilder().apply {
        setMessage(message)
        setPositiveButton(positiveButtonTextResId, onPositiveButtonClickListener)
        setCancelButton()
        neutralButtonTextResId?.let { setNeutralButton(it, onNeutralButtonClickListener) }
        if (fullSize) {
            showAndFocus(allowFullSize = true)
        } else {
            show()
        }
    }
}

fun Fragment.showToast(messageResId: Int) = requireContext().showToast(messageResId)

fun Context.showToast(messageResId: Int) =
    ContextCompat.getMainExecutor(this).execute {
        Toast.makeText(this, messageResId, Toast.LENGTH_LONG).show()
    }

fun Context.showToast(message: CharSequence) =
    ContextCompat.getMainExecutor(this).execute {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

fun View.showSnackbar(
    msgResId: Int,
    actionResId: Int? = null,
    onActionListener: View.OnClickListener? = null,
) = showSnackbar(getString(msgResId), actionResId, onActionListener = onActionListener)

/**
 * A snackbar of [message]; [maxLines] for a message longer than the two lines of a snackbar (the
 * result of an export and what it left out, in one message: never a toast over it).
 */
fun View.showSnackbar(
    message: String,
    actionResId: Int? = null,
    maxLines: Int? = null,
    onActionListener: View.OnClickListener? = null,
) =
    Snackbar.make(this, message, Snackbar.LENGTH_LONG)
        .apply {
            actionResId?.let { setAction(it, onActionListener) }
            maxLines?.let {
                view
                    .findViewById<TextView>(com.google.android.material.R.id.snackbar_text)
                    ?.maxLines = it
            }
            // Snackbar Ardoise de Commons (inverse-surface, radius-md)
            context.findActivity()?.let { applyArdoiseStyle(it) }
        }
        .show()

/** View above which an "Undo" snackbar is shown: the FAB of the main screen if it is visible. */
fun Activity.undoSnackbarAnchor(): View? = findViewById<View>(R.id.TakeNote)?.takeIf { it.isShown }

fun Context.restartApplication(
    fragmentIdToOpen: Int? = null,
    extra: Pair<String, Boolean>? = null,
) {
    //    val intent = packageManager.getLaunchIntentForPackage(packageName)
    //    val componentName = intent!!.component
    //    val mainIntent =
    //        Intent.makeRestartActivityTask(componentName).apply {
    //            fragmentIdToOpen?.let { putExtra(MainActivity.EXTRA_FRAGMENT_TO_OPEN, it) }
    //            extra?.let { (key, value) -> putExtra(key, value) }
    //        }
    //    mainIntent.setPackage(packageName)
    //    startActivity(mainIntent)
    //    Runtime.getRuntime().exit(0)

    val intent =
        Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            fragmentIdToOpen?.let { putExtra(MainActivity.EXTRA_FRAGMENT_TO_OPEN, it) }
            extra?.let { (key, value) -> putExtra(key, value) }
        }
    startActivity(intent)
}

/**
 * Resolves a stored note color to the color to render.
 *
 * Note colors are stored as light hex values. In dark mode their dark variant is returned (see
 * [darkVariantOf]), so that colored notes never show bright pastel surfaces on a dark screen.
 *
 * @param darkMode whether the dark variant should be used, defaults to the current night mode of
 *   this [Context].
 */
@ColorInt
fun Context.extractColor(color: String, darkMode: Boolean = isSystemInDarkMode()): Int {
    return when (color) {
        BaseNote.COLOR_DEFAULT ->
            return getColorFromAttr(com.google.android.material.R.attr.colorSurface)
        else -> {
            val lightColor = android.graphics.Color.parseColor(color)
            if (darkMode) darkVariantOf(color, lightColor) else lightColor
        }
    }
}

/**
 * Adds the discreet fast scroller (see [ScrollThumbDrawable]) in [colorInt], following this view
 * with [viewHelper] (the helper of the library for its type by default; the lists of notes and of
 * the list editor: [com.klaver.notes.presentation.view.misc.ListScrollHelper]). Called again when
 * the color changes: the existing thumb is recolored instead of stacking a new scroller.
 */
fun ViewGroup.addFastScroll(
    context: Context,
    @ColorInt colorInt: Int,
    viewHelper: FastScroller.ViewHelper? = null,
) {
    (getTag(R.id.fast_scroll_thumb) as? ScrollThumbDrawable)?.let {
        it.color = colorInt
        return
    }
    val thumb = ScrollThumbDrawable(context, colorInt)
    setTag(R.id.fast_scroll_thumb, thumb)
    FastScrollerBuilder(this)
        .apply { viewHelper?.let { setViewHelper(it) } }
        .setThumbDrawable(thumb)
        .apply {
            ContextCompat.getDrawable(context, R.drawable.scroll_track)?.let {
                setTrackDrawable(it)
            }
        }
        .setPadding(0, 0, 0, 0)
        .setPopupStyle(PopupStyles.MD2)
        .build()
}

/**
 * Adds the fast scroller of RecyclerView with the discreet thumb (see [ScrollThumbDrawable]), to
 * the list of labels: its rows all have the same height, the estimates of its layout manager hold.
 * The lists of notes, of cards of very different heights, have the one of the editor (see
 * [com.klaver.notes.presentation.view.misc.ListScrollHelper]).
 */
fun RecyclerView.addFastScroll() {
    fun thumb() = ScrollThumbDrawable(context).also { it.host = this }
    fun track() = ContextCompat.getDrawable(context, R.drawable.scroll_track)!!
    attachFastScroller(thumb(), track(), thumb(), track())
}

fun Window.setLightStatusAndNavBar(value: Boolean, view: View = decorView) {
    val windowInsetsControllerCompat = WindowInsetsControllerCompat(this, view)
    windowInsetsControllerCompat.isAppearanceLightStatusBars = value
    windowInsetsControllerCompat.isAppearanceLightNavigationBars = value
}

/**
 * Displays [labels] as small tonal tags.
 *
 * @param maxLabels maximum amount of tags displayed, the remaining labels are summarized as "+N".
 * @param onAdd if not null, a "+" tag is appended (e.g. to open the labels selection).
 */
fun ChipGroup.bindLabels(
    labels: List<String>,
    textSize: Float,
    paddingTop: Boolean,
    color: Int? = null,
    maxLabels: Int = Int.MAX_VALUE,
    large: Boolean = false,
    onAdd: (() -> Unit)? = null,
    onClick: ((tag: View, label: String) -> Unit)? = null,
    onLongClick: ((label: String) -> Unit)? = null,
) {
    if (labels.isEmpty() && onAdd == null) {
        visibility = View.GONE
        return
    }
    visibility = View.VISIBLE
    removeAllViews()
    updatePadding(top = if (paddingTop) 8.dp else 0)
    val inflater = LayoutInflater.from(context)
    val labelSize = if (large) textSize.displayBodySize - 2 else textSize.displayMetaSize
    val displayedLabels = labels.take(maxLabels)
    for (label in displayedLabels) {
        LabelBinding.inflate(inflater, this, true).root.apply {
            background = getTagDrawable(this@bindLabels.context, large)
            if (large) setTagPadding()
            setTextSizeSp(labelSize)
            text = label
            color?.let { setControlsContrastColorForAllViews(it) }
            onClick?.let { onTagClick -> setOnClickListener { tag -> onTagClick(tag, label) } }
            onLongClick?.let {
                setOnLongClickListener {
                    it(label)
                    true
                }
            }
        }
    }
    if (labels.size > displayedLabels.size) {
        LabelBinding.inflate(inflater, this, true).root.apply {
            setTextSizeSp(labelSize)
            text = "+${labels.size - displayedLabels.size}"
            contentDescription =
                context.getQuantityString(R.plurals.more_labels, labels.size - displayedLabels.size)
            color?.let { setControlsContrastColorForAllViews(it, overwriteBackground = false) }
            alpha = 0.72f
        }
    }
    onAdd?.let { onAddClick ->
        // Quieter than the labels: a dashed outline without fill, "+ Label" at a lower contrast.
        // The view's alpha keeps it quiet when the controls of the note are recolored later on
        LabelBinding.inflate(inflater, this, true).root.apply {
            background = getAddTagDrawable(this@bindLabels.context)
            if (large) setTagPadding()
            updatePaddingRelative(start = 6.dp, end = 10.dp)
            compoundDrawablePadding = 2.dp
            setTextSizeSp(labelSize - 1)
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.add_16, 0, 0, 0)
            TextViewCompat.setCompoundDrawableTintList(this, textColors)
            text = context.getString(R.string.add_label_short)
            contentDescription = context.getString(R.string.add_label)
            TooltipCompat.setTooltipText(this, contentDescription)
            color?.let { setControlsContrastColorForAllViews(it) }
            alpha = ADD_LABEL_ALPHA
            setOnClickListener { onAddClick() }
        }
    }
}

private const val ADD_LABEL_ALPHA = 0.7f

/**
 * Dashed outline of the "+ Label" tag. Drawn in white, it is tinted with the color of the text (see
 * [setControlsContrastColorForAllViews]), its own transparency is kept.
 */
private fun getAddTagDrawable(context: Context): GradientDrawable {
    val density = context.resources.displayMetrics.density
    return GradientDrawable().apply {
        cornerRadius = 8 * density
        setColor(Color.TRANSPARENT)
        setStroke(
            density.toInt().coerceAtLeast(1),
            Color.WHITE.withAlpha(0.5f),
            4 * density,
            3 * density,
        )
        setTintList(
            ColorStateList.valueOf(
                context.getColorFromAttr(com.google.android.material.R.attr.colorOnSurface)
            )
        )
    }
}

private fun TextView.setTagPadding() {
    minHeight = 32.dp
    updatePadding(left = 10.dp, right = 10.dp)
}

/** Tonal background of a label tag: the text color at low opacity, so it fits any note color. */
private fun getTagDrawable(context: Context, large: Boolean): MaterialShapeDrawable {
    val model = ShapeAppearanceModel.builder().setAllCornerSizes(8.dp.toFloat()).build()
    val onSurface = context.getColorFromAttr(com.google.android.material.R.attr.colorOnSurface)
    return MaterialShapeDrawable(model).apply {
        fillColor = ColorStateList.valueOf(onSurface.withAlpha(0.1f))
    }
}

/** Displays the next (or most recent) reminder of [baseNote] in the metadata row of a card. */
fun TextView.setupReminderMeta(baseNote: BaseNote, dateFormat: DateFormat, timeFormat: TimeFormat) {
    val now = Date(System.currentTimeMillis())
    val mostRecentNotificationDate =
        baseNote.reminders.findNextNotificationDate()
            ?: baseNote.reminders.maxOfOrNull { it.dateTime }
    if (mostRecentNotificationDate == null) {
        visibility = GONE
        return
    }
    visibility = VISIBLE
    // Format of the phone (language, 12 / 24 h) when the cards show no date
    val effectiveTimeFormat =
        if (timeFormat == TimeFormat.NONE) context.systemTimeFormat() else timeFormat
    text =
        mostRecentNotificationDate.format(dateFormat, effectiveTimeFormat, ensureFullFormat = true)
    contentDescription = context.getString(R.string.reminder_on, text)
    setCompoundDrawablesRelativeWithIntrinsicBounds(
        R.drawable.notifications_16,
        0,
        if (baseNote.reminders.haveAnyRepetition()) R.drawable.repetition_16 else 0,
        0,
    )
    val isElapsed = mostRecentNotificationDate < now
    paintFlags =
        if (isElapsed) paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        else paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
}

fun RecyclerView.initListView(context: Context) {
    setHasFixedSize(true)
    layoutManager = LinearLayoutManager(context)
    addItemDecoration(DividerItemDecoration(context, RecyclerView.VERTICAL))
    setPadding(0, 0, 0, 0)
}

val RecyclerView.focusedViewHolder
    get() = focusedChild?.let { view ->
        val position = getChildAdapterPosition(view)
        if (position == RecyclerView.NO_POSITION) {
            null
        } else {
            findViewHolderForAdapterPosition(position)
        }
    }

fun RecyclerView.showKeyboardOnFocusedItem() {
    (focusedViewHolder as? ListItemVH)?.let {
        it.binding.root.context?.showKeyboard(it.binding.EditText)
    }
}

fun RecyclerView.hideKeyboardOnFocusedItem() {
    (focusedViewHolder as? ListItemVH)?.let {
        it.binding.root.context?.hideKeyboard(it.binding.EditText)
    }
}

fun MaterialAutoCompleteTextView.select(value: CharSequence) {
    setText(value, false)
}

fun Context.createTextView(textResId: Int, padding: Int = 16.dp): TextView {
    return AppCompatTextView(this).apply {
        setText(textResId)
        TextViewCompat.setTextAppearance(
            this,
            android.R.style.TextAppearance_Material_DialogWindowTitle,
        )
        updatePadding(padding, padding, padding, padding)
        maxLines = Integer.MAX_VALUE
        ellipsize = null
    }
}

fun Chip.setupReminderChip(
    baseNote: BaseNote,
    dateFormat: DateFormat,
    timeFormat: TimeFormat,
    textSize: Float? = null,
) {
    val now = Date(System.currentTimeMillis())
    val mostRecentNotificationDate =
        baseNote.reminders.findNextNotificationDate()
            ?: baseNote.reminders.maxOfOrNull { it.dateTime }
    if (mostRecentNotificationDate == null) {
        this.visibility = GONE
        return
    }
    this.apply {
        visibility = VISIBLE
        // Format of the phone (language, 12 / 24 h) when the cards show no date
        val effectiveTimeFormat =
            if (timeFormat == TimeFormat.NONE) context.systemTimeFormat() else timeFormat
        text =
            mostRecentNotificationDate.format(
                dateFormat,
                effectiveTimeFormat,
                ensureFullFormat = true,
            )
        textSize?.let {
            setTextSizeSp(it)
            chipIconSize =
                TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_SP,
                    it + 4,
                    resources.displayMetrics,
                )
        }
        setCloseIconVisible(baseNote.reminders.haveAnyRepetition())
        val isElapsed = mostRecentNotificationDate < now
        alpha = if (isElapsed) 0.5f else 1.0f
        paintFlags =
            if (isElapsed) paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            else paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
    }
}

fun Context.exportedText(notesAndAttachments: NotesAndAttachments) =
    "${getString(R.string.exported)} ${notesAndAttachments.first} ${if(notesAndAttachments.first == 1) getString(R.string.note) else getString(CommonsR.string.notes)} (${notesAndAttachments.second} ${getQuantityString(R.plurals.attachments, notesAndAttachments.second)})"

/**
 * The notes of [list] (in the order of the database) with the headers of their sections: "Pinned"
 * and "Others" when active notes are pinned, "Archived" above the archived notes (the view of a
 * label shows both). The headers carry their [NoteSection], which places them in the sorted list of
 * [com.klaver.notes.presentation.view.main.BaseNoteAdapter].
 *
 * @param othersInfo displayed next to the "Others" header, for example the current sort.
 */
fun Context.createItemsFromNotes(list: List<BaseNote>, othersInfo: String? = null): List<Item> {
    if (list.isEmpty()) {
        return list
    }
    val sections = list.groupBy { NoteSection.of(it) }
    val pinned = sections[NoteSection.PINNED].orEmpty()
    val others = sections[NoteSection.OTHERS].orEmpty()
    val archived = sections[NoteSection.ARCHIVED].orEmpty()
    return buildList {
        if (pinned.isNotEmpty()) {
            add(Header(getString(R.string.pinned), R.drawable.pin, NoteSection.PINNED))
            addAll(pinned)
            if (others.isNotEmpty()) {
                add(
                    Header(
                        othersInfo?.let {
                            getString(R.string.header_with_info, getString(R.string.others), it)
                        } ?: getString(R.string.others),
                        R.drawable.notebook,
                        NoteSection.OTHERS,
                    )
                )
            }
        }
        addAll(others)
        if (archived.isNotEmpty()) {
            add(Header(getString(R.string.archived), section = NoteSection.ARCHIVED))
            addAll(archived)
        }
    }
}
