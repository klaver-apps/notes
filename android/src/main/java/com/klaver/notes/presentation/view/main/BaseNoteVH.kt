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
import com.klaver.notes.presentation.view.note.document.pageCountBadgeColor
import com.klaver.notes.presentation.view.note.document.pdfBadgeColors
import com.klaver.notes.presentation.view.note.listitem.init
import com.klaver.notes.presentation.viewmodel.preference.DateFormat
import com.klaver.notes.presentation.viewmodel.preference.NotesSortBy
import com.klaver.notes.presentation.viewmodel.preference.TimeFormat
import com.klaver.notes.presentation.viewmodel.preference.displayBodySize
import com.klaver.notes.presentation.viewmodel.preference.displayMetaSize
import com.klaver.notes.presentation.viewmodel.preference.displayTitleSize
import com.klaver.notes.presentation.withAlpha
import com.klaver.notes.presentation.withAlphaOver
import com.klaver.notes.shared.model.documentCardFallback
import com.klaver.notes.utils.SUBFOLDER_FILES
import com.klaver.notes.utils.attachmentFileOrNull
import java.io.File
import kotlinx.coroutines.Job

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

    /** The colours of the badge "PDF", the same in both themes ([pdfBadgeColors]). */
    private val pdfBadge by lazy { binding.root.context.pdfBadgeColors() }

    private val pageCountBadge by lazy { binding.root.context.pageCountBadgeColor() }

    /** The id of the note shown. */
    private var boundId = 0L

    /** The text read from the pages of the document shown, being loaded ([DocumentCardTexts]). */
    private var documentText: Job? = null

    /** Whether the content shows the text read from the pages (dimmed), not the note's own. */
    private var showsPagesText = false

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
            // Ardoise: cards without border; accent outline when selected, surface-edge border
            // (visible only in high contrast) otherwise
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

        boundId = baseNote.id
        documentText?.cancel()
        documentText = null
        showsPagesText = false
        when (baseNote.type) {
            Type.NOTE -> bindNote(baseNote, searchKeyword)
            Type.DOCUMENT -> bindDocument(baseNote, searchKeyword, imageRoot)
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

        if (baseNote.type == Type.DOCUMENT) {
            setPages(baseNote, imageRoot)
        } else {
            setImages(baseNote.images, imageRoot)
            binding.PagesCount.visibility = GONE
            binding.PdfBadge.visibility = GONE
        }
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

    /**
     * A document: its own text as a note's, else the start of the readable lines read from its
     * pages, dimmed (design M1); with no readable line and no title, the name of its PDF or when it
     * was scanned or imported (`documentCardFallback`). In a search, the text of the page that
     * holds the keyword when its own doesn't (the whole text: the search is not filtered).
     */
    private fun bindDocument(baseNote: BaseNote, keyword: String, imageRoot: File?) {
        val ownTextFound = keyword.isBlank() || baseNote.body.contains(keyword, ignoreCase = true)
        if (baseNote.body.isNotEmpty() && ownTextFound) {
            bindNote(baseNote, keyword)
            return
        }
        binding.LinearLayout.visibility = GONE
        binding.ListProgressLayout.visibility = GONE
        if (baseNote.body.isNotEmpty()) bindNote(baseNote.body, baseNote.spans, false)
        else binding.Note.visibility = GONE
        // "Title only" cards: the text is only shown when there is no title
        if (preferences.maxLines < 1 && baseNote.title.isNotEmpty() && keyword.isBlank()) return
        val id = baseNote.id
        documentText =
            DocumentCardTexts.load(
                binding.root.context,
                baseNote.pages,
                keyword,
                keep = !baseNote.hidden,
                // The files of the texts, next to the images of the card
                files = imageRoot?.parentFile?.let { File(it, SUBFOLDER_FILES) },
            ) { text ->
                // The card shows another note since
                if (boundId == id) showPagesText(text, keyword, baseNote)
            }
    }

    private fun showPagesText(text: DocumentCardText, keyword: String, baseNote: BaseNote) {
        val snippet =
            if (keyword.isBlank()) null
            else text.found?.let { binding.Note.extractSearchSnippet(it, keyword) }
        // Its own text stays when the keyword is not on its pages
        if (snippet == null && baseNote.body.isNotEmpty()) return
        val shown =
            when {
                snippet != null -> null
                text.readable.isNotBlank() -> text.readable
                else ->
                    documentCardFallback(baseNote.title, baseNote.pages, baseNote.timestamp)?.let {
                        binding.root.context.documentCardFallbackText(it)
                    } ?: return
            }
        binding.Note.apply {
            if (snippet != null) {
                showSearchSnippet(snippet)
            } else {
                this.text = shown
                maxLines = if (preferences.maxLines < 1) 1 else preferences.maxLines
                isVisible = true
            }
        }
        showsPagesText = true
        // A document without title nor text, but with pages, is not "empty"
        binding.Title.isVisible = baseNote.title.isNotEmpty()
        // The content directly follows the title, otherwise it starts at the top of the card
        binding.Note.updatePadding(top = if (binding.Title.isVisible) 4.dp else 12.dp)
        setPagesTextColor(baseNote.color)
    }

    /** The text read from the pages is dimmed: `ink_tertiary` of Ardoise, or the note's color. */
    private fun setPagesTextColor(color: String) {
        if (!showsPagesText) return
        val context = binding.root.context
        binding.Note.setTextColor(
            if (color == BaseNote.COLOR_DEFAULT) {
                context.getColorFromAttr(android.R.attr.textColorTertiary)
            } else {
                context
                    .getContrastFontColor(context.extractColor(color))
                    .withAlpha(PAGES_TEXT_ALPHA)
            }
        )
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
            // The place of the page of a document keeps its own color
            binding.ImageView.backgroundTintList = null
            // The badges of a document too: the number of pages on the dark scrim in both
            // themes (A3 of 21e), the one of the PDF in the colors of danger
            binding.PagesCount.apply {
                setTextColor(android.graphics.Color.WHITE)
                setCompoundDrawableTint(android.graphics.Color.WHITE)
                backgroundTintList = ColorStateList.valueOf(pageCountBadge)
            }
            binding.PdfBadge.paintPdfBadge(pdfBadge)
        }
        setPagesTextColor(color)
    }

    /**
     * The image of a document: the top of its first page (design M1, card A), loaded off the main
     * thread as the images of the notes are, with the number of its pages and a "PDF" badge. A
     * hidden document's image is not kept in memory.
     */
    private fun setPages(baseNote: BaseNote, mediaRoot: File?) {
        binding.apply {
            ImageViewMore.visibility = GONE
            Message.visibility = GONE
            val pages = baseNote.pages
            if (pages.isEmpty() || preferences.hideImages) {
                ImageLayout.visibility = GONE
                ImageView.visibility = GONE
                PagesCount.visibility = GONE
                PdfBadge.visibility = GONE
                Glide.with(ImageView.context).clear(ImageView)
                return
            }
            ImageLayout.visibility = VISIBLE
            ImageView.visibility = VISIBLE
            val count = pages.pageCount
            PagesCount.apply {
                text = count.toString()
                contentDescription = getQuantityString(R.plurals.pages_count, count)
                visibility = VISIBLE
            }
            PdfBadge.isVisible = pages.hasPdf
            PdfBadge.paintPdfBadge(pdfBadge)
            // Behind the page while it loads, and in its place when there is none to draw
            ImageView.setBackgroundColor(
                ImageView.context.getColorFromAttr(MaterialR.attr.colorSurfaceContainerHighest)
            )
            val file = pages.cardImage()?.let { mediaRoot?.attachmentFileOrNull(it) }
            // An imported PDF first: its first page, drawn (sous-étape 13); the PDFs are among the
            // files, next to the images
            val pdf =
                pages.cardPdf()?.let { name ->
                    mediaRoot
                        ?.parentFile
                        ?.let { File(it, SUBFOLDER_FILES) }
                        ?.attachmentFileOrNull(name)
                }
            val model: Any? =
                when {
                    file?.exists() == true -> file
                    pdf?.exists() == true -> PdfPageModel(pdf)
                    else -> null
                }
            if (model != null) {
                PdfCardImages.with(ImageView.context)
                    .load(model)
                    .transform(TopCrop())
                    .transition(DrawableTransitionOptions.withCrossFade())
                    .diskCacheStrategy(DiskCacheStrategy.NONE)
                    .skipMemoryCache(baseNote.hidden)
                    .into(ImageView)
            } else {
                // A file not received yet
                Glide.with(ImageView.context).clear(ImageView)
                ImageView.setImageDrawable(null)
            }
        }
    }

    private fun setImages(images: List<FileAttachment>, mediaRoot: File?) {
        binding.apply {
            // (the background of the page of a document, maybe shown by this card before)
            ImageView.background = null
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
        /** The text read from the pages of a document, on a colored card. */
        private const val PAGES_TEXT_ALPHA = 0.55f
    }
}

/** Icon of Commons at the size ardoise_icon_small, for a TextView (preview of the lists). */
private fun Context.smallIcon(drawableResId: Int) =
    ContextCompat.getDrawable(this, drawableResId)?.mutate()?.apply {
        val size = resources.getDimensionPixelSize(CommonsR.dimen.ardoise_icon_small)
        setBounds(0, 0, size, size)
    }

/**
 * The badge "PDF" of a card: red with white words in both themes, the danger of the light theme
 * (design M1 `.pdfb`, MA32 of 21d): the page under it is always light.
 */
private fun TextView.paintPdfBadge(colors: Pair<Int, Int>) {
    val (background, words) = colors
    backgroundTintList = ColorStateList.valueOf(background)
    setTextColor(words)
}
