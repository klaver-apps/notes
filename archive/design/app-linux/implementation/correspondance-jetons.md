# Correspondance maquette → design commun (PC)

> Produite par la sous-étape [01](01-jetons-maquette.md). Sert à toutes les sous-étapes d'interface (02 à 08) : pour une valeur de
> `archive/design/app-linux/maquette.html`, chercher ici le jeton à utiliser dans `desktop/`. Jamais de valeur recopiée : `ArdoiseTheme.colors.x`,
> `ArdoiseDimens.x`, `ArdoiseIntegers.x`, `ArdoiseTheme.textStyles.x`, `ArdoiseIcons.X`, `NotesIcons.X`.

## Règles de lecture

- 1 px de la maquette = 1 dp (échelle 1). Les jetons sont générés par `./gradlew :desktop:generateArdoise` depuis `../commons`.
- **Écart accepté** : une valeur qui n'a pas de jeton exact prend le jeton le plus proche quand l'écart est d'au plus 2 dp (ou 2 sp) et
  ne se voit pas ; **à égalité, on arrondit vers le haut**. Un écart plus grand, ou une mesure propre à la maquette, a son jeton
  ajouté dans Commons (tableaux « Jetons ajoutés »).
- **Espacements hors grille** (la maquette utilise des demi-pas de 4 dp) : 2 → `space1` (4) ; 6 → `space2` (8) ; 10 → `space3` (12) ;
  14 → `space4` (16) ; 18 → `space5` (20) ; 26 → `space6` (24) ; 28 → `space8` (32) ; 36 → `space10` (40). Les marges et les gouttières
  du PC sont donc de 2 dp plus larges que la maquette par endroits.
- **Rayons hors jeton** : 6 et 10 → `radiusSm` (8). 20 → `radiusLg`, 999 → `ArdoisePillShape` (`radiusFull`), 8 → `radiusSm`.
- Les couleurs des notes (`--n-*`) ne sont pas des jetons du design commun : ce sont celles de Notes, déjà dans `:shared` (`NoteColor`, valeurs
  claire et sombre) et appliquées par `noteColor(color, dark, default)` (`main/NoteSections.kt`). Les 11 valeurs claires et les 11 sombres de la
  maquette sont identiques à `NoteColor` (vérifié).

## Jetons ajoutés dans Commons (sous-étape 01)

Commit à part dans `../commons` (branche `klaver`), uniquement des ressources XML (`values/`, `values-night/`) : l'app Android ne les
utilise pas et son apparence ne change pas.

### Couleurs (`ardoise_colors.xml`, clair, sombre, et variante `_hc` pour le contraste élevé)

| Jeton Commons          | Kotlin (`ArdoiseTheme.colors.`) | Clair       | Sombre      | Clair `_hc` | Sombre `_hc` | Remplace (maquette)        | Rôle |
| ---------------------- | ------------------------------- | ----------- | ----------- | ----------- | ------------ | -------------------------- | ---- |
| `ardoise_surface_nav`  | `surfaceNav`                    | `#E9E9EE`   | `#18181B`   | `#F2F2F5`   | `#000000`    | `--side`                   | fond du menu de navigation à gauche |
| `ardoise_surface_tabs` | `surfaceTabs`                   | `#E9E9EE`   | `#141417`   | `#F2F2F5`   | `#000000`    | `--tabs`                   | fond de la barre des onglets |
| `ardoise_hover`        | `hover`                         | `#0F111114` | `#14F5F5F7` | `#1A000000` | `#1AFFFFFF`  | `--hover`                  | lavis de survol et fond discret (ink à environ 6 % en clair, 8 % en sombre) |

(valeurs au format Android `#AARRGGBB` ; la maquette les écrit en CSS `#RRGGBBAA`.) Les variantes `_hc` n'existent pas dans la maquette : choix
de cette sous-étape, voir « Choix à vérifier ».

### Dimensions (`ardoise_dimens.xml`)

| Jeton Commons                | Kotlin (`ArdoiseDimens.`) | Valeur | Remplace (maquette)                                     |
| ---------------------------- | ------------------------- | ------ | ------------------------------------------------------- |
| `ardoise_control_xs`         | `controlXs`               | 24 dp  | `.mini`, `.x` (24), `.tag` (22, écart 2)                |
| `ardoise_icon_xs`            | `iconXs`                  | 16 dp  | `.ic.sm`                                                |
| `ardoise_side_width`         | `sideWidth`               | 232 dp | `.side` `flex: 0 0 232px`                               |
| `ardoise_list_pane_width`    | `listPaneWidth`           | 420 dp | `.list` `flex: 0 0 420px`                               |
| `ardoise_nav_row_height`     | `navRowHeight`            | 36 dp  | `.nav` `height: 36px`                                   |
| `ardoise_tab_bar_height`     | `tabBarHeight`            | 42 dp  | `.tabs` `height: 42px`                                  |
| `ardoise_tab_height`         | `tabHeight`               | 36 dp  | `.tab.on` (36) ; l'onglet inactif fait `tabHeight - lineWidth` (35) |
| `ardoise_tab_max_width`      | `tabMaxWidth`             | 240 dp | `.tab` `max-width: 240px`                               |
| `ardoise_toolbar_height`     | `toolbarHeight`           | 50 dp  | `.edbar` `height: 50px`                                 |
| `ardoise_card_column_min_width` | `cardColumnMinWidth`   | 200 dp | `.solo .cards.grid` `columns: 4 200px`                  |
| `ardoise_card_image_height`  | `cardImageHeight`         | 80 dp  | `.img` `height: 80px`                                   |

### Icône

Aucune icône n'est à ajouter dans Commons : sur les 33 icônes de la maquette, 32 sont des `ardoise_ic_*` de Commons (tracé identique à
la maquette, vérifié) et `sticky_note_2` est déjà dans Notes (`android/src/main/res/drawable/ardoise_ic_sticky_note_2.xml`, tracé
identique), donc déjà générée (`ArdoiseIcons.StickyNote2`, alias `NotesIcons.Notebook`). `save` (maquette) n'est plus utile.

## Variables CSS de `.app`

| Variable de la maquette                                     | Jeton du design commun (PC)                                         | Remarque |
| ----------------------------------------------------------- | ------------------------------------------------------------------- | -------- |
| `--bg`                                                      | `colors.bg`                                                         | identique (clair `#F2F2F5`, sombre `#111113`) |
| `--surface`                                                 | `colors.surface`                                                    | identique |
| `--raised`                                                  | `colors.surfaceRaised`                                              | identique |
| `--high`                                                    | `colors.surfaceHigh`                                                | identique |
| `--line`                                                    | `colors.line`                                                       | identique |
| `--line-strong`                                             | `colors.lineStrong`                                                 | identique |
| `--ink`, `--ink-2`, `--ink-3`                               | `colors.ink`, `colors.inkSecondary`, `colors.inkTertiary`           | identiques |
| `--success`                                                 | `colors.success`                                                    | identique |
| `--side`                                                    | `colors.surfaceNav`                                                 | **ajouté** |
| `--tabs`                                                    | `colors.surfaceTabs`                                                | **ajouté** |
| `--hover`                                                   | `colors.hover`                                                      | **ajouté** |
| `--well` (fond de la colonne des notes)                     | `colors.bg`                                                         | `--well` vaut `--bg` en clair et en sombre : pas de jeton |
| `--title` (barre de titre dessinée)                         | aucun                                                               | la maquette ne s'en sert pas (la fenêtre garde la barre du système) : non ajouté, comme demandé |
| `--shadow`                                                  | aucun                                                               | déclarée mais jamais lue dans la maquette ; les menus et dialogues gardent l'élévation du design commun (`floatElevation`) |
| `--accent`, `--on-accent`, `--accent-soft`, `--on-accent-soft` | `colors.accent`, `onAccent`, `accentSoft`, `onAccentSoft`        | identiques, pour Menthe (`#007A55`…), Océan, Lavande, Corail, Ambre en clair et en sombre (vérifié ligne à ligne avec `ArdoiseAccent`) |
| `--n-coral` … `--n-clay` (11)                               | `NoteColor.CORAL.light` / `.dark` … (`:shared`), via `noteColor(…)` | identiques à Notes |
| `font-family: Figtree`                                      | `ardoiseFontFamily()` (via `ArdoiseTheme`)                          | police de Commons, déjà copiée par le générateur |
| `-webkit-font-smoothing`                                    | rien                                                                | rendu du système |

Contraste élevé : la maquette ne le montre pas ; les trois couleurs ajoutées ont leur variante `_hc` (voir plus haut), le reste suit les
variantes `_hc` du design commun.

## Classes et styles de la maquette

### Texte

| Classe ou style de la maquette                             | Taille / interligne / graisse                | Style commun (`ArdoiseTheme.textStyles.`)                     | Écart accepté |
| ---------------------------------------------------------- | -------------------------------------------- | ------------------------------------------------------------- | ------------- |
| `h1` « Notes » (titre de la colonne)                       | 24 / 30 / 650, -0,01 em                      | `title`                                                       | aucun, exact |
| `.cap` (Étiquettes, Épinglées, Autres)                     | 12 / 16 / 600, +0,06 em, capitales, ink-2    | `captionSection` (`captionSectionAllCaps`)                    | graisse 500 au lieu de 600, interlettre +0,02 au lieu de +0,06 |
| `.open` (titre d'une carte)                                | 15 / 20 / 600                                | `label`                                                       | aucun, exact |
| `.btn`                                                     | 14 / 600                                     | `label`                                                       | 15 au lieu de 14 (1 sp) |
| `.nav` (ligne du menu)                                     | 14 / 500 ; sélectionnée 600                 | `subtext`, graisse `ArdoiseIntegers.weightMedium` (`weightSemibold` si sélectionnée) | aucun |
| `.nav .count`                                              | 13 / 500, ink-2                              | `subtext` en `weightMedium`, `inkSecondary`                   | 14 au lieu de 13 |
| `.nav.dev` (appareil), `.dev .state`                       | 13 / 500 ; 12 / 500                          | `subtext` ; `caption` (medium)                                | 14 au lieu de 13 |
| `.txt` (texte d'une carte), `.item`                        | 13,5 / 20                                    | `subtext`                                                     | 14 au lieu de 13,5 |
| `.txt.dim` « + 1 élément coché »                           | 12,5 / 20, ink-2                             | `caption`, `inkSecondary`                                     | 12 au lieu de 12,5 |
| `.tag`                                                     | 12 / 500, ink-2                              | `caption`                                                     | aucun |
| `.pill`                                                    | 12,5, ink                                    | `caption`, `ink`                                              | 12 au lieu de 12,5 |
| `.tb` (titre d'un onglet)                                  | 13,5 / 500 ; actif 600                       | `subtext` en `weightMedium` ; actif `weightSemibold`          | 14 au lieu de 13,5 |
| `.chip` (étiquette dans le document)                       | 14 / 500                                     | `subtext` en `weightMedium`                                   | aucun |
| `.search` (champ de recherche)                             | 14, ink-2                                    | `subtext`, `placeholder`                                      | aucun |
| `.kbd`                                                     | 12 / 18 / 500, ink-2                         | `caption`                                                     | interligne 16 au lieu de 18 |
| Date du document (« Modifiée aujourd'hui… »)               | 13, ink-2                                    | `subtext`, `inkSecondary`                                     | 14 au lieu de 13 |
| `h2` titre du document                                     | 30 / 36 / 700, -0,015 em                     | `ArdoiseTheme.textStyles.documentTitle` (`TextAppearance.Ardoise.DocumentTitle`, ajouté dans Commons en 11) | 30 / 36 / 700, -0,015 em ; remplace le `title` × 1,25 de 01 |
| `.edbody p` (texte de la note)                             | 16 / 26                                      | `body`                                                        | interligne 24 au lieu de 26 |
| `.edbody code` (chasse fixe)                               | monospace 14,5                               | `FontFamily.Monospace` comme `RichTextStyles.kt`              | pas de police mono dans le design commun (JetBrains Mono et DejaVu Sans Mono ne sont pas copiées) |

Graisses : 400 `weightRegular`, 500 `weightMedium`, 600 `weightSemibold`, 650 `weightTitle`, 700 `weightBold`.

### Dimensions des composants

| Classe ou style de la maquette                            | Valeur de la maquette                | Jeton du design commun (PC)                     | Écart accepté |
| --------------------------------------------------------- | ------------------------------------ | ----------------------------------------------- | ------------- |
| `.ic` (icône par défaut)                                  | 20                                   | `iconSmall` (20)                                | aucun |
| `.ic.sm`                                                  | 16                                   | `iconXs` (16, ajouté)                           | aucun |
| `.ic.xs`                                                  | 14                                   | non utilisé dans la maquette                    | — |
| `.btn` (bouton « Nouvelle note »)                         | hauteur 38, rayon 999, `0 16 0 14`   | `controlMd` (40), `ArdoisePillShape`, `space4` / `space4` | 2 dp de hauteur, 2 dp à gauche |
| `.btn` écart icône / texte                                | 8                                    | `space2`                                        | aucun |
| `.ibtn` (bouton icône)                                    | 34 × 34, rond                        | `controlSm` (32)                                | 2 dp |
| `.ibtn.fmt`                                               | rayon 8                              | `radiusSm`                                      | aucun |
| `.mini`, `.x`                                             | 24 × 24, rayon 6                     | `controlXs` (24, ajouté), `radiusSm`            | rayon 8 au lieu de 6 |
| `.seg` (grille / liste)                                   | rond, `padding: 3`, `gap: 2`         | `ArdoiseSegmentedControl` ; `ArdoisePillShape`, fond `surfaceHigh` | 3 → `space1` (4), gap 2 → 4 |
| `.seg button`                                             | 32 × 34, rond, actif `accentSoft`    | `controlSm` (32) de côté                        | largeur 32 au lieu de 34 |
| `.search`                                                 | hauteur 38, rond, fond `surfaceHigh`, `0 10 0 12`, `gap: 10` | `controlMd` (40), `ArdoisePillShape`, `space3` / `space3` / `space3` | 2 dp de hauteur |
| `.tag`                                                    | hauteur 22, rayon 8, `0 8`, fond `hover` | `controlXs` (24), `radiusSm`, `space2`, `colors.hover` | 2 dp de hauteur |
| `.pill`                                                   | hauteur 26, rayon 8, `0 10`, gap 6, fond `hover` | `controlXs` (24), `radiusSm`, `space3`, `space2`, `colors.hover` | 2 dp de hauteur |
| `.chip`                                                   | hauteur 30, rayon 8, `0 12`, gap 6, fond `surfaceHigh` | `controlSm` (32), `radiusSm`, `space3`, `space2` | 2 dp de hauteur |
| `.chip.add`                                               | bord pointillé 1 `lineStrong`, fond transparent | `lineWidth`, `colors.lineStrong` (pointillé : pas de jeton, tracé du composant 02) | — |
| `.nav`                                                    | hauteur 36, rayon 10, `0 10`, gap 12 | `navRowHeight` (36, ajouté), `radiusSm`, `space3`, `space3` | rayon 8 au lieu de 10 ; marge 12 au lieu de 10 |
| `.nav.on`                                                 | fond `accentSoft`, texte `onAccentSoft` | `colors.accentSoft`, `colors.onAccentSoft`   | aucun |
| `.nav:hover`, `.ibtn:hover`, `.mini:hover`, `.x:hover`    | fond `hover`                         | `colors.hover`                                  | aucun |
| `.nav.dev`                                                | `padding-left: 12`, gap 10           | `space3`, `space3`                              | gap 12 au lieu de 10 |
| `.lblhead`                                                | hauteur 28, `padding: 0 2 2 10`, gap 2 | `space1` ; hauteur 28 : `controlSm` (32)      | 4 dp de hauteur (à voir en 04) |
| `.sep`                                                    | 1 px `line`, marge `6 10`            | `ArdoiseListDivider` / `lineWidth`, `colors.line`, `space2` / `space3` | marges 8 / 12 |
| `.side`                                                   | 232, fond `side`, gap 18, `padding: 14 10 10` | `sideWidth` (232, ajouté), `surfaceNav`, `space5`, `space4` / `space3` / `space3` | gap 20, marges +2 |
| `.nav` groupes (colonne)                                  | gap 2                                | `space1`                                        | 4 au lieu de 2 |
| `.list` (colonne des notes)                               | 420, fond `well`, bord droit 1 `line` | `listPaneWidth` (420, ajouté), `colors.bg`, `lineWidth`, `colors.line` | aucun |
| en-tête de la colonne                                     | `padding: 16 14 12`, gap 12, ligne de recherche gap 6 | `space4` / `space4` / `space3`, `space3`, `space2` | 14 → 16 ; 6 → 8 |
| `.cards`                                                  | `padding: 0 14`, 2 colonnes, `column-gap: 10`, carte `margin-bottom: 10` | `space4`, 2 colonnes, `space3`, `space3` | +2 dp |
| `.solo .cards.grid`                                       | `columns: 4 200px` (jusqu'à 4 colonnes d'au moins 200) | `cardColumnMinWidth` (200, ajouté)    | — |
| `.solo .cards.list`                                       | `max-width: 640`, centré             | `readingMaxWidth` (640)                         | aucun |
| `.card`                                                   | rayon 20, fond `surface`, `padding: 12 14`, gap 6, ombre de survol 1 `lineStrong`, sélection 2 `accent` | `radiusLg`, `colors.surface` (ou `noteColor`), `space3` / `space4`, `space2`, `lineWidth` + `lineStrong`, `controlBorder` + `accent` (`ArdoiseCard(selected = true)`) | +2 dp de marge et d'écart |
| `.thumbs` / `.img`                                        | grille 2 colonnes (3 en liste), gap 2, `margin: -12 -14 2`, hauteur 80 | `cardImageHeight` (80, ajouté), `space1`, marges négatives = le padding de la carte | gap 4 au lieu de 2 |
| `.item` (élément de liste dans une carte)                 | gap 6, 13,5 / 20, case 16               | `space2`, `subtext`, `iconXs`                  | +2 dp |
| `.tags`                                                   | gap 6                                | `space2`                                        | +2 dp |
| `.pane` (éditeur)                                         | fond `surface`                       | fond de la note (`noteColor`), décision de l'utilisateur du 14/11 | voulu : l'éditeur garde la couleur de la note |
| `.tabs`                                                   | hauteur 42, fond `tabs`, bord bas 1 `line`, gap 4, `padding: 0 8 0 0` | `tabBarHeight` (42, ajouté), `surfaceTabs`, `lineWidth`, `colors.line`, `space1`, `space2` | aucun |
| `.tab`                                                    | hauteur 35 (36 actif), rayon haut 10, bord 1 `line`, fond `hover`, `max-width: 240`, actif fond `surface`, survol `high` | `tabHeight` − `lineWidth` / `tabHeight`, `radiusSm`, `lineWidth`, `colors.line`, `colors.hover`, `tabMaxWidth`, `colors.surface` / fond de la note, `colors.surfaceHigh` | rayon 8 au lieu de 10 |
| `.tb`                                                     | gap 8, `padding: 0 4 0 12`           | `space2`, `space1`, `space3`                    | aucun |
| `.tab.dirty` (disquette, italique)                        | —                                    | **retiré** (décision de l'utilisateur du 14/11) ; l'onglet montre l'icône du type de note | — |
| `.edbar`                                                  | hauteur 50, `padding: 0 12`, gap 2, bord bas 1 `line` | `toolbarHeight` (50, ajouté), `space3`, `space1`, `lineWidth`, `colors.line` | gap 4 au lieu de 2 |
| `.vsep`                                                   | 1 × 20, `line`, marge `0 6`          | `lineWidth`, `iconSmall` (20), `colors.line`, `space2` | marge 8 au lieu de 6 |
| `.doc`                                                    | `max-width: 640`, `padding: 32 36 24` | `readingMaxWidth`, `space8` / `space10` / `space6` | 36 → 40 |
| titre du document / ligne d'étiquettes                    | marges 14 / 28 ; date marge 10       | `space4`, `space8`, `space3`                    | +2 à +4 dp |
| `.edbody p`                                               | marge basse 4                        | `space1`                                        | aucun |
| `.content`, `.win`, `.body`                               | flex ; fenêtre `min-height: 560`     | choix de 04 (cadre) ; pas de jeton              | — |
| `@media (max-width: 900px)`                               | les trois zones passent l'une sous l'autre | choix de 04 (comportement en fenêtre étroite) | — |
| `.titlebar`                                               | 32, jamais affichée                  | aucun (barre du système)                        | — |
| `:focus-visible`                                          | contour 2 `accent`, décalage 2       | `ardoiseFocusRing`, `focusRingWidth`, `focusRingGap` | aucun |
| `.btn.filled:hover`                                       | `brightness(1.06)`                   | calque d'état d'`ArdoiseButton`                 | rendu du survol propre au design commun |
| `button:disabled` (`opacity: .38`)                        | 0,38                                 | `stateDisabled` (0,38)                          | aucun |
| `.ibtn.on` (épingle active)                               | fond `accentSoft`, texte `onAccentSoft` | `colors.accentSoft`, `colors.onAccentSoft` (`ArdoiseIconButton` à deux états) | aucun |

### Couleurs d'usage

| Usage dans la maquette                                    | Jeton du design commun |
| --------------------------------------------------------- | ------------- |
| texte courant, titres                                     | `ink` |
| texte secondaire (`.dim`, `.nav .ic`, compteurs, dates)   | `inkSecondary` |
| icône discrète (`.mini`)                                  | `inkTertiary` |
| fond d'une carte sans couleur, fond du document           | `surface` |
| champ de recherche, bascule grille / liste, `.chip`       | `surfaceHigh` |
| fond du menu de gauche                                    | `surfaceNav` |
| fond de la barre des onglets                              | `surfaceTabs` |
| onglet inactif, `.tag`, `.pill`, survol des lignes et boutons | `hover` |
| bord des onglets et séparateurs                           | `line` |
| bord pointillé « + Étiquette », survol de carte           | `lineStrong` |
| bouton plein, lien, sélection de carte                    | `accent` (+ `onAccent`) |
| ligne ou bouton actif                                     | `accentSoft` (+ `onAccentSoft`) |
| état « À jour » de l'appareil                             | `inkSecondary` (comme la maquette) ; `success` reste disponible |

## Icônes de la maquette

Toutes les icônes ont leur équivalent exact (tracé identique) :

| Icône de la maquette | `ArdoiseIcons.` | | Icône de la maquette | `ArdoiseIcons.` |
| --- | --- | --- | --- | --- |
| `sticky_note_2` | `StickyNote2` (Notes) | | `format_strikethrough` | `FormatStrikethrough` |
| `checklist` | `Checklist` | | `code` | `Code` |
| `notifications` | `Notifications` | | `link` | `Link` |
| `label` | `Label` | | `check_circle` | `CheckCircle` |
| `archive` | `Archive` | | `mobile` | `Mobile` |
| `delete` | `Delete` | | `close` | `Close` |
| `visibility_off` | `VisibilityOff` | | `check_box_outline_blank` | `CheckBoxOutlineBlank` |
| `settings` | `Settings` | | `keyboard_arrow_down` | `KeyboardArrowDown` |
| `search` | `Search` | | `grid_view` | `GridView` |
| `sort` | `Sort` | | `view_agenda` | `ViewAgenda` |
| `edit` | `Edit` | | `add` | `Add` |
| `keep` | `Keep` | | `keep_fill` | `KeepFill` |
| `more_vert` | `MoreVert` | | `palette` | `Palette` |
| `attach_file` | `AttachFile` | | `play_arrow_fill` | `PlayArrowFill` |
| `undo` | `Undo` | | `redo` | `Redo` |
| `format_bold` | `FormatBold` | | `format_italic` | `FormatItalic` |
| `save` | non utilisée (retirée avec l'indicateur d'enregistrement) | | | |

Toutes les icônes de Commons sont générées dans `ArdoiseIcons` : aucune action pour en citer une dans le code du PC.
