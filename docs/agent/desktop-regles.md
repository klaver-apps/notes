# Règles et repères (desktop)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

- **Dossier de données** : option `--data-dir <dossier>`, sinon variable `NOTES_DATA_DIR`, sinon `$XDG_DATA_HOME/com.klaver.notes`
  (par défaut `~/.local/share/com.klaver.notes`, le vrai dossier de l'utilisateur : jamais pendant les essais). `:desktop:test` fixe
  `NOTES_DATA_DIR` sur `desktop/build/tmp/test-data` ; les tests créent leurs propres dossiers temporaires. Une seule app par
  dossier de données (voir [desktop-bureau-paquet.md](desktop-bureau-paquet.md)).
- **Dossier d'essai** (sous-étape 23) : un dossier de données n'est un dossier d'essai que s'il porte la marque `.notes-trial`,
  posée par l'option **`--trial`** au premier lancement (dossier neuf seulement ; refusée, code 2, pour le dossier par défaut de
  l'utilisateur et pour un dossier qui contient déjà une base sans la marque), par les scripts d'essai, par `captureWindow` et
  par les tests (`TestDataDir`, `NotesStorage.markTrialDirectory`). Là seulement `--sample-data` et les commandes d'essai de
  `--control` (`data dump`, `pairing open | accept`, `note …`, `backup …`…) sont acceptés. Tout autre dossier est celui d'un
  utilisateur, où qu'il soit. Un dossier d'essai fait avant cette règle : le supprimer, ou y créer le fichier `.notes-trial`.
- **Codes de sortie** : 0 arrêt normal ; 1 capture ratée ou commande `--control` refusée ; 2 option invalide ou `--trial` refusé ;
  3 aucune app lancée pour `--control` ;
  4 dossier de données déjà ouvert par une autre app (qui ne peut pas prendre le relais) ; 5 clé introuvable ou base illisible (rien
  n'est supprimé).
- **Journal** : sortie d'erreur et `<dossier de données>/logs/notes-desktop.log`. `NOTES_SYNC_TRACE=1` y ajoute le type et la taille
  de chaque message de la synchro (jamais son contenu).
- **Captures** : jamais d'outil de capture du système (`spectacle`, `grim`, `import`…), seulement `captureWindow`/`--capture` ou les
  tests Roborazzi. Le journal donne la taille de la fenêtre, l'échelle (HiDPI) et le rendu utilisé. La fenêtre d'une capture ne prend
  pas le focus (l'utilisateur continue de taper ailleurs) ; préférer quand même les tests hors écran, et éviter d'ouvrir la fenêtre en
  série.
- **Arrêt avec fenêtre** : `Main.kt` arrête lui-même le processus quand l'app est quittée (synchro fermée, courte attente, code
  de sortie) ; une fenêtre fermée avec l'icône de la barre système affichée laisse l'app en fond (voir [desktop-bureau-paquet.md](desktop-bureau-paquet.md)). Ne pas
  revenir à l'arrêt immédiat par Compose (`exitProcessOnExit`) : le processus se bloque une fois sur deux.
- **Wayland et échelle** (sous-étape 24b) : l'app tourne par XWayland (`XToolkit`, rendu OpenGL). Réglage KDE « Applications X11 :
  appliquer la mise à l'échelle elles-mêmes » actif (celui de l'utilisateur) : l'app lit l'échelle du bureau dans les XSETTINGS
  (`Gdk/UnscaledDPI`, `DesktopScale`) et agrandit son contenu par la densité de Compose (`UiScale`, ×1,15 ici) : net. Réglage inactif :
  KWin agrandit l'app (un peu floue), l'app reste à l'échelle 1. `--ui-scale <f>` force l'échelle (`1` : jamais). `--window-system
  wayland` (`NOTES_WINDOW_SYSTEM`) : `WLToolkit` du JBR, Compose dans une fenêtre Swing (`PanelWindow`), net sans le réglage mais
  dessiné ×2 par le processeur (23 im/s en plein écran, contre 180) : option seulement. Comparer les rendus : `scripts/essai-rendu-net.sh`.
- **Glisser-déposer depuis le bureau** (P6 de 21c) : un `DragAndDropTarget` de Compose se fait **une fois** (`remember`, valeurs
  lues par `rememberUpdatedState`), jamais dans le corps d'un composable ni d'une fonction `Modifier` : Compose ne donne le glisser
  qu'aux cibles interrogées à son début, une cible recréée par une recomposition fait refuser les fichiers (pointeur « interdit »).
  La position d'un événement AWT se change en pixels par l'échelle d'AWT, jamais par la densité de la composition (`UiScale`).
  Sous X11, le glissement horizontal du pavé tactile n'est pas une molette pour AWT (boutons 4 et 5 pressés) : voir
  [desktop-editeur](desktop-editeur.md), barre d'onglets. Tester avec de vrais événements AWT (`DesktopDrag` des tests).
- **Formats de la session** : toute date, heure ou nombre affiché suit les préférences de l'utilisateur, pas la langue de l'app
  (qui ne donne que les mots : noms des mois et des jours, AM/PM). Tout passe par `integration/SystemFormats` : `dateFormat`, `shortDateFormat` (date sans année),
  `timeFormat`, `dateTimeFormat`, `percent`, `calendarLocale` (calendriers : premier jour), `clockIs24Hours` ; jamais
  `DateFormat.get*Instance`, `DateTimeFormatter.ofLocalized*` ni `NumberFormat.get*Instance` ailleurs (`SystemFormatsUsageTest`
  échoue). Un format fixe qui n'est pas une date affichée (nom de fichier, journal, import) reste un `SimpleDateFormat` à motif.
  Lecture au lancement (`SystemFormats.detect()` dans `Main.kt`, pas pour une capture) : sur KDE, l'horloge de Plasma
  (`use24hFormat`, `firstDayOfWeek` de `plasma-org.kde.plasma.desktop-appletsrc`) puis la région (`LC_TIME`, `LC_NUMERIC`, `LANG`
  de `plasma-localerc`, qui passent avant l'environnement : chez l'utilisateur, `LC_ALL=en_US.UTF-8` masque sa région `fr_FR`) ;
  sur GNOME, `clock-format` (`gsettings`) ; sinon `LC_ALL`, `LC_TIME`/`LC_NUMERIC`, `LANG`. Les motifs viennent de la locale des
  dates de la session, les mots de celle de l'app (`DateFormatSymbols`). Dans les tests, tout reste `null` (la langue décide,
  images stables) ; un test qui règle `SystemFormats` appelle `SystemFormats.reset()` à la fin. Tests : `SystemFormatsTest`.
  Limite : un motif qui cite un mot de sa langue (`'de'` en espagnol, FULL) le garde tel quel.
- **Hook pre-commit** (`.scripts/pre-commit`) : formate les `.kt` indexés des trois modules (`:<module>:ktfmtPrecommit`).
- **Design commun sur le PC** : jamais de valeur de token, d'icône, de chaîne ou de police recopiée dans `desktop/` (seule exception :
  l'icône de l'app, `com.klaver.notes.png`, voir [desktop-bureau-paquet.md](desktop-bureau-paquet.md)).
  Thème `ArdoiseTheme` et composants `Ardoise*` dans `desktop/src/main/kotlin/com/klaver/notes/desktop/ardoise/` ; jetons
  générés (`ArdoiseColors`, `ArdoiseDimens`, `ArdoiseTextStyles`, `ArdoiseIcons`, `NotesIcons`…) ; textes par
  `stringResource(Res.string.x)` (paquet `com.klaver.notes.desktop.resources`), tirés des chaînes de Notes Android (et de
  Commons quand Notes ou le PC s'en servent). Un texte propre au PC va aussi dans `android/src/main/res/values*/strings.xml`
  (blocs commentés « app PC », clés `desktop_*`, inutilisés sur le téléphone ; exemple : écran « Appareils »,
  `sync/DevicesScreen.kt`). Galerie : `ArdoiseGallery` (images `desktop/src/screenshots/ArdoiseGallery_*`).
  `ArdoiseButton` a la taille `ArdoiseButtonSize.Small` (control-sm, texte subtext sur une ligne, coupé par « … » s'il manque
  de place) : le bouton d'une barre d'outils (`.dbtn.s` de la maquette des documents, barre du mode édition, P1 de 21c).
  Commons l'a aussi depuis le tour de correction 6 de 21b (« Terminer · N » de la caméra, MA7 de 21d), mêmes valeurs.
  `ArdoiseProgressIndicator(linear = true)` est l'accent posé sur sa piste, comme `.ar-progress-linear` : sans l'écart ni le point
  d'arrêt de Material 3 (`gapSize = 0.dp`, `drawStopIndicator = {}`, comme Commons ; MP24 de 21d, test
  `ArdoiseProgressIndicatorTest`).
  Infobulle (`ArdoiseTooltip`, 600 ms de survol) : à côté de l'élément, centrée sur lui, **jamais dessus** (elle prendrait ses
  clics) : dessous par défaut, au-dessus avec `above = true`, de l'autre côté s'il manque de place dans la fenêtre
  (`BesidePositionProvider`, P17 de 21c ; le placement près du pointeur de `TooltipArea` la remontait sur lui en bas de la
  fenêtre). `ArdoiseToolButton(tooltip = false)` : un bouton sans bulle. Tests : `ArdoiseTooltipTest`, `hoverTooltip` des tests
  (`editor/document/TooltipTesting.kt`, survol puis horloge avancée).
  Couleurs d'un thème fixé (ce qui est dessiné sur une page de papier, toujours claire, ou sur une photo) : `ardoisePalette(dark)`
  (jetons du thème clair ou sombre avec l'accent de l'app), jamais une valeur recopiée (badges des documents, 21d de
  `archive/document-scanning`). Boutons texte à côté d'un bouton plein, en encre (`.dbtn.t` des maquettes) : `ArdoiseInkButtons` ;
  `ArdoiseDialog(confirmFilled = true)` met le bouton de confirmation en plein et les autres en encre, en petits boutons
  (`neutralIcon` : icône du bouton à part) ; `ArdoiseTextField(readOnly = true)` montre une valeur dans un champ à bord.
  Menu du clic droit dans un texte (couper, copier, coller, tout sélectionner) : `ArdoiseTheme` remplace celui de Compose (gris,
  en anglais) par `ArdoiseContextMenuRepresentation` (`LocalContextMenuRepresentation`, menu compact : lignes `controlSm`, texte
  `subtext`) et ses mots par ceux de l'app (`LocalLocalization`). Test et images : `ArdoiseContextMenuTest`.
  Séparateurs (séparateurs de Commons `c628f3c51`, reportés au 21e de `archive/document-scanning`) : un menu
  (`ArdoiseDropdownMenu`, `ArdoiseMenuPanel`, `ArdoisePopover`, menu du clic droit) a un fin bord `line` (surface-edge en
  contraste élevé, `ardoiseMenuBorder()`) et un trait de toute la largeur entre ses groupes ; `ArdoiseListDivider` est en
  retrait de space-4 des deux côtés, ou, avec une icône de tête, aligné sur le texte jusqu'au bord de fin ;
  `ArdoiseTopAppBar(scrolled)` prend la couleur `bar` et un trait `line` dessous quand le contenu passe sous elle
  (`ArdoiseTopBarScrollLine`, réglages et appareils : `scroll.canScrollBackward`) ; l'état de survol d'une pastille de
  l'accent est sur son rond. La barre de navigation du bas et le choix exclusif en feuille de Commons n'ont pas d'équivalent
  sur le PC. Test : `ArdoiseSeparatorsTest`, images `ArdoiseGallery_*`.
  Mode d'emploi : `archive/app-linux-synchro/08-design-compose.md`.
- **Anneau de focus** (09b) : `Modifier.ardoiseFocusRing` (`ArdoiseTheme.kt`) ne dessine l'anneau que si l'élément a le focus **et** que
  le dernier geste est au clavier (`LocalInputModeManager`, comme `:focus-visible` du web) : Tab et flèches l'affichent, un clic de
  souris non, et ce pour tous les éléments qui l'utilisent. Tout nouveau composant cliquable prend ce modificateur (jamais un anneau
  fait à la main), la rangée d'un enregistrement audio (`AudioRow`) comprise (sous-étape 11). Test : `ArdoiseFocusRingTest` (clé de sémantique `FocusRingShownKey`). Le calque d'état « focus » du ripple
  (`stateFocus`, 10 %) n'est pas touché. Les champs de texte gardent leur bord de focus.
