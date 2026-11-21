package com.klaver.notes.presentation.view.main

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View.GONE
import android.view.View.VISIBLE
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.google.android.material.R as MaterialR
import com.google.android.material.card.MaterialCardView
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.FileAttachment
import com.klaver.notes.data.model.ListItem
import com.klaver.notes.data.model.SpanRepresentation
import com.klaver.notes.data.model.Type
import com.klaver.notes.databinding.RecyclerBaseNoteBinding
import com.klaver.notes.presentation.applySpans
import com.klaver.notes.presentation.bindLabels
import com.klaver.notes.presentation.displayFormattedTimestamp
import com.klaver.notes.presentation.dp
import com.klaver.notes.presentation.extractColor
import com.klaver.notes.presentation.getColorFromAttr
import com.klaver.notes.presentation.getContrastFontColor
import com.klaver.notes.presentation.getQuantityString
import com.klaver.notes.presentation.setCompoundDrawableTint
import com.klaver.notes.presentation.setControlsContrastColorForAllViews
import com.klaver.notes.presentation.setTextSizeSp
import com.klaver.notes.presentation.setupReminderMeta
import com.klaver.notes.presentation.view.misc.ItemListener
import com.klaver.notes.presentation.view.misc.highlightableview.HighlightableTextView
import com.klaver.notes.presentation.view.misc.highlightableview.SEARCH_SNIPPET_ITEM_LINES
import com.klaver.notes.presentation.view.note.listitem.init
import com.klaver.notes.presentation.viewmodel.preference.DateFormat
import com.klaver.notes.presentation.viewmodel.preference.NotesSortBy
import com.klaver.notes.presentation.viewmodel.preference.TimeFormat
import com.klaver.notes.presentation.viewmodel.preference.displayBodySize
import com.klaver.notes.presentation.viewmodel.preference.displayMetaSize
import com.klaver.notes.presentation.viewmodel.preference.displayTitleSize
import com.klaver.notes.presentation.withAlpha
import com.klaver.notes.presentation.withAlphaOver
import com.klaver.notes.utils.attachmentFileOrNull
import java.io.File

data class BaseNoteVHPreferences(
    val textSize: Float,
    val maxItems: Int,
    val maxLines: Int,
    val maxTitleLines: Int,
    val hideLabels: Boolean,
    val hideImages: Boolean,
    val sortedBy: NotesSortBy,
    /** Whether the creation/modification date is displayed in the metadata row of the card. */
    val showDate: Boolean = false,
)

/**
 * A note card. Its display settings and its listener are given again each time it is bound
 * ([attach]): a card created for a screen is reused by another one (the pool of cards shared by the
 * screens of the notes, see [com.klaver.notes.presentation.activity.main.MainActivity]).
 */
class BaseNoteVH(
    private val binding: RecyclerBaseNoteBinding,
    private var dateFormat: DateFormat,
    private var timeFormat: TimeFormat,
    private var preferences: BaseNoteVHPreferences,
    private var listener: ItemListener?,
) : RecyclerView.ViewHolder(binding.root) {

    private var searchKeyword: String = ""

    fun setSearchKeyword(keyword: String) {
        this.searchKeyword = keyword
    }

    init {
        applyPreferences()
        binding.apply {
            root.setOnClickListener { listener?.onClick(absoluteAdapterPosition) }

            root.setOnLongClickListener {
                listener?.onLongClick(absoluteAdapterPosition)
                return@setOnLongClickListener true
            }

            ReminderMeta.setOnClickListener { listener?.onReminderClick(absoluteAdapterPosition) }
            ReminderMeta.setOnLongClickListener {
                listener?.onLongClick(absoluteAdapterPosition)
                return@setOnLongClickListener true
            }
        }
    }

    /**
     * The card is displayed by the screen of [listener], with its display settings: those of the
     * screen that created it may differ (changed in the settings since).
     */
    fun attach(
        dateFormat: DateFormat,
        timeFormat: TimeFormat,
        preferences: BaseNoteVHPreferences,
        listener: ItemListener,
    ) {
        this.dateFormat = dateFormat
        this.timeFormat = timeFormat
        this.listener = listener
        if (preferences != this.preferences) {
            this.preferences = preferences
            applyPreferences()
        }
    }

    /** The card waits in the pool: it no longer holds the screen that displayed it. */
    fun detach() {
        listener = null
    }

    private fun applyPreferences() {
        binding.apply {
            val titleTextSize = preferences.textSize.displayTitleSize
            val bodyTextSize = preferences.textSize.displayBodySize
            Title.setTextSizeSp(titleTextSize)
            Note.setTextSizeSp(bodyTextSize)
            val metaTextSize = preferences.textSize.displayMetaSize
            listOf(Date, ReminderMeta, FilesMeta, ItemsRemaining, ListProgressText).forEach {
                it.setTextSizeSp(metaTextSize)
            }

            Title.maxLines = preferences.maxTitleLines
            Note.maxLines = preferences.maxLines
        }
    }

    /**
     * @param selectionActive whether notes are currently being selected: not selected cards are
     *   then dimmed to highlight the selection.
     */
    fun updateCheck(checked: Boolean, color: String, selectionActive: Boolean = checked) {
        binding.root.apply {
            // Ardoise : cartes sans bordure ; contour d'accent à la sélection, bord surface-edge
            // (visible
            // seulement en contraste élevé) sinon
            strokeWidth =
                if (checked) 2.dp
                else context.resources.getDimensionPixelSize(CommonsR.dimen.ardoise_line_width)
            isChecked = checked
            alpha = if (selectionActive && !checked) ALPHA_NOT_SELECTED else 1f
            stateDescription(checked)
        }
    }

    private fun MaterialCardView.stateDescription(checked: Boolean) {
        ViewCompat.setStateDescription(
            this,
            if (checked) context.getString(R.string.selected) else null,
        )
    }

    fun bind(
        baseNote: BaseNote,
        imageRoot: File?,
        checked: Boolean,
        sortBy: NotesSortBy,
        selectionActive: Boolean = checked,
    ) {
        updateCheck(checked, baseNote.color, selectionActive)

        when (baseNote.type) {
            // (the card of a document, with its first page, comes with their tab)
            Type.NOTE,
            Type.DOCUMENT -> bindNote(baseNote, searchKeyword)
            Type.LIST -> bindList(baseNote, searchKeyword)
        }
        val (date, datePrefixResId) =
            when (sortBy) {
                NotesSortBy.CREATION_DATE -> Pair(baseNote.timestamp, R.string.creation_date)
                NotesSortBy.MODIFIED_DATE ->
                    Pair(baseNote.modifiedTimestamp, R.string.modified_date)
                else -> Pair(null, null)
            }
        binding.Date.apply {
            if (preferences.showDate) {
                displayFormattedTimestamp(date, dateFormat, timeFormat, datePrefixResId)
            } else visibility = GONE
        }

        setImages(baseNote.images, imageRoot)
        setFiles(baseNote.files)

        binding.Title.apply {
            isVisible = baseNote.title.isNotEmpty()
            if (searchKeyword.isNotBlank()) {
                val snippet = extractSearchSnippet(baseNote.title, searchKeyword)
                if (snippet != null) {
                    showSearchSnippet(snippet)
                } else text = baseNote.title
            } else text = baseNote.title

            setCompoundDrawablesRelative(
                if (baseNote.type == Type.LIST && preferences.maxItems < 1)
                    context.smallIcon(CommonsR.drawable.ardoise_ic_checklist)
                else null,
                null,
                null,
                null,
            )
        }
        // The content directly follows the title, otherwise it starts at the top of the card
        val contentPaddingTop = if (binding.Title.isVisible) 4.dp else 12.dp
        binding.Note.updatePadding(top = contentPaddingTop)
        binding.LinearLayout.updatePadding(top = contentPaddingTop + 2.dp)

        if (preferences.hideLabels) {
            binding.LabelGroup.visibility = GONE
        } else {
            binding.LabelGroup.bindLabels(
                baseNote.labels,
                preferences.textSize,
                paddingTop = true,
                maxLabels = MAX_LABELS_IN_CARD,
            )
        }

        if (baseNote.isEmpty()) {
            binding.Title.apply {
                setText(baseNote.getEmptyMessage())
                isVisible = true
            }
        }
        binding.ReminderMeta.setupReminderMeta(baseNote, dateFormat, timeFormat)
        binding.MetaLayout.isVisible = binding.MetaLayout.children.any { it.visibility == VISIBLE }
        setColor(baseNote.color)
    }

    private fun bindNote(baseNote: BaseNote, keyword: String) {
        binding.LinearLayout.visibility = GONE
        binding.ListProgressLayout.visibility = GONE
        if (keyword.isBlank()) {
            bindNote(baseNote.body, baseNote.spans, baseNote.title.isEmpty())
            return
        }
        binding.Note.apply {
            val snippet = extractSearchSnippet(baseNote.body, keyword)
            if (snippet == null) {
                bindNote(baseNote.body, baseNote.spans, baseNote.title.isEmpty())
            } else {
                showSearchSnippet(snippet)
            }
        }
    }

    private fun bindNote(body: String, spans: List<SpanRepresentation>, isTitleEmpty: Boolean) {
        binding.Note.apply {
            text = body.applySpans(spans)
            if (preferences.maxLines < 1) {
                isVisible = isTitleEmpty
                maxLines = if (isTitleEmpty) 1 else preferences.maxLines
            } else {
                isVisible = body.isNotEmpty()
            }
        }
    }

    /** Shows a snippet of ListItems around the ListItem that contains keyword */
    private fun LinearLayout.bindListSearch(
        initializedItems: List<ListItem>,
        keyword: String,
        isTitleEmpty: Boolean,
    ) {
        binding.LinearLayout.visibility = VISIBLE
        val keywordItemIdx = initializedItems.indexOfFirst {
            it.body.contains(keyword, ignoreCase = true)
        }
        if (keywordItemIdx == -1) {
            return bindList(initializedItems, isTitleEmpty, preferences.textSize.displayBodySize)
        }
        val listItemViews = children.filterIsInstance(HighlightableTextView::class.java).toList()
        listItemViews.forEach { it.visibility = GONE }
        val startItemIdx = (keywordItemIdx - SEARCH_SNIPPET_ITEM_LINES).coerceAtLeast(0)
        val endItemIdx =
            (keywordItemIdx + SEARCH_SNIPPET_ITEM_LINES).coerceAtMost(initializedItems.lastIndex)
        (startItemIdx..endItemIdx).forEachIndexed { viewIdx, itemIdx ->
            listItemViews[viewIdx].apply {
                val item = initializedItems[itemIdx]
                text = item.body
                if (itemIdx == keywordItemIdx) {
                    highlight(keyword)
                }
                handleChecked(this, item)
                visibility = VISIBLE
                updateLayoutParams<LinearLayout.LayoutParams> {
                    marginStart = if (item.isChild) 20.dp else 0
                }
            }
        }
        bindItemsRemaining(initializedItems.size, endItemIdx - startItemIdx + 1)
    }

    private fun bindList(baseNote: BaseNote, keyword: String) {
        binding.Note.visibility = GONE
        val initializedItems = baseNote.items.init()
        if (baseNote.items.isEmpty()) {
            binding.LinearLayout.visibility = GONE
            return
        }
        bindListProgress(initializedItems)
        if (keyword.isBlank()) {
            bindList(
                initializedItems,
                baseNote.title.isEmpty(),
                preferences.textSize.displayBodySize,
            )
            return
        }
        binding.LinearLayout.bindListSearch(initializedItems, keyword, baseNote.title.isEmpty())
    }

    private fun bindItemsRemaining(totalItems: Int, displayedItems: Int) {
        if (displayedItems > 0 && totalItems > displayedItems) {
            binding.ItemsRemaining.apply {
                visibility = VISIBLE
                text = getQuantityString(R.plurals.more_items, totalItems - displayedItems)
            }
        } else binding.ItemsRemaining.visibility = GONE
    }

    private fun bindListProgress(items: List<ListItem>) {
        binding.apply {
            if (items.isEmpty()) {
                ListProgressLayout.visibility = GONE
                return
            }
            ListProgressLayout.visibility = VISIBLE
            val checked = items.count { it.checked }
            ListProgress.max = items.size
            ListProgress.setProgressCompat(checked, false)
            ListProgressText.text = "$checked/${items.size}"
            ListProgressText.contentDescription =
                root.context.getString(R.string.checked_items_progress, checked, items.size)
        }
    }

    private fun bindList(initializedItems: List<ListItem>, isTitleEmpty: Boolean, textSize: Float) {
        binding.apply {
            bindItemsRemaining(initializedItems.size, preferences.maxItems)
            if (initializedItems.isEmpty()) {
                LinearLayout.visibility = GONE
            } else {
                LinearLayout.visibility = VISIBLE
                val forceShowFirstItem = preferences.maxItems < 1 && isTitleEmpty
                val filteredList =
                    initializedItems.take(if (forceShowFirstItem) 1 else preferences.maxItems)
                LinearLayout.children
                    .filterIsInstance(HighlightableTextView::class.java)
                    .forEachIndexed { index, view ->
                        if (index < filteredList.size) {
                            val item = filteredList[index]
                            view.apply {
                                text = item.body
                                handleChecked(this, item)
                                visibility = VISIBLE
                                updateLayoutParams<LinearLayout.LayoutParams> {
                                    marginStart = if (item.isChild) 20.dp else 0
                                }
                                setTextSizeSp(textSize)
                            }
                        } else view.visibility = GONE
                    }
            }
        }
    }

    private fun setColor(color: String) {
        binding.root.apply {
            val colorInt =
                if (color == BaseNote.COLOR_DEFAULT) {
                    context.getColorFromAttr(MaterialR.attr.colorSurfaceContainerLow)
                } else context.extractColor(color)
            setCardBackgroundColor(colorInt)
            setControlsContrastColorForAllViews(colorInt)

            val controlsColor = context.getContrastFontColor(colorInt)
            val primary = context.getColorFromAttr(androidx.appcompat.R.attr.colorPrimary)
            // Selection: primary outline + check mark, otherwise a discrete outline
            setStrokeColor(
                ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(primary, context.getColorFromAttr(CommonsR.attr.ardoiseSurfaceEdge)),
                )
            )
            checkedIconTint = ColorStateList.valueOf(primary)
            // Metadata is secondary information
            val secondaryColor = controlsColor.withAlpha(SECONDARY_ALPHA)
            listOf(binding.Date, binding.ReminderMeta, binding.FilesMeta, binding.ItemsRemaining)
                .forEach {
                    it.setTextColor(secondaryColor)
                    it.setCompoundDrawableTint(secondaryColor)
                }
            binding.ListProgressText.setTextColor(secondaryColor)
            binding.ListProgress.apply {
                setIndicatorColor(
                    if (color == BaseNote.COLOR_DEFAULT) primary
                    else controlsColor.withAlphaOver(0.75f, colorInt)
                )
                trackColor = controlsColor.withAlphaOver(0.14f, colorInt)
            }
            // The image count badge is always displayed on a dark background
            binding.ImageViewMore.apply {
                setTextColor(android.graphics.Color.WHITE)
                setCompoundDrawableTint(android.graphics.Color.WHITE)
                backgroundTintList = null
            }
            binding.Message.imageTintList = ColorStateList.valueOf(secondaryColor)
            binding.Message.backgroundTintList = null
        }
    }

    private fun setImages(images: List<FileAttachment>, mediaRoot: File?) {
        binding.apply {
            if (images.isNotEmpty() && !preferences.hideImages) {
                ImageLayout.visibility = VISIBLE
                val image = images[0]
                val file = mediaRoot?.attachmentFileOrNull(image.localName)
                if (file?.exists() == true) {
                    ImageView.visibility = VISIBLE
                    Message.visibility = GONE
                    Glide.with(ImageView.context)
                        .load(file)
                        .centerCrop()
                        .transition(DrawableTransitionOptions.withCrossFade())
                        .diskCacheStrategy(DiskCacheStrategy.NONE)
                        .listener(
                            object : RequestListener<Drawable> {

                                override fun onLoadFailed(
                                    e: GlideException?,
                                    model: Any?,
                                    target: Target<Drawable>?,
                                    isFirstResource: Boolean,
                                ): Boolean {
                                    Message.visibility = VISIBLE
                                    ImageView.visibility = GONE
                                    return false
                                }

                                override fun onResourceReady(
                                    resource: Drawable?,
                                    model: Any?,
                                    target: Target<Drawable>?,
                                    dataSource: DataSource?,
                                    isFirstResource: Boolean,
                                ): Boolean {
                                    return false
                                }
                            }
                        )
                        .into(ImageView)
                } else {
                    Glide.with(ImageView.context).clear(ImageView)
                    ImageView.visibility = GONE
                    Message.visibility = VISIBLE
                }
                if (images.size > 1) {
                    ImageViewMore.apply {
                        text = images.size.toString()
                        contentDescription = getQuantityString(R.plurals.images_count, images.size)
                        visibility = VISIBLE
                    }
                } else {
                    ImageViewMore.visibility = GONE
                }
            } else {
                ImageLayout.visibility = GONE
                Message.visibility = GONE
                ImageViewMore.visibility = GONE
                ImageView.visibility = GONE
                Glide.with(ImageView.context).clear(ImageView)
            }
        }
    }

    private fun setFiles(files: List<FileAttachment>) {
        binding.FilesMeta.apply {
            if (files.isNotEmpty()) {
                visibility = VISIBLE
                text = files.size.toString()
                contentDescription = getQuantityString(R.plurals.attachments_count, files.size)
            } else visibility = GONE
        }
    }

    private fun shouldOnlyDisplayTitle(baseNote: BaseNote) =
        when (baseNote.type) {
            Type.NOTE,
            Type.DOCUMENT -> preferences.maxLines < 1
            Type.LIST -> preferences.maxItems < 1
        }

    private fun BaseNote.isEmpty() =
        title.isBlank() && hasNoContents() && images.isEmpty() && pages.isEmpty()

    private fun BaseNote.hasNoContents() = body.isEmpty() && items.isEmpty()

    private fun BaseNote.getEmptyMessage() =
        when (type) {
            Type.NOTE,
            Type.DOCUMENT -> R.string.empty_note
            Type.LIST -> R.string.empty_list
        }

    private fun handleChecked(textView: TextView, item: ListItem) {
        val checked = item.checked
        // A task is shown in progress while one of its subtasks is
        val inProgress = item.shownInProgressSince != null
        textView.apply {
            setCompoundDrawablesRelative(
                context.smallIcon(
                    when {
                        checked -> CommonsR.drawable.ardoise_ic_check_box
                        inProgress -> R.drawable.ardoise_ic_check_box_in_progress
                        else -> CommonsR.drawable.ardoise_ic_check_box_outline_blank
                    }
                ),
                null,
                null,
                null,
            )
            TextViewCompat.setCompoundDrawableTintList(this, textColors)
            paintFlags =
                if (checked) paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                else paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            alpha = if (checked) CHECKED_ITEM_ALPHA else 1f
            typeface =
                Typeface.create(
                    typeface,
                    if (inProgress) IN_PROGRESS_WEIGHT else NORMAL_WEIGHT,
                    false,
                )
            contentDescription =
                context.getString(
                    when {
                        checked -> R.string.item_checked_description
                        inProgress -> R.string.item_in_progress_description
                        else -> R.string.item_unchecked_description
                    },
                    text,
                )
        }
    }

    companion object {
        /** Weights of the text of an item, in progress or not. */
        private const val IN_PROGRESS_WEIGHT = 600
        private const val NORMAL_WEIGHT = 400

        private const val MAX_LABELS_IN_CARD = 2
        private const val ALPHA_NOT_SELECTED = 0.6f
        private const val CHECKED_ITEM_ALPHA = 0.6f
        private const val SECONDARY_ALPHA = 0.72f
    }
}

/** Icône de Commons à la taille ardoise_icon_small, pour un TextView (aperçu des listes). */
private fun Context.smallIcon(drawableResId: Int) =
    ContextCompat.getDrawable(this, drawableResId)?.mutate()?.apply {
        val size = resources.getDimensionPixelSize(CommonsR.dimen.ardoise_icon_small)
        setBounds(0, 0, size, size)
    }
