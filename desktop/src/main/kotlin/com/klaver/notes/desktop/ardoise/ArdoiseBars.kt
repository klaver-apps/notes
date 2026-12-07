package com.klaver.notes.desktop.ardoise

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.klaver.notes.desktop.resources.Res
import com.klaver.notes.desktop.resources.back
import com.klaver.notes.desktop.resources.close
import com.klaver.notes.desktop.resources.more_options
import org.jetbrains.compose.resources.stringResource

/**
 * Une action de barre (barre du haut ou barre d'outils flottante) : icône seule, toujours libellée.
 */
data class ArdoiseBarAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    /** Action à deux états : `true` / `false` ; `null` pour une action simple. */
    val selected: Boolean? = null,
    val selectedIcon: ImageVector = icon,
)

/**
 * Le bouton de navigation de la barre du haut : retour (écran secondaire) ou fermer (écran de
 * tâche).
 */
enum class ArdoiseTopBarNavigation {
    Back,
    Close,
}

/**
 * Couleurs de la barre du haut : fond bg au repos, `bar` sous le contenu qui défile ; ink, jamais
 * l'accent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ardoiseTopAppBarColors(): TopAppBarColors {
    val colors = ArdoiseTheme.colors
    return TopAppBarDefaults.topAppBarColors(
        containerColor = colors.bg,
        scrolledContainerColor = colors.bar,
        navigationIconContentColor = colors.ink,
        titleContentColor = colors.ink,
        actionIconContentColor = colors.ink,
    )
}

/**
 * Barre du haut (TopAppBar) : titre (la section, pas le nom de l'app), [navigation] à gauche, deux
 * [actions] au plus, le reste dans un [menu] ouvert par « Plus d'options ». [large] : grand titre
 * (écrans racine et Réglages), replié au défilement avec [scrollBehavior]. Quand le contenu passe
 * dessous ([scrolled], ou [scrollBehavior]), elle prend la couleur `bar` et un trait `line` dessous
 * (« Ardoise separators » de Commons).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArdoiseTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    navigation: ArdoiseTopBarNavigation? = null,
    onNavigate: () -> Unit = {},
    actions: List<ArdoiseBarAction> = emptyList(),
    menu: List<List<ArdoiseMenuItem>> = emptyList(),
    large: Boolean = false,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    /** The content scrolled under the bar (a screen without [scrollBehavior]). */
    scrolled: Boolean = false,
) {
    val titleContent: @Composable () -> Unit = {
        Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val navigationContent: @Composable () -> Unit = {
        when (navigation) {
            ArdoiseTopBarNavigation.Back ->
                ArdoiseIconButton(
                    ArdoiseIcons.ArrowBack,
                    stringResource(Res.string.back),
                    onNavigate,
                )
            ArdoiseTopBarNavigation.Close ->
                ArdoiseIconButton(ArdoiseIcons.Close, stringResource(Res.string.close), onNavigate)
            null -> Unit
        }
    }
    val actionsContent: @Composable RowScope.() -> Unit = {
        actions.take(MAX_TOP_BAR_ACTIONS).forEach { action ->
            ArdoiseIconButton(
                icon = action.icon,
                label = action.label,
                onClick = action.onClick,
                selected = action.selected,
                selectedIcon = action.selectedIcon,
            )
        }
        if (menu.isNotEmpty()) ArdoiseOverflowMenu(menu)
    }
    // The same moment as the colour of the bar (`bar` past 0.01 of its transition)
    val state = scrollBehavior?.state
    val fraction =
        when {
            state == null -> 0f
            large -> state.collapsedFraction
            else -> state.overlappedFraction
        }
    val under = scrolled || fraction > TOP_BAR_SCROLLED
    val colors =
        ardoiseTopAppBarColors().let {
            if (scrolled) it.copy(containerColor = it.scrolledContainerColor) else it
        }
    Column(modifier = modifier) {
        if (large) {
            LargeTopAppBar(
                title = titleContent,
                navigationIcon = navigationContent,
                actions = actionsContent,
                colors = colors,
                scrollBehavior = scrollBehavior,
            )
        } else {
            TopAppBar(
                title = titleContent,
                navigationIcon = navigationContent,
                actions = actionsContent,
                expandedHeight = ArdoiseDimens.topBar,
                colors = colors,
                scrollBehavior = scrollBehavior,
            )
        }
        ArdoiseTopBarScrollLine(scrolled = under)
    }
}

/**
 * Un trait `line` sous la barre du haut une fois que le contenu passe dessous, avec la couleur
 * `bar`, invisible au repos (`TopAppBarScrollLine` de Commons, « Ardoise separators »).
 */
@Composable
fun ArdoiseTopBarScrollLine(scrolled: Boolean, modifier: Modifier = Modifier) {
    val line = ArdoiseTheme.colors.line
    val visibility by
        animateFloatAsState(
            targetValue = if (scrolled) 1f else 0f,
            animationSpec = tween(durationMillis = TOP_BAR_LINE_MILLIS),
            label = "topBarScrollLine",
        )
    HorizontalDivider(
        modifier =
            modifier.testTag(TOP_BAR_LINE_TAG).semantics { this[TopBarLineShownKey] = scrolled },
        thickness = ArdoiseDimens.lineWidth,
        color = line.copy(alpha = line.alpha * visibility),
    )
}

/** Tag of the line under the top bar, for the tests. */
const val TOP_BAR_LINE_TAG = "ardoise-top-bar-line"

/** Pour les tests : le trait sous la barre du haut est-il montré (le contenu passe dessous) ? */
val TopBarLineShownKey = SemanticsPropertyKey<Boolean>("TopBarLineShown")

private const val TOP_BAR_SCROLLED = 0.01f
private const val TOP_BAR_LINE_MILLIS = 250

private const val MAX_TOP_BAR_ACTIONS = 2

/**
 * Bouton « Plus d'options » (`more_vert`) qui ouvre un menu ; [header] au-dessus des éléments (les
 * dates d'une note), [tint] : l'encre du bouton sur une couleur de note.
 */
@Composable
fun ArdoiseOverflowMenu(
    groups: List<List<ArdoiseMenuItem>>,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    tint: Color = ArdoiseTheme.colors.ink,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        ArdoiseIconButton(
            ArdoiseIcons.MoreVert,
            stringResource(Res.string.more_options),
            { expanded = true },
            tint = tint,
        )
        ArdoiseDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            groups = groups,
            header = header,
        )
    }
}

/**
 * Bouton d'action flottant (Fab) : fab (56dp), radius-lg, accent, ombre shadow-float. [label] est
 * toujours le nom accessible ; avec [extended], il est aussi affiché.
 */
@Composable
fun ArdoiseFab(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    extended: Boolean = false,
) {
    val colors = ArdoiseTheme.colors
    val shape = ArdoiseShapes.large
    val elevation =
        FloatingActionButtonDefaults.elevation(
            defaultElevation = ArdoiseTheme.floatElevation,
            pressedElevation = ArdoiseTheme.floatElevation,
            focusedElevation = ArdoiseTheme.floatElevation,
            hoveredElevation = ArdoiseTheme.floatElevation,
        )
    val fabModifier = modifier.ardoiseFocusRing(colors, shape).ardoiseSurfaceEdge(shape)
    if (extended) {
        ExtendedFloatingActionButton(
            onClick = onClick,
            modifier = fabModifier,
            shape = shape,
            containerColor = colors.accent,
            contentColor = colors.onAccent,
            elevation = elevation,
            icon = { Icon(icon, contentDescription = null) },
            text = { Text(text = label, style = MaterialTheme.typography.labelLarge) },
        )
    } else {
        ArdoiseTooltip(label) {
            FloatingActionButton(
                onClick = onClick,
                modifier = fabModifier,
                shape = shape,
                containerColor = colors.accent,
                contentColor = colors.onAccent,
                elevation = elevation,
            ) {
                Icon(icon, contentDescription = label)
            }
        }
    }
}

/**
 * Barre d'outils flottante (FloatingToolbar) : 2 à 4 actions en pilule `bar`, et [primary] (le FAB)
 * accolé pour l'action principale. Le contenu garde floating-bar-clearance de marge en bas.
 */
@Composable
fun ArdoiseFloatingToolbar(
    actions: List<ArdoiseBarAction>,
    modifier: Modifier = Modifier,
    primary: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = ArdoiseTheme.colors
    Row(
        modifier = modifier.padding(bottom = ArdoiseDimens.space6),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ArdoiseDimens.space3),
    ) {
        Surface(
            modifier = Modifier.height(ArdoiseDimens.topBar).ardoiseSurfaceEdge(ArdoisePillShape),
            shape = ArdoisePillShape,
            color = colors.bar,
            shadowElevation = ArdoiseTheme.floatElevation,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = ArdoiseDimens.space2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions.take(MAX_TOOLBAR_ACTIONS).forEach { action ->
                    ArdoiseIconButton(
                        icon = action.icon,
                        label = action.label,
                        onClick = action.onClick,
                        selected = action.selected,
                        selectedIcon = action.selectedIcon,
                    )
                }
            }
        }
        primary?.invoke(this)
    }
}

private const val MAX_TOOLBAR_ACTIONS = 4

/** Place de la coche devant un titre de groupe à cocher : icône et marge de l'élément de menu. */
private val MENU_CHECK_INSET = 36.dp

/**
 * Un élément de menu. Un élément [destructive] est en danger, dernier et seul dans son groupe.
 * [checked] : choix d'un groupe à cocher (coche devant le choix fait, place gardée devant les
 * autres). [header] : titre de groupe (« Trier par… »), en caption, sans action. [supportingText] :
 * une seconde ligne en caption ink-secondary (la taille et l'usage d'un choix) ; [selected] : le
 * choix en cours, libellé en semi-gras sur surface-high (comme Commons).
 */
data class ArdoiseMenuItem(
    val label: String,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    val checked: Boolean? = null,
    val header: Boolean = false,
    val supportingText: String? = null,
    val selected: Boolean = false,
) {
    companion object {
        /** Un titre de groupe. */
        fun header(label: String) = ArdoiseMenuItem(label, onClick = {}, header = true)
    }
}

/**
 * Menu (Menu) : surface-raised, radius-md, ombre shadow-float, fin bord `line` (surface-edge en
 * contraste élevé), largeur menu-min-width à menu-max-width, éléments de touch-min en body,
 * séparateur `line` de toute la largeur entre les groupes.
 */
@Composable
fun ArdoiseDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    groups: List<List<ArdoiseMenuItem>>,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    /** The scroll of a long menu (to show its checked item). */
    scrollState: ScrollState = rememberScrollState(),
) {
    val colors = ArdoiseTheme.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        scrollState = scrollState,
        modifier =
            modifier.widthIn(min = ArdoiseDimens.menuMinWidth, max = ArdoiseDimens.menuMaxWidth),
        shape = ArdoiseShapes.medium,
        containerColor = colors.surfaceRaised,
        tonalElevation = ArdoiseDimens.elevationNone,
        shadowElevation = ArdoiseTheme.floatElevation,
        border = ardoiseMenuBorder(),
    ) {
        if (header != null) {
            header()
            if (groups.isNotEmpty()) {
                HorizontalDivider(
                    thickness = ArdoiseDimens.lineWidth,
                    color = ArdoiseTheme.colors.line,
                )
            }
        }
        ArdoiseMenuItems(groups, onDismissRequest)
    }
}

/**
 * Popover : un contenu libre (calendrier…) ouvert sous son ancre (au-dessus faute de place), avec
 * la surface, le bord et l'ombre d'un menu ; Échap ou un clic au dehors le ferme. Un `Popup` et non
 * un `DropdownMenu` : celui-ci mesure son contenu par intrinsèques, que les listes lazy refusent.
 */
@Composable
fun ArdoisePopover(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    val gap = with(LocalDensity.current) { ArdoiseDimens.space1.roundToPx() }
    Popup(
        popupPositionProvider = remember(gap) { BelowAnchor(gap) },
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        Surface(
            modifier = modifier,
            shape = ArdoiseShapes.medium,
            color = ArdoiseTheme.colors.surfaceRaised,
            tonalElevation = ArdoiseDimens.elevationNone,
            shadowElevation = ArdoiseTheme.floatElevation,
            border = ardoiseMenuBorder(),
        ) {
            Column(content = content)
        }
    }
}

/**
 * Sous l'ancre, alignée sur son début ; au-dessus si la place manque ; toujours dans la fenêtre.
 */
private class BelowAnchor(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x =
            (if (layoutDirection == LayoutDirection.Ltr) anchorBounds.left
                else anchorBounds.right - popupContentSize.width)
                .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val below = anchorBounds.bottom + gap
        val y =
            if (below + popupContentSize.height <= windowSize.height) below
            else
                (anchorBounds.top - gap - popupContentSize.height).coerceIn(
                    0,
                    (windowSize.height - popupContentSize.height).coerceAtLeast(0),
                )
        return IntOffset(x, y)
    }
}

/**
 * Le même menu, posé dans la page (sans fenêtre surgissante) : pour la galerie et les tests
 * d'images.
 */
@Composable
fun ArdoiseMenuPanel(groups: List<List<ArdoiseMenuItem>>, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = ArdoiseShapes.medium,
        color = ArdoiseTheme.colors.surfaceRaised,
        shadowElevation = ArdoiseTheme.floatElevation,
        border = ardoiseMenuBorder(),
    ) {
        Column(
            modifier =
                Modifier.width(IntrinsicSize.Max)
                    .widthIn(min = ArdoiseDimens.menuMinWidth, max = ArdoiseDimens.menuMaxWidth)
                    .padding(vertical = ArdoiseDimens.space2)
        ) {
            ArdoiseMenuItems(groups, onDismissRequest = {})
        }
    }
}

@Composable
private fun ArdoiseMenuItems(groups: List<List<ArdoiseMenuItem>>, onDismissRequest: () -> Unit) {
    val colors = ArdoiseTheme.colors
    groups.forEachIndexed { index, group ->
        if (index > 0) HorizontalDivider(thickness = ArdoiseDimens.lineWidth, color = colors.line)
        group.forEach { item ->
            val contentColor = if (item.destructive) colors.danger else colors.ink
            if (item.header) {
                Text(
                    text = item.label,
                    style = ArdoiseTheme.textStyles.captionSection,
                    color = colors.inkSecondary,
                    modifier =
                        Modifier.padding(MenuDefaults.DropdownMenuItemContentPadding)
                            .padding(
                                start =
                                    if (group.any { it.checked != null }) MENU_CHECK_INSET
                                    else 0.dp,
                                top = ArdoiseDimens.space3,
                                bottom = ArdoiseDimens.space1,
                            ),
                )
                return@forEach
            }
            val leading: (@Composable () -> Unit)? =
                when {
                    item.checked == true -> {
                        {
                            Icon(
                                ArdoiseIcons.Check,
                                contentDescription = null,
                                tint = colors.accent,
                            )
                        }
                    }
                    item.checked == false -> {
                        { Box(Modifier.size(ArdoiseDimens.icon)) }
                    }
                    item.icon != null -> {
                        { Icon(item.icon, contentDescription = null) }
                    }
                    else -> null
                }
            DropdownMenuItem(
                text = {
                    val label =
                        @Composable {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (item.selected) FontWeight.SemiBold else null,
                            )
                        }
                    if (item.supportingText == null) label()
                    else
                        Column(Modifier.padding(vertical = ArdoiseDimens.space2)) {
                            label()
                            Text(
                                text = item.supportingText,
                                style = ArdoiseTheme.textStyles.caption,
                                color = colors.inkSecondary,
                            )
                        }
                },
                onClick = {
                    onDismissRequest()
                    item.onClick()
                },
                enabled = item.enabled,
                leadingIcon = leading,
                modifier =
                    when {
                        item.selected ->
                            Modifier.background(colors.surfaceHigh).semantics { selected = true }
                        item.checked != null -> Modifier.semantics { selected = item.checked }
                        else -> Modifier
                    },
                colors =
                    MenuDefaults.itemColors(
                        textColor = contentColor,
                        leadingIconColor = contentColor,
                        disabledTextColor = colors.inkTertiary,
                        disabledLeadingIconColor = colors.inkTertiary,
                    ),
                contentPadding = MenuDefaults.DropdownMenuItemContentPadding,
            )
        }
    }
}
