package com.klaver.notes.desktop.ardoise

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.add_label
import com.klaver.notes.desktop.resources.archive
import com.klaver.notes.desktop.resources.archived
import com.klaver.notes.desktop.resources.attach_file
import com.klaver.notes.desktop.resources.auto_backup
import com.klaver.notes.desktop.resources.backup_password
import com.klaver.notes.desktop.resources.behaviour
import com.klaver.notes.desktop.resources.bold
import com.klaver.notes.desktop.resources.checked_items_progress
import com.klaver.notes.desktop.resources.close
import com.klaver.notes.desktop.resources.color
import com.klaver.notes.desktop.resources.date_format
import com.klaver.notes.desktop.resources.delete
import com.klaver.notes.desktop.resources.delete_forever
import com.klaver.notes.desktop.resources.delete_note_forever
import com.klaver.notes.desktop.resources.deleted
import com.klaver.notes.desktop.resources.disallow_screenshots
import com.klaver.notes.desktop.resources.duplicate
import com.klaver.notes.desktop.resources.edit_label
import com.klaver.notes.desktop.resources.empty_notes_message
import com.klaver.notes.desktop.resources.empty_notes_title
import com.klaver.notes.desktop.resources.export_backup
import com.klaver.notes.desktop.resources.follow_system
import com.klaver.notes.desktop.resources.hidden_notes
import com.klaver.notes.desktop.resources.italic
import com.klaver.notes.desktop.resources.label_exists
import com.klaver.notes.desktop.resources.labels
import com.klaver.notes.desktop.resources.link
import com.klaver.notes.desktop.resources.lists
import com.klaver.notes.desktop.resources.loading
import com.klaver.notes.desktop.resources.monospace
import com.klaver.notes.desktop.resources.more_options
import com.klaver.notes.desktop.resources.new_list
import com.klaver.notes.desktop.resources.new_note
import com.klaver.notes.desktop.resources.notes
import com.klaver.notes.desktop.resources.notes_selected
import com.klaver.notes.desktop.resources.pin_note
import com.klaver.notes.desktop.resources.pinned
import com.klaver.notes.desktop.resources.redo
import com.klaver.notes.desktop.resources.reminder_on
import com.klaver.notes.desktop.resources.reminders
import com.klaver.notes.desktop.resources.search_notes
import com.klaver.notes.desktop.resources.show_as_grid
import com.klaver.notes.desktop.resources.show_as_list
import com.klaver.notes.desktop.resources.strikethrough
import com.klaver.notes.desktop.resources.sync_status_synced
import com.klaver.notes.desktop.resources.take_note
import com.klaver.notes.desktop.resources.text_default
import com.klaver.notes.desktop.resources.time_24h
import com.klaver.notes.desktop.resources.time_am_pm
import com.klaver.notes.desktop.resources.undo
import com.klaver.notes.desktop.resources.unlabeled
import com.klaver.notes.desktop.resources.unpin
import com.klaver.notes.desktop.resources.view
import com.klaver.notes.desktop.resources.wrong_password
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * Galerie d'Ardoise (écran de debug) : tous les composants de base, dans le thème courant. Les tests
 * d'images (ArdoiseGalleryScreenshotTest) en tirent une image par section, en clair et en sombre.
 * Les noms de section sont ceux des composants du design system (non traduits) ; les textes des
 * composants sont des chaînes de Notes, pour montrer aussi les traductions.
 */

/** Les sections de la galerie, chacune avec son tag de test (`gallery-<nom>`). */
enum class ArdoiseGallerySection(val title: String) {
    Foundations("Tokens"),
    Buttons("Button · Fab · FloatingToolbar"),
    Bars("TopAppBar · Menu"),
    Lists("ListGroup · ListRow · Radio"),
    ChipsCards("Chip · Card · SegmentedControl"),
    Fields("TextField · SearchField"),
    Feedback("Snackbar · Dialog · EmptyState · Progress"),
    Icons("Icon"),
    Navigation("NavRow · NavSectionHeader · MiniButton (PC)"),
    Tabs("Tab · TabBar (PC)"),
    Toolbar("Toolbar · ToolButton · IconSegmented (PC)"),
    Tags("LabelChip · AddChip · Tag · Pill (PC)");

    val tag: String
        get() = "gallery-${name.lowercase()}"
}

/** La galerie complète, qui défile. */
@Composable
fun ArdoiseGallery(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.background(ArdoiseTheme.colors.bg).verticalScroll(rememberScrollState())
    ) {
        ArdoiseGallerySection.entries.forEach { GallerySection(it) }
    }
}

/** Une section de la galerie, titrée, sur le fond de l'app. */
@Composable
fun GallerySection(section: ArdoiseGallerySection, modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .testTag(section.tag)
                .background(ArdoiseTheme.colors.bg)
                .fillMaxWidth()
                .padding(vertical = ArdoiseDimens.space4),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
    ) {
        Text(
            text = section.title,
            style = ArdoiseTheme.textStyles.title,
            color = ArdoiseTheme.colors.ink,
            modifier = Modifier.padding(horizontal = ArdoiseDimens.space4),
        )
        when (section) {
            ArdoiseGallerySection.Foundations -> Foundations()
            ArdoiseGallerySection.Buttons -> Buttons()
            ArdoiseGallerySection.Bars -> Bars()
            ArdoiseGallerySection.Lists -> Lists()
            ArdoiseGallerySection.ChipsCards -> ChipsCards()
            ArdoiseGallerySection.Fields -> Fields()
            ArdoiseGallerySection.Feedback -> Feedback()
            ArdoiseGallerySection.Icons -> Icons()
            ArdoiseGallerySection.Navigation -> Navigation()
            ArdoiseGallerySection.Tabs -> Tabs()
            ArdoiseGallerySection.Toolbar -> Toolbar()
            ArdoiseGallerySection.Tags -> Tags()
        }
    }
}

@Composable
private fun Padded(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = ArdoiseDimens.space4),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        content = content,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Foundations() {
    val colors = ArdoiseTheme.colors
    val styles = ArdoiseTheme.textStyles
    Padded {
        val samples: List<Pair<String, TextStyle>> =
            listOf(
                "largeTitle" to styles.largeTitle,
                "title" to styles.title,
                "headline" to styles.headline,
                "body" to styles.body,
                "bodyEmphasis" to styles.bodyEmphasis,
                "label" to styles.label,
                "subtext" to styles.subtext,
                "caption" to styles.caption,
            )
        val sample = stringResource(Res.string.take_note)
        samples.forEach { (name, style) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    style = styles.caption,
                    color = colors.inkTertiary,
                    modifier = Modifier.width(SWATCH_LABEL_WIDTH),
                )
                Text(sample, style = style, color = colors.ink)
            }
        }
        val swatches =
            listOf(
                "bg" to colors.bg,
                "surface" to colors.surface,
                "surfaceHigh" to colors.surfaceHigh,
                "line" to colors.line,
                "lineStrong" to colors.lineStrong,
                "ink" to colors.ink,
                "inkSecondary" to colors.inkSecondary,
                "inkTertiary" to colors.inkTertiary,
                "accent" to colors.accent,
                "accentSoft" to colors.accentSoft,
                "success" to colors.success,
                "danger" to colors.danger,
                "dangerSoft" to colors.dangerSoft,
                "warning" to colors.warning,
                "warningSoft" to colors.warningSoft,
                "inverseSurface" to colors.inverseSurface,
            )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        ) {
            swatches.forEach { (name, color) -> Swatch(name, color) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2)) {
            ArdoiseAccent.entries.forEach { accent ->
                Swatch(accent.name, accent.roles(colors.isDark, colors.isHighContrast).accent)
            }
        }
    }
}

@Composable
private fun Swatch(name: String, color: Color) {
    val colors = ArdoiseTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(ArdoiseDimens.accentSwatch)
                .background(color, ArdoiseShapes.small)
                .border(ArdoiseDimens.lineWidth, colors.line, ArdoiseShapes.small)
        )
        Text(name, style = ArdoiseTheme.textStyles.caption, color = colors.inkSecondary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Buttons() {
    val newNote = stringResource(Res.string.new_note)
    Padded {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        ) {
            ArdoiseButton(newNote, {}, icon = ArdoiseIcons.Add)
            ArdoiseButton(
                stringResource(Res.string.export_backup),
                {},
                variant = ArdoiseButtonVariant.Tonal,
            )
            ArdoiseButton(
                stringResource(Res.string.duplicate),
                {},
                variant = ArdoiseButtonVariant.Secondary,
            )
            ArdoiseButton(
                stringResource(Res.string.archive),
                {},
                variant = ArdoiseButtonVariant.Plain,
            )
            ArdoiseButton(
                stringResource(Res.string.delete),
                {},
                variant = ArdoiseButtonVariant.Danger,
            )
            ArdoiseButton(
                stringResource(Res.string.delete_forever),
                {},
                variant = ArdoiseButtonVariant.DangerPlain,
            )
            ArdoiseButton(stringResource(Res.string.loading), {}, loading = true)
            ArdoiseButton(stringResource(Res.string.new_list), {}, enabled = false)
        }
        ArdoiseButton(newNote, {}, size = ArdoiseButtonSize.Large, block = true)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        ) {
            var pinned by remember { mutableStateOf(true) }
            ArdoiseIconButton(ArdoiseIcons.Search, stringResource(Res.string.search_notes), {})
            ArdoiseIconButton(
                NotesIcons.Pin,
                stringResource(Res.string.pin_note),
                { pinned = !pinned },
                selected = pinned,
                selectedIcon = ArdoiseIcons.KeepFill,
            )
            ArdoiseFab(ArdoiseIcons.Add, newNote, {})
            ArdoiseFab(ArdoiseIcons.Add, newNote, {}, extended = true)
        }
        ArdoiseFloatingToolbar(
            actions =
                listOf(
                    ArdoiseBarAction(
                        ArdoiseIcons.Search,
                        stringResource(Res.string.search_notes),
                        {},
                    ),
                    ArdoiseBarAction(
                        NotesIcons.GridView,
                        stringResource(Res.string.show_as_grid),
                        {},
                    ),
                    ArdoiseBarAction(
                        ArdoiseIcons.Label,
                        stringResource(Res.string.labels),
                        {},
                        selected = true,
                    ),
                ),
            primary = { ArdoiseFab(ArdoiseIcons.Add, newNote, {}) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Bars() {
    val menu =
        listOf(
            listOf(
                ArdoiseMenuItem(stringResource(Res.string.pin_note), {}, NotesIcons.Pin),
                ArdoiseMenuItem(stringResource(Res.string.add_label), {}, ArdoiseIcons.NewLabel),
                ArdoiseMenuItem(
                    stringResource(Res.string.archive),
                    {},
                    ArdoiseIcons.Archive,
                    enabled = false,
                ),
            ),
            listOf(
                ArdoiseMenuItem(
                    stringResource(Res.string.delete),
                    {},
                    ArdoiseIcons.Delete,
                    destructive = true,
                )
            ),
        )
    ArdoiseTopAppBar(
        title = stringResource(Res.string.notes),
        actions =
            listOf(
                ArdoiseBarAction(ArdoiseIcons.Search, stringResource(Res.string.search_notes), {})
            ),
        menu = menu,
    )
    ArdoiseTopAppBar(
        title = stringResource(Res.string.edit_label),
        navigation = ArdoiseTopBarNavigation.Back,
        actions =
            listOf(ArdoiseBarAction(ArdoiseIcons.Delete, stringResource(Res.string.delete), {})),
    )
    ArdoiseTopAppBar(
        title = stringResource(Res.string.labels),
        navigation = ArdoiseTopBarNavigation.Close,
        large = true,
    )
    Padded { ArdoiseMenuPanel(menu) }
}

@Composable
private fun Lists() {
    var backup by remember { mutableStateOf(true) }
    var screenshots by remember { mutableStateOf(false) }
    var view by remember { mutableIntStateOf(0) }
    ArdoiseListGroup(
        header = stringResource(Res.string.behaviour),
        footer = stringResource(Res.string.label_exists),
    ) {
        ArdoiseListRow(
            stringResource(Res.string.notes),
            leadingIcon = NotesIcons.Notebook,
            value = "12",
            trailing = ArdoiseRowTrailing.Chevron,
            onClick = {},
        )
        ArdoiseListDivider(hasLeadingIcon = true)
        ArdoiseSwitchRow(
            stringResource(Res.string.auto_backup),
            backup,
            { backup = it },
            leadingIcon = ArdoiseIcons.Backup,
            subtitle = stringResource(Res.string.export_backup),
        )
        ArdoiseListDivider(hasLeadingIcon = true)
        ArdoiseListRow(
            stringResource(Res.string.disallow_screenshots),
            leadingIcon = ArdoiseIcons.Lock,
            trailing = ArdoiseRowTrailing.CheckboxControl(screenshots) { screenshots = it },
        )
        ArdoiseListDivider(hasLeadingIcon = true)
        ArdoiseValueRow(
            stringResource(Res.string.date_format),
            stringResource(Res.string.follow_system),
            {},
            leadingIcon = ArdoiseIcons.Event,
        )
        ArdoiseListDivider(hasLeadingIcon = true)
        ArdoiseListRow(
            stringResource(Res.string.delete_forever),
            leadingIcon = ArdoiseIcons.Delete,
            destructive = true,
            onClick = {},
        )
        ArdoiseListDivider(hasLeadingIcon = true)
        ArdoiseListRow(
            stringResource(Res.string.archived),
            leadingIcon = ArdoiseIcons.Archive,
            enabled = false,
        )
    }
    ArdoiseListGroup(header = stringResource(Res.string.view), choice = true) {
        listOf(Res.string.show_as_list, Res.string.show_as_grid).forEachIndexed { index, label ->
            ArdoiseListRow(
                stringResource(label),
                trailing = ArdoiseRowTrailing.Selected(view == index),
                onClick = { view = index },
            )
            if (index == 0) ArdoiseListDivider()
        }
    }
    var time by remember { mutableIntStateOf(0) }
    Column(Modifier.selectableGroup()) {
        ArdoiseRadioRow(stringResource(Res.string.time_24h), time == 0, { time = 0 })
        ArdoiseRadioRow(stringResource(Res.string.time_am_pm), time == 1, { time = 1 })
        ArdoiseRadioRow(stringResource(Res.string.text_default), false, {}, enabled = false)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipsCards() {
    var selected by remember { mutableStateOf(setOf(0)) }
    var segment by remember { mutableIntStateOf(0) }
    Padded {
        val chips =
            listOf(Res.string.notes, Res.string.lists, Res.string.pinned, Res.string.unlabeled)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2)) {
            chips.forEachIndexed { index, label ->
                ArdoiseChip(
                    stringResource(label),
                    index in selected,
                    { selected = if (index in selected) selected - index else selected + index },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2)) {
            ArdoiseInfoChip(
                stringResource(Res.string.reminder_on, "9:00"),
                icon = NotesIcons.Notifications,
            )
            ArdoiseInfoChip(stringResource(Res.string.attach_file), icon = ArdoiseIcons.AttachFile)
            ArdoiseInfoChip(stringResource(Res.string.labels), icon = ArdoiseIcons.Label)
        }
        ArdoiseSegmentedControl(
            options =
                listOf(
                    stringResource(Res.string.show_as_list),
                    stringResource(Res.string.show_as_grid),
                ),
            selectedIndex = segment,
            onSelect = { segment = it },
            label = stringResource(Res.string.view),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3)) {
            ArdoiseCard(modifier = Modifier.weight(1f), onClick = {}) {
                ArdoiseCardText(
                    stringResource(Res.string.new_note),
                    stringResource(Res.string.empty_notes_message),
                )
            }
            ArdoiseCard(modifier = Modifier.weight(1f), selected = true, onClick = {}) {
                ArdoiseCardText(
                    stringResource(Res.string.new_list),
                    stringResource(Res.string.checked_items_progress, 2, 5),
                )
            }
        }
        ArdoiseCard(modifier = Modifier.fillMaxWidth()) {
            ArdoiseCardText(
                stringResource(Res.string.reminders),
                pluralStringResource(Res.plurals.notes_selected, 3, 3),
            )
        }
    }
}

@Composable
private fun Fields() {
    var title by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("secret") }
    var query by remember { mutableStateOf("") }
    var filled by remember { mutableStateOf("Notes") }
    Padded {
        ArdoiseTextField(
            title,
            { title = it },
            stringResource(Res.string.edit_label),
            placeholder = stringResource(Res.string.take_note),
            helper = stringResource(Res.string.label_exists),
        )
        ArdoiseTextField(
            password,
            { password = it },
            stringResource(Res.string.backup_password),
            password = true,
            error = stringResource(Res.string.wrong_password),
        )
        ArdoiseTextField("", {}, stringResource(Res.string.add_label), optional = true)
        ArdoiseSearchField(query, { query = it }, stringResource(Res.string.search_notes))
        ArdoiseSearchField(filled, { filled = it }, stringResource(Res.string.search_notes))
    }
}

@Composable
private fun Feedback() {
    Padded {
        ArdoiseSnackbar(
            message = stringResource(Res.string.deleted),
            actionLabel = stringResource(Res.string.undo),
            onDismiss = {},
        )
        ArdoiseDialogContent(
            title = stringResource(Res.string.delete_note_forever),
            confirmLabel = stringResource(Res.string.delete),
            onConfirm = {},
            onCancel = {},
            destructive = true,
            icon = ArdoiseIcons.Delete,
        )
        ArdoiseDialogContent(
            title = stringResource(Res.string.archive),
            message = stringResource(Res.string.empty_notes_message),
            confirmLabel = stringResource(Res.string.archive),
            onConfirm = {},
            onCancel = {},
        )
        ArdoiseEmptyState(
            icon = NotesIcons.Notebook,
            title = stringResource(Res.string.empty_notes_title),
            description = stringResource(Res.string.empty_notes_message),
            actionLabel = stringResource(Res.string.new_note),
            onAction = {},
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val loading = stringResource(Res.string.loading)
            ArdoiseProgressIndicator(loading, progress = { PROGRESS_SAMPLE })
            ArdoiseProgressIndicator(loading, linear = true, progress = { PROGRESS_SAMPLE })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Icons() {
    val colors = ArdoiseTheme.colors
    FlowRow(
        modifier = Modifier.padding(horizontal = ArdoiseDimens.space4),
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
    ) {
        ArdoiseIcons.all.forEach { (name, icon) ->
            Icon(
                icon,
                contentDescription = name,
                tint = colors.ink,
                modifier = Modifier.size(ArdoiseDimens.icon),
            )
        }
    }
}

private val SWATCH_LABEL_WIDTH = ArdoiseDimens.space10 * 2 + ArdoiseDimens.space4
private const val PROGRESS_SAMPLE = 0.6f

@Composable
private fun Navigation() {
    var selected by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(true) }
    val rows =
        listOf(
            Triple(Res.string.notes, ArdoiseIcons.StickyNote2, "12"),
            Triple(Res.string.lists, ArdoiseIcons.Checklist, "3"),
            Triple(Res.string.reminders, ArdoiseIcons.Notifications, "2"),
        )
    Padded {
        Column(
            modifier =
                Modifier.width(ArdoiseDimens.sideWidth)
                    .testTag("gallery-nav-side")
                    .background(ArdoiseTheme.colors.surfaceNav)
                    .padding(ArdoiseDimens.space3),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space1),
        ) {
            rows.forEachIndexed { index, (title, icon, count) ->
                ArdoiseNavRow(
                    stringResource(title),
                    icon,
                    { selected = index },
                    selected = selected == index,
                    count = count,
                    modifier = Modifier.testTag("gallery-nav-$index"),
                )
            }
            ArdoiseNavSectionHeader(stringResource(Res.string.labels)) {
                ArdoiseMiniButton(ArdoiseIcons.Add, stringResource(Res.string.add_label), {})
                ArdoiseMiniButton(
                    ArdoiseIcons.KeyboardArrowDown,
                    stringResource(Res.string.labels),
                    { expanded = !expanded },
                )
            }
            ArdoiseNavRow(
                stringResource(Res.string.unlabeled),
                ArdoiseIcons.Label,
                { selected = 3 },
                selected = selected == 3,
                count = "1",
            )
            ArdoiseNavRow(
                stringResource(Res.string.archived),
                ArdoiseIcons.Archive,
                { selected = 4 },
                selected = selected == 4,
            )
            ArdoiseNavRow(
                stringResource(Res.string.deleted),
                ArdoiseIcons.Delete,
                { selected = 5 },
                selected = selected == 5,
            )
            ArdoiseNavRow(
                stringResource(Res.string.hidden_notes),
                ArdoiseIcons.VisibilityOff,
                { selected = 6 },
                selected = selected == 6,
            )
            ArdoiseSectionCaption(
                stringResource(Res.string.pinned),
                icon = ArdoiseIcons.Keep,
                modifier =
                    Modifier.padding(start = ArdoiseDimens.space3, top = ArdoiseDimens.space2)
                        .testTag("gallery-sectioncaption"),
            )
            ArdoiseDeviceRow(
                "Pixel 7",
                ArdoiseIcons.Mobile,
                {},
                state = stringResource(Res.string.sync_status_synced),
            )
        }
    }
}

@Composable
private fun Tabs() {
    var selected by remember { mutableIntStateOf(0) }
    val titles =
        listOf(
            stringResource(Res.string.new_note),
            stringResource(Res.string.new_list),
            stringResource(Res.string.empty_notes_message),
        )
    val icons = listOf(ArdoiseIcons.StickyNote2, ArdoiseIcons.Checklist, ArdoiseIcons.StickyNote2)
    val close = stringResource(Res.string.close)
    ArdoiseTabBar(Modifier.testTag("gallery-tabbar")) {
        titles.forEachIndexed { index, title ->
            ArdoiseTab(
                title,
                icons[index],
                selected == index,
                { selected = index },
                {},
                close,
                modifier = Modifier.testTag("gallery-tab-$index"),
                first = index == 0,
            )
        }
    }
    // Trop d'onglets : la barre défile.
    ArdoiseTabBar {
        repeat(8) { index ->
            ArdoiseTab(
                titles[index % 2],
                icons[index % 2],
                index == 6,
                {},
                {},
                close,
                first = index == 0,
            )
        }
    }
}

@Composable
private fun Toolbar() {
    var grid by remember { mutableIntStateOf(0) }
    var bold by remember { mutableStateOf(true) }
    var pinned by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    ArdoiseToolbar(Modifier.testTag("gallery-edbar")) {
        ArdoiseToolButton(ArdoiseIcons.Undo, stringResource(Res.string.undo), {})
        ArdoiseToolButton(ArdoiseIcons.Redo, stringResource(Res.string.redo), {}, enabled = false)
        ArdoiseToolbarSeparator()
        ArdoiseToolButton(
            ArdoiseIcons.FormatBold,
            stringResource(Res.string.bold),
            { bold = !bold },
            shape = ArdoiseToolButtonShape.Format,
            selected = bold,
        )
        ArdoiseToolButton(
            ArdoiseIcons.FormatItalic,
            stringResource(Res.string.italic),
            {},
            shape = ArdoiseToolButtonShape.Format,
            selected = false,
        )
        ArdoiseToolButton(
            ArdoiseIcons.FormatStrikethrough,
            stringResource(Res.string.strikethrough),
            {},
            shape = ArdoiseToolButtonShape.Format,
        )
        ArdoiseToolButton(
            ArdoiseIcons.Code,
            stringResource(Res.string.monospace),
            {},
            modifier = Modifier.testTag("gallery-toolbtn"),
            shape = ArdoiseToolButtonShape.Format,
        )
        ArdoiseToolButton(
            ArdoiseIcons.Link,
            stringResource(Res.string.link),
            {},
            shape = ArdoiseToolButtonShape.Format,
        )
        Spacer(Modifier.weight(1f))
        // As the editor: two icons (pin, unpin), as on Android
        ArdoiseToolButton(
            if (pinned) NotesIcons.Unpin else NotesIcons.Pin,
            stringResource(if (pinned) Res.string.unpin else Res.string.pin_note),
            { pinned = !pinned },
        )
        ArdoiseToolButton(ArdoiseIcons.Notifications, stringResource(Res.string.reminders), {})
        ArdoiseToolButton(ArdoiseIcons.Palette, stringResource(Res.string.color), {})
        ArdoiseToolButton(ArdoiseIcons.AttachFile, stringResource(Res.string.attach_file), {})
        ArdoiseToolButton(ArdoiseIcons.MoreVert, stringResource(Res.string.more_options), {})
    }
    Padded {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
        ) {
            ArdoiseSearchBox(
                query = query,
                onQueryChange = { query = it },
                placeholder = stringResource(Res.string.search_notes),
                modifier = Modifier.weight(1f).testTag("gallery-searchbox"),
            )
            ArdoiseIconSegmented(
                segments =
                    listOf(
                        ArdoiseIconSegment(
                            ArdoiseIcons.GridView,
                            stringResource(Res.string.show_as_grid),
                        ),
                        ArdoiseIconSegment(
                            ArdoiseIcons.ViewAgenda,
                            stringResource(Res.string.show_as_list),
                        ),
                    ),
                selectedIndex = grid,
                onSelect = { grid = it },
                label = stringResource(Res.string.view),
                modifier = Modifier.testTag("gallery-segmented"),
            )
            ArdoiseButton(
                stringResource(Res.string.new_note),
                {},
                icon = ArdoiseIcons.Add,
                compact = true,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Tags() {
    Padded {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        ) {
            ArdoiseLabelChip(stringResource(Res.string.labels))
            ArdoiseLabelChip(stringResource(Res.string.unlabeled), onClick = {})
            ArdoiseAddChip(
                stringResource(Res.string.add_label),
                {},
                modifier = Modifier.testTag("gallery-addchip"),
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
            verticalArrangement = Arrangement.spacedBy(ArdoiseDimens.space2),
        ) {
            ArdoiseTag(stringResource(Res.string.labels))
            ArdoiseTag(stringResource(Res.string.pinned))
            ArdoisePill(
                stringResource(Res.string.reminder_on, "9:00"),
                icon = ArdoiseIcons.Notifications,
            )
            ArdoisePill("0:12", icon = ArdoiseIcons.PlayArrowFill)
            ArdoisePill(
                stringResource(Res.string.reminder_on, "9:00"),
                icon = ArdoiseIcons.Notifications,
                trailingIcon = ArdoiseIcons.Repeat,
                strikethrough = true,
            )
        }
    }
}
