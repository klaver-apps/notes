# 08 Design commun en Compose

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 02. Statut : tableau de la spec.

## Objectif

L'app PC dispose du design commun en Compose, **généré depuis les sources de `../commons`** (jamais recopié à la main) : couleurs
(clair et sombre), couleurs d'accent, dimensions, typographie, valeurs entières et booléennes utiles, icônes, et les traductions de Notes.
Les composants de base utilisés par Notes Android ont leur équivalent Compose. Une modification du design commun dans Commons se retrouve sur le
PC après régénération.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md` (« UI Framework & Conventions » : règle de non-copie de Commons)
2. La spec : « Objectif », « Règles communes » (règle 3 : captures)
3. Ce fichier, puis les notes du sous-agent de la [02](02-squelettes-shared-desktop.md)
4. `../commons/ardoise-next-steps.md`, puis les ressources ci-dessous

## Contexte utile

- Tokens dans `../commons/commons/src/main/res/` : `values/ardoise_colors.xml`, `values-night/ardoise_colors.xml`,
  `ardoise_accent_seeds.xml`, `ardoise_dimens.xml`, `ardoise_type.xml`, `ardoise_components.xml`, `ardoise_themes.xml`,
  `ardoise_integers.xml`, `ardoise_bools.xml`, `ardoise_icon_aliases.xml` ; 169 icônes `ardoise_ic_*.xml` (vector drawables, symboles
  blancs teintés à l'usage).
- Notes a ses propres ressources (`android/src/main/res/` : chaînes en 31 langues, couleurs de notes, alias d'icônes) et les styles
  `Widget.Ardoise.*`, `TextAppearance.Ardoise.*`, `SettingsHolder*` de Commons.
- Les polices du design commun, si `ardoise_type.xml` en cite, doivent venir de Commons, pas d'une copie.
- Maquettes de l'app : `archive/design/redesign/maquette-v2.html` et les analyses du même dossier.
- Les captures de la fenêtre passent par le mécanisme de la 02 ou les tests hors écran ; le Pixel 7 peut servir de référence visuelle
  (captures permises).

## Tâches

1. Générateur (tâche Gradle ou script appelé par Gradle) : tokens, icônes (vers `ImageVector` ou ressources Compose), chaînes et
   traductions de Notes (et de Commons quand Notes s'en sert). Sortie générée non modifiée à la main, et une vérification qui détecte un
   écart avec Commons.
2. Thème Compose commun (clair, sombre, suivi du thème du système, couleur d'accent).
3. Composants de base équivalents à ceux de Notes Android : barre du haut, boutons, bouton flottant, lignes de liste, puces, cartes,
   dialogues de confirmation, snackbar avec annulation, lignes de réglages, champs de saisie, menus.
4. Une galerie (écran de debug ou tests) qui montre tous les composants en clair et en sombre, avec images de référence.

## Hors périmètre

Les écrans de l'app (09 et suivantes). Toute modification de `../commons` : si un manque dans Commons bloque, le noter dans « Questions
pour l'utilisateur » (le changement se ferait dans une sous-étape à part, commit séparé dans `../commons`, branche `klaver`).

## Conditions de succès

- La génération tourne depuis Gradle ; aucune valeur de token écrite à la main dans `desktop/` ou `shared/`.
- Tests de `:desktop` verts, images de référence de la galerie (clair et sombre) enregistrées et vérifiées.
- Démonstration notée : un token modifié temporairement dans Commons (sans commit) change la sortie générée.
- `ktfmtCheck` vert ; Android toujours vert (`./gradlew assembleDebug testDebugUnitTest`).

## Actions de l'utilisateur

Aucune.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de [la spec](../app-linux-synchro.md) (statut, commentaire bref), les sections ci-dessous, et
  [Outils installés sur le laptop](../app-linux-synchro.md#outils-installés-sur-le-laptop) si un outil a été installé.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

- **Statut** : `done` (commit : voir la dernière ligne de ces notes), branche `sous-etape-08` du worktree `Notes-08`, non poussé, rien
  fusionné dans `main`. Aucun outil installé, aucun téléphone utilisé, `../commons` non modifié (seulement le temps de la
  démonstration, voir plus bas ; `git status` de Commons propre avant et après).
- **Générateur** (tâche 1) : jeu de sources `ardoiseGenerator` du module `:desktop` (`desktop/src/ardoiseGenerator/kotlin/…/generator/`,
  Kotlin pur, XML lu par le JDK), lancé par la tâche `:desktop:generateArdoise` (`JavaExec`). Ni `buildSrc` ni changement de
  `settings.gradle.kts`. Entrées : `../commons/commons/src/main/res` (`values…/`, `drawable/ardoise_ic_*`, `font/`, `interpolator/`),
  `android/src/main/res` et le code scanné (Android et PC). Sortie dans `desktop/build/generated/ardoise/` (jamais commitée, jamais
  modifiée à la main), refaite par Gradle dès qu'une entrée change ; `compileKotlin` et les tâches de ressources Compose en dépendent.
  - `kotlin/…/ardoise/ArdoiseColorTokens.kt` : `ArdoiseColors` (23 couleurs neutres + 5 rôles d'accent, alias `placeholder`,
    `link`, `focus`, `selection` en propriétés calculées), `ardoiseColors(isDark, isHighContrast, accent)`, `ArdoiseAccent`
    (Mint, Ocean, Lavender, Coral, Amber, avec `seed`), `ArdoiseAccentRoles`. Clair, sombre et `_hc` (contraste élevé).
  - `ArdoiseDimens.kt` : `ArdoiseDimens` (dp, sp, opacités), `ArdoiseIntegers` (durées, graisses), `ArdoiseModeTokens.Light/Dark`
    (ce que `values-night` redéfinit : `elevationFloat`, `scrimAmount(Hc)`, `lightSystemBars`).
  - `ArdoiseTypeTokens.kt` : `ArdoiseTextStyles` (les styles `TextAppearance.Ardoise*`, héritage résolu, `captionSectionAllCaps`),
    `ardoiseTextStyles(fontFamily)`, `ardoiseFontFamily()` (Figtree variable, une entrée par graisse de `font/figtree.xml`).
  - `ArdoiseEasing.kt` (courbes `Standard`, `Decelerate`, `Accelerate`), `ArdoiseIcons.kt` (174 `ImageVector` : 169 de Commons +
    5 de Notes, blancs, teintés à l'usage ; `ArdoiseIcons.all` pour la galerie), `NotesIcons.kt` (77 alias de Notes :
    `NotesIcons.Pin` = `R.drawable.pin`).
  - `composeResources/` : `values…/strings.xml` (31 langues de Notes, 492 chaînes par défaut) lus par `stringResource(Res.string.x)`
    (paquet `com.klaver.notes.desktop.resources`), et `font/figtree_variable.ttf` copié depuis Commons. Chaînes : toutes celles de
    Notes + celles de Commons citées par Notes Android ou par le code du PC (`R.string.x`, `@string/x`, `Res.string.x`, idem
    `plurals` et `array`), clé type + nom comme sur Android (Notes l'emporte à type égal) ; texte tel qu'Android l'affiche
    (guillemets, `\'`, espaces, `\n`, `\uXXXX`), `%s` non numérotés → `%1$s` (seule forme que Compose remplace) ; dossiers de
    Commons rapprochés des langues de Notes (`id`→`in`, `tl`→`fil`, `nb`→`nb-rNO`, langue seule puis région).
- **Vérifications d'écart avec Commons** : (1) la génération échoue sur toute ressource `ardoise_*` qu'elle ne sait ni traduire ni
  écarter avec une raison (type ou unité inconnus, qualificatif `values-xxx` non géré, élément d'icône inconnu, couleur du système
  Android hors accent, style au parent inconnu…) ; le rapport de `generateArdoise` liste les écarts volontaires : 109 alias
  `ic_*_vector` de Commons (anciens écrans Fossify), 39 styles de vues (`ardoise_themes.xml`, `ardoise_components.xml`).
  (2) Les composants Compose du PC étant écrits à la main, `:desktop:checkArdoiseSources` (dans `:desktop:check`) compare les
  SHA-256 des sources qu'ils suivent (`ardoise_components.xml`, `ardoise_themes.xml`, `compose/theme/ardoise/*.kt`,
  `compose/components/ardoise/*.kt` de Commons) à `desktop/ardoise-sources.sha256` ; après report d'un changement :
  `./gradlew :desktop:updateArdoiseSources`.
- **Thème** (tâche 2) : `ArdoiseTheme(darkTheme = isSystemInDarkTheme(), highContrast = false, accent = DefaultArdoiseAccent /*Mint*/)`
  (`desktop/src/main/kotlin/com/klaver/notes/desktop/ardoise/ArdoiseTheme.kt`) : `ColorScheme`, `Typography` et `Shapes`
  Material 3 avec la même correspondance que le thème Compose de Commons, calques d'état (`RippleConfiguration`), accès
  `ArdoiseTheme.colors / textStyles / mode / floatElevation / scrimAmount`, `ArdoiseThemeMode` (System, Light, Dark),
  `ardoiseSurfaceEdge`, `ardoiseFocusRing` (anneau au clavier). `App.kt` passe de Material 2 à `ArdoiseTheme` (fond `bg`).
- **Composants** (tâche 3, Material 3, d'après `compose/components/ardoise` de Commons, sans haptique) : `ArdoiseButton`
  (Filled, Tonal, Secondary, Plain, Danger, DangerPlain ; Large, Medium ; icône, chargement), `ArdoiseIconButton` (à deux
  états), `ArdoiseTooltip` (infobulle, propre au PC), `ArdoiseTopAppBar` (petite ou grande, retour / fermer, 2 actions, menu
  `more_vert`), `ArdoiseOverflowMenu`, `ArdoiseDropdownMenu`, `ArdoiseMenuPanel`, `ArdoiseFab` (étendu ou non),
  `ArdoiseFloatingToolbar`, `ArdoiseListGroup`, `ArdoiseSectionHeader`, `ArdoiseListRow` (chevron, coche, interrupteur, case,
  valeur, destructif), `ArdoiseListDivider`, `ArdoiseSwitchRow` et `ArdoiseValueRow` (lignes de réglages), `ArdoiseCard`
  (`containerColor` pour la couleur d'une note, `selected`), `ArdoiseCardText`, `ArdoiseChip` (filtre), `ArdoiseInfoChip`
  (assist : pièce jointe, rappel), `ArdoiseSegmentedControl`, `ArdoiseSwitch`, `ArdoiseCheckbox`, `ArdoiseRadioRow`,
  `ArdoiseTextField` (libellé fixe, aide, erreur, mot de passe, facultatif), `ArdoiseSearchField`, `ArdoiseSnackbarHost` /
  `ArdoiseSnackbar` + `SnackbarHostState.showUndoSnackbar(message, onUndo)` / `showMessageSnackbar`,
  `ArdoiseConfirmationDialog` (Échap annule, voile `scrim`, clic sur le voile sans effet si destructif) / `ArdoiseDialogContent`,
  `ArdoiseEmptyState`, `ArdoiseProgressIndicator`.
- **Galerie** (tâche 4) : `ArdoiseGallery()` / `GallerySection(section)` (`ArdoiseGallery.kt`), 8 sections (tokens, boutons,
  barres et menu, listes et réglages, puces et cartes, champs, retours, icônes) avec les chaînes de Notes. Images de référence
  `desktop/src/screenshots/ArdoiseGallery_<section>_{light,dark}.png` + `Foundations_{light,dark}_hc` (18 images, locale
  française forcée dans les tests) ; `NotesApp_empty_*` réenregistrées (fond commun).
- **Tests** (`desktop/src/test/kotlin/…/ardoise/`) : `ArdoiseGalleryScreenshotTest` (9), `ArdoiseThemeTest` (6 : couleurs et
  alias, correspondance Material, chaînes fr/en de Notes et de Commons, `%s` numéroté, pluriel, apostrophe, ligne à
  interrupteur, snackbar « Annuler »), `ArdoiseGeneratorTest` (9, sur une copie temporaire de Commons : un token changé change la
  sortie, échecs sur ressource / unité / qualificatif / élément d'icône inconnus, sortie stable, règles d'aapt).
- **Démonstration** (condition de succès) : `ardoise_bg` passé de `#F2F2F5` à `#E0F0FF` dans
  `../commons/commons/src/main/res/values/ardoise_colors.xml` (sans commit, quelques secondes, fichier restauré, `git status` de
  Commons vide), générateur relancé : seule différence de la sortie, `ArdoiseColorTokens.kt` ligne 165
  `bg = Color(0xFFF2F2F5)` → `bg = Color(0xFFE0F0FF)`. La même chose est vérifiée en continu par `ArdoiseGeneratorTest` sur une
  copie (couleur et dimension).
- **Vérifications** (JBR, `-x installLocalGitHooks`) : `ktfmtCheck` vert (3 modules ; le code généré dans `build/` n'est pas
  vérifié) ; `:desktop:check` vert (36 tests, `checkArdoiseSources`) ; `:desktop:verifyRoborazziJvm` vert, relancé deux fois après
  `cleanTest` (rendu stable), et un faux changement d'image le fait bien échouer ; `:shared:allTests` vert ; Android :
  `./gradlew assembleDebug testDebugUnitTest` vert (714 tests, 0 échec ; `:android` non modifié).
- **Dépendances ajoutées** (`gradle/libs.versions.toml`, blocs « Shared design in Compose ») : `org.jetbrains.compose.material3:material3`
  1.9.0 (version que le plugin Compose 1.12.2 associe à `compose.material3`) et
  `org.jetbrains.compose.components:components-resources` 1.12.2 (ressources Compose : chaînes, polices). `desktop/build.gradle.kts` :
  ajouts groupés en fin de fichier (bloc qui commence par `--- Shared design in Compose (sous-étape 08) ---` et va jusqu'à la fin), plus le jeu de
  sources et trois lignes de dépendances marquées « Shared design ». `CLAUDE.md` (section Desktop) : commandes et règle du design commun.

### Mode d'emploi : passer un écran au thème, aux composants et aux chaînes générées (fusion avec la 05, 09 et suivantes)

1. **Thème** : l'écran est rendu sous `NotesApp` (donc sous `ArdoiseTheme`) ; dans un test, l'envelopper dans
   `ArdoiseTheme(darkTheme = …)`. Retirer tout `MaterialTheme` propre et tout import `androidx.compose.material.*` (Material 2) :
   seulement `androidx.compose.material3.*`.
2. **Valeurs** : jamais de `Color(0x…)`, de `dp` ou de `sp` du design commun écrits à la main. Couleurs `ArdoiseTheme.colors.x` (`bg`,
   `surface`, `ink`, `inkSecondary`, `accent`, `danger`…), espacements et tailles `ArdoiseDimens.x` (`space4`, `rowMin`,
   `touchMin`…), texte `ArdoiseTheme.textStyles.x` ou `MaterialTheme.typography` (relié au design commun), formes `ArdoiseShapes.small /
   medium / large / extraLarge`, `ArdoisePillShape`, durées `ArdoiseIntegers.duration*` et courbes `ArdoiseEasing.*`.
3. **Composants** (équivalents de Notes Android) : bouton → `ArdoiseButton(variant = …)` ; bouton icône → `ArdoiseIconButton` ;
   FAB → `ArdoiseFab` ; barre du haut → `ArdoiseTopAppBar` ; menu → `ArdoiseOverflowMenu` / `ArdoiseDropdownMenu` ; lignes et
   `SettingsHolder*` → `ArdoiseListGroup` + `ArdoiseListRow` / `ArdoiseSwitchRow` / `ArdoiseValueRow` + `ArdoiseListDivider` ;
   `Widget.Ardoise.Chip.Filter` → `ArdoiseChip` ; `Chip.Assist` → `ArdoiseInfoChip` ; `Widget.Ardoise.Card` → `ArdoiseCard` ;
   `ConfirmationDialog` → `ArdoiseConfirmationDialog` ; `showUndoSnackbar` → `ArdoiseSnackbarHost` +
   `snackbarHostState.showUndoSnackbar(message) { … }` ; `Widget.Ardoise.TextField` → `ArdoiseTextField` ; recherche →
   `ArdoiseSearchField` ; vue vide → `ArdoiseEmptyState` ; progression → `ArdoiseProgressIndicator` ; interrupteur, case, radio →
   `ArdoiseSwitch`, `ArdoiseCheckbox`, `ArdoiseRadioRow`.
4. **Icônes** : `NotesIcons.<Nom>` (le nom du `R.drawable` de Notes Android, en PascalCase : `R.drawable.pin` → `NotesIcons.Pin`)
   ou `ArdoiseIcons.<Symbole>` (`ardoise_ic_arrow_back` → `ArdoiseIcons.ArrowBack`) ; `Icon(icon, label, tint = ArdoiseTheme.colors.x)`.
   Une icône absente se demande à Commons (nouvel `ardoise_ic_*`, commit à part) ou s'ajoute dans Notes Android
   (`android/src/main/res/drawable/ardoise_ic_*.xml`, même format) : elle est générée à la compilation suivante.
5. **Chaînes** : un texte visible doit exister dans `android/src/main/res/values/strings.xml` (et ses traductions), ou dans
   Commons. Remplacer chaque constante d'un `Strings.kt` provisoire par `stringResource(Res.string.nom)` (import
   `com.klaver.notes.desktop.resources.Res` et `com.klaver.notes.desktop.resources.nom`), `pluralStringResource(Res.plurals.nom,
   n, n)`, ou `getString(Res.string.nom)` dans du code `suspend` ; arguments `%1$s` en paramètres. Une chaîne de Commons
   s'utilise telle quelle : le générateur la trouve en lisant le code du PC. Puis supprimer `Strings.kt`.
6. **Images** : réenregistrer les références (`./gradlew :desktop:recordRoborazziJvm`), les regarder, puis
   `:desktop:verifyRoborazziJvm`. Forcer la locale des tests (`Locale.setDefault(Locale.FRANCE)`, comme `ArdoiseThemeTest`).

### Pour la suite

- **Chaînes propres au PC** (barre système, « Quitter »…) : pas encore de source. Proposition : les mettre dans les chaînes de
  Notes Android (traduites avec les autres, inutilisées sur le téléphone), ou ajouter au générateur un dossier
  `desktop/src/main/res/values…/strings.xml` fusionné après Notes (question pour 14 / 16).
- **Drawables de Notes hors `ardoise_ic_*`** (`add_16`, `icon_evernote`, `lock_big`, `color_swatch_other`…) : non générés ;
  étendre `IconsGenerator` si un écran en a besoin (09, 15).
- **Contraste élevé** : le thème le gère (`highContrast`), mais rien ne le lit du système sur le PC ; un réglage (14) peut le
  proposer. Même chose pour l'accent (préréglages seulement : pas de schéma tonal depuis une couleur source sur le PC).
- Les composants du PC reprennent le code Compose de Commons (Android) adapté au PC : à terme, un module Kotlin Multiplatform
  du design commun dans Commons éviterait ce double code (hors périmètre, voir « Choix à vérifier »).
- `desktop/build.gradle.kts` : l'accesseur `compose.runtime` (runtime Compose pour compiler le générateur) est déprécié par le
  plugin (avertissement à la configuration) ; le remplacer par la coordonnée directe si l'avertissement gêne.
- `ArdoiseTopAppBar` prend un `TopAppBarScrollBehavior` (API expérimentale de Material 3) : l'appelant met
  `@OptIn(ExperimentalMaterial3Api::class)`.
- **Fin** : commit `c250de8b` (« feat: the shared design in Compose for the PC app, generated from Commons ») sur `sous-etape-08`, puis ce
  commit de documentation. Non poussé, non fusionné.

## Questions pour l'utilisateur

Aucune question bloquante.

## Choix à vérifier avec l'utilisateur en fin d'étape

- **Génération à chaque compilation dans `desktop/build/`** (sortie jamais commitée) plutôt qu'une sortie commitée et comparée :
  le PC ne peut pas diverger de Commons ; l'écart non traduisible fait échouer la compilation. À changer dans
  `desktop/build.gradle.kts` (bloc du design commun).
- **Générateur dans un jeu de sources de `:desktop`** lancé par `JavaExec` (pas de `buildSrc`, pas de changement de
  `settings.gradle.kts`, testable par `ArdoiseGeneratorTest`).
- **Ressources Compose de JetBrains** (`components-resources` 1.12.2) pour les chaînes et la police, et **Material 3**
  (`material3` 1.9.0, la version associée par le plugin Compose 1.12.2) : `gradle/libs.versions.toml`.
- **Accent par défaut Menthe** sur le PC (pas d'accent de fond d'écran), cinq préréglages ; contraste élevé désactivé par défaut
  (`DefaultArdoiseAccent`, paramètres d'`ArdoiseTheme`).
- **Écarts volontaires du générateur** : alias `ic_*_vector` de Commons (anciens écrans Fossify) ; `textColor` des styles de
  texte (posé par les composants) ; drawables de Notes hors `ardoise_ic_*`.
- **Chaînes** : toutes celles de Notes, et seulement celles de Commons citées (par Notes Android ou le PC), dans les 31 langues de
  Notes ; à type et nom égaux, Notes l'emporte (comme sur Android) ; `%s` numérotés (`StringsGenerator`).
- **Composants repris du Compose de Commons** (Android) et adaptés au PC : pas d'haptique ; délais du snackbar fixes (10 s avec
  action, 4 s sans) faute de réglage d'accessibilité ; **infobulle** au survol des boutons icônes et du FAB (`ArdoiseTooltip`,
  inverse-surface, 600 ms : le design commun n'en a pas) ; anneau de focus clavier sur boutons, lignes, puces, cartes.
- **`ArdoiseCard(selected = true)`** : bord accent de 2dp (`control-border`) pour la sélection de notes ; à confirmer avec le rendu
  de Notes Android en 09.
- **Dialogue** : contenu propre (`ArdoiseDialogContent`, titre en `title`, texte en `body` ink-secondary, boutons Plain /
  DangerPlain, radius-xl, surface-raised) dans un `Dialog` avec le voile `scrim` ; largeur 280 à 560dp reprise de Material 3
  (le design commun ne la définit pas).
- **Grande barre du haut** : `LargeTopAppBar` de Material 3 avec la correspondance de Commons (titre déplié en `title` 24sp, pas
  `large-title` 34sp).
- **Galerie** : composable de debug, pas d'option de lancement (pour ne pas toucher `LaunchOptions.kt` / `Main.kt`, modifiés par
  la 05) ; titres de section = noms des composants du design commun, non traduits ; images en français. Une option
  `--gallery` pourra être ajoutée après la fusion.
- **`checkArdoiseSources` dans `:desktop:check`** (pas dans `:desktop:test`, pour ne pas bloquer les tests sur un changement de
  Commons sans rapport).
- **Suggestion hors périmètre** : un module Kotlin Multiplatform « Compose commun » dans Commons (thème + composants communs à
  Android et au PC) supprimerait la reprise des composants ; et les scripts de génération de Commons (`tokens.json` → XML) restent à
  sauvegarder (`ardoise-next-steps.md`).
