# 01 Jetons de la maquette

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : —. Statut : tableau de la spec.

## Objectif

Chaque valeur visuelle de la maquette (couleur, dimension, rayon, style de texte, icône) correspond à un jeton ou une icône du design commun
généré pour le PC. Ce qui manque est ajouté **dans Commons** (décision de l'utilisateur), puis généré par `:desktop:generateArdoise`. La
table de correspondance écrite ici sert à toutes les sous-étapes d'interface.

## À lire avant de commencer

1. `CLAUDE.md` (section « App Linux (desktop) », « Design commun sur le PC »), `AGENTS.md` (Commons, design commun, règle « jamais de valeur
   recopiée »).
2. Ce fichier, puis `archive/design/app-linux/implementation.md`.
3. `archive/design/app-linux/maquette.html` (le `<style>` en tête : variables `--…` des thèmes clair et sombre, des accents, classes).
4. `archive/app-linux-synchro/08-design-compose.md` (comment le design commun est généré pour le PC).
5. Les sources des jetons : `../commons/commons/src/main/res/values*/` (couleurs et dimensions `ardoise_*`),
   `../commons/commons/src/main/kotlin/com/klaver/commons/compose/theme/ardoise/ArdoiseColors.kt`, le générateur
   `desktop/src/ardoiseGenerator/`, et ce qu'il produit : `desktop/build/generated/ardoise/kotlin/…/ardoise/` (`ArdoiseColorTokens.kt`,
   `ArdoiseDimens.kt`, `ArdoiseTypeTokens.kt`, `ArdoiseIcons.kt`, `NotesIcons.kt`).

## Contexte utile

- Déjà constaté : `--bg`, `--surface`, `--high` (`surfaceHigh`), `--line`, `--line-strong`, `--ink*`, `--accent*`, `--success` existent ;
  `--side` (menu, `#e9e9ee` en clair, `#18181b` en sombre), `--title`, `--tabs` (barre d'onglets), `--hover` (survol, `ink` à environ
  6 %) et `--well` (fond de la colonne, `= bg` ?) ne sont pas des jetons de la palette claire normale. Les couleurs des notes `--n-*` sont
  celles des notes de Notes (déjà dans l'app : `noteColor`). Vérifier les quatre palettes (clair, sombre, contrastes élevés).
- `--title` sert à une barre de titre que la maquette dessine mais n'utilise pas (la fenêtre a la barre du système) : ne pas l'ajouter
  si rien ne s'en sert.
- Icônes de la maquette (Material Symbols de Commons) : `sticky_note_2`, `checklist`, `notifications`, `label`, `archive`, `delete`,
  `visibility_off`, `settings`, `search`, `sort`, `grid_view`, `view_agenda`, `edit`, `add`, `keep`, `keep_fill`, `more_vert`, `palette`,
  `attach_file`, `play_arrow_fill`, `undo`, `redo`, `format_bold`, `format_italic`, `format_strikethrough`, `code`, `link`,
  `check_circle`, `mobile`, `close`, `check_box_outline_blank`, `keyboard_arrow_down`. `save` n'est plus utile (pas d'indicateur
  d'enregistrement, décision de l'utilisateur).
- Les icônes du PC sont tirées de ce qui est utilisé (`ardoiseScanDirs` de `desktop/build.gradle.kts`) : une icône de Commons pas encore
  utilisée apparaît dès qu'un code du PC la cite ; une icône absente de Commons s'y ajoute.
- Un changement des composants communs de Commons fait échouer `:desktop:checkArdoiseSources` : `updateArdoiseSources` seulement après
  avoir reporté le changement dans les composants du PC (ici, on ajoute des jetons : en principe sans effet sur les composants).

## Tâches

1. Inventorier les valeurs du `<style>` de la maquette (couleurs, hauteurs, rayons, espacements, tailles et graisses de texte) et les
   icônes, et pour chacune trouver le jeton du design commun qui correspond (même valeur, ou valeur la plus proche si l'écart ne se voit pas).
2. Ajouter dans Commons (`../commons`, branche `klaver`) les jetons qui manquent, pour les quatre palettes, avec des noms dans le style
   du design commun (par rôle : par exemple fond de navigation, barre d'onglets, survol), et les icônes manquantes. Les brancher dans le
   générateur du PC si besoin (`desktop/src/ardoiseGenerator/`) pour qu'ils sortent dans `ArdoiseColors` / `ArdoiseDimens`.
3. Écrire la table de correspondance dans `archive/design/app-linux/implementation/correspondance-jetons.md` : variable ou valeur de la maquette →
   jeton du design commun (nom Kotlin sur le PC), avec les écarts acceptés.
4. Ne rien changer à l'interface du PC (les composants viennent en 02).

## Hors périmètre

Composants et écrans (02 et suivantes) ; Android (un jeton ajouté dans Commons ne doit rien changer à l'apparence de Notes Android).

## Conditions de succès

- `./gradlew :desktop:generateArdoise` : les nouveaux jetons sont dans `desktop/build/generated/ardoise/…`.
- `./gradlew :desktop:test :desktop:check assembleDebug ktfmtCheck` verts (avec `export JAVA_HOME=~/android-studio/jbr`).
- `correspondance-jetons.md` couvre toutes les variables et classes de la maquette.
- Deux commits : un dans `../commons` (jetons, icônes), un dans Notes (générateur s'il change, table de correspondance).

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (`archive/design/app-linux/implementation.md` : statut, commentaire bref), les sections
  ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

- **Statut** : `done`. Deux commits : Commons `574228a87` (branche `klaver`, ressources XML seulement) et Notes (table de
  correspondance, ce fichier, ligne du tableau). Non poussés. Aucun téléphone utilisé, aucune capture, `desktop/` non modifié.
- **Inventaire** : tout le `<style>` et les variables de `archive/design/app-linux/maquette.html` sont dans
  [correspondance-jetons.md](correspondance-jetons.md) (variables, textes, dimensions, couleurs d'usage, 33 icônes). Vérifié par script :
  les couleurs neutres, les cinq accents (clair et sombre) et les 11 couleurs de notes (clair et sombre) de la maquette sont identiques
  à Commons et à `NoteColor` (`:shared`) ; le tracé des 32 icônes de Commons est identique à celui de la maquette.
- **Ajouté dans Commons** (`../commons/commons/src/main/res/`) : couleurs `ardoise_surface_nav` (`--side`), `ardoise_surface_tabs`
  (`--tabs`), `ardoise_hover` (`--hover`), chacune en clair, sombre et `_hc` ; dimensions `ardoise_control_xs` (24), `ardoise_icon_xs`
  (16), `ardoise_side_width` (232), `ardoise_list_pane_width` (420), `ardoise_nav_row_height` (36), `ardoise_tab_bar_height` (42),
  `ardoise_tab_height` (36), `ardoise_tab_max_width` (240), `ardoise_toolbar_height` (50), `ardoise_card_column_min_width` (200),
  `ardoise_card_image_height` (80). Le générateur du PC n'a pas eu besoin de changement (il lit les `ardoise_*` génériquement) : ils sortent
  dans `ArdoiseColors.surfaceNav / surfaceTabs / hover` et `ArdoiseDimens.*`. Les fichiers Kotlin de Commons (`ArdoiseColor`, `ArdoiseColors.kt`,
  `ArdoiseTokens.kt`) ne sont pas modifiés : les nouveaux jetons n'existent que pour le PC (comme `ardoise_blur`, `ardoise_menu_*` avant
  eux, sans entrée dans `tokens.json`), `checkArdoiseSources` reste vert sans `updateArdoiseSources`.
- **Pas ajoutés** : `--well` (= `--bg` dans les deux thèmes), `--title` et `--shadow` (déclarées, jamais lues par la maquette), l'icône
  `sticky_note_2` (déjà dans Notes : `android/src/main/res/drawable/ardoise_ic_sticky_note_2.xml`, tracé identique, générée en
  `ArdoiseIcons.StickyNote2` ; l'ajouter à Commons faisait échouer le générateur « icônes de Notes qui masquent celles de Commons »).
- **Écart de format** : Android écrit `#AARRGGBB`, la maquette `#RRGGBBAA` : `--hover` clair `#1111140f` devient `#0F111114`, sombre
  `#f5f5f714` devient `#14F5F5F7`. (Une première version avec l'ordre CSS donnait un survol presque opaque ; corrigée avant le commit.)
- **Vérifications** (`export JAVA_HOME=~/android-studio/jbr`) : `:desktop:generateArdoise` ok (nouveaux jetons présents dans
  `desktop/build/generated/ardoise/…`) ; `assembleDebug` ok ; `:desktop:test` ok au premier passage ; `:desktop:check` et `ktfmtCheck` ok
  **sauf** `:desktop:ktfmtCheckScripts` qui échoue sur `desktop/build.gradle.kts` (fichier non modifié par cette sous-étape, déjà mal
  formaté au départ ; à corriger par `./gradlew ktfmtFormat` par qui touche à ce fichier, ou en 09) ;
  `:desktop:verifyRoborazziJvm` : toutes les images de la galerie passent, mais le passage a ensuite échoué sur `SyncHeadlessTest` et
  `SyncSynchronisationTest` (`NoClassDefFoundError: NoteEditorState$2`) parce que la sous-étape 03 modifiait `NoteEditorState.kt` au même moment
  (compilation concurrente), et un second essai a buté sur son travail en cours. À relancer une fois 03 terminée.
- **Pour la suite** : lire [correspondance-jetons.md](correspondance-jetons.md). Règle d'arrondi (hors grille de 4 dp et écart d'au plus 2 dp →
  jeton le plus proche, vers le haut à égalité) : les marges du PC seront de 2 dp plus larges que la maquette par endroits (cartes,
  gouttières). Le comportement en fenêtre étroite (`@media (max-width: 900px)`, bases flex 460 / 560) et les largeurs minimales sont laissés à 04.
  Le pointillé du bouton « + Étiquette » et le survol du bouton plein sont à tracer dans les composants de 02, sans jeton.

## Questions pour l'utilisateur

Aucune question bloquante.

## Choix à vérifier avec l'utilisateur en fin d'étape

- **Arrondi des valeurs hors jeton** (espacements et rayons de la maquette en demi-pas : 2, 6, 10, 14, 18, 26, 36 ; rayons 6 et 10 ;
  hauteurs 34, 38, 30, 26, 22) vers le jeton le plus proche, vers le haut à égalité, plutôt que d'ajouter des demi-pas à Commons. Raison :
  garder le design commun sur sa grille de 4 dp ; coût : cartes et gouttières 2 dp plus larges que la maquette. Pour coller à la
  maquette, ajouter `ardoise_space_half`, `_1_5`, `_2_5`, `_3_5` dans `ardoise_dimens.xml` et corriger les lignes concernées de
  `correspondance-jetons.md`.
- **Variantes contraste élevé inventées** pour les trois couleurs ajoutées (la maquette n'en montre pas) : menu et barre des onglets
  `#F2F2F5` en clair, `#000000` en sombre ; survol `#1A000000` / `#1AFFFFFF`. À changer dans `ardoise_colors.xml` de Commons (`values/` et
  `values-night/`).
- **Titre du document** (30 / 36 / 700 dans la maquette) : pas de style de 30 sp dans le design commun ; le PC garde le titre actuel (`title` ×
  1,25 par rapport au corps, `titleStyle()` de `NoteEditor.kt`). Alternative : ajouter un style `TextAppearance.Ardoise.DocumentTitle` dans Commons.
  **Changé en 11** : le style est ajouté dans Commons (`362f3acad`, 30 / 36 / 700, -0,015 em) et le titre du document le prend.
- **Jetons de mesure propres au bureau dans Commons** (11 dimensions) plutôt que des constantes dans `desktop/` : règle « jamais de valeur
  recopiée », décision de l'utilisateur du 14/11. Ils ne figurent pas dans `design-system/tokens.json` (hors dépôt Notes) : à y reporter si
  on le tient à jour.
- **`--hover` en jeton couleur** (6 % / 8 % d'ink, valeurs de la maquette) plutôt que `ink.copy(alpha = ArdoiseDimens.stateHover)` (8 %
  partout) : il sert aussi de fond fixe (étiquettes, onglets inactifs, pastilles).
- **Chasse fixe** : `FontFamily.Monospace` du système (comme l'éditeur actuel), pas JetBrains Mono ni DejaVu Sans Mono de la maquette.
