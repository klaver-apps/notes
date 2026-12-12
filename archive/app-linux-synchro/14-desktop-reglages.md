# 14 Réglages desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 09. Statut : tableau de la spec.

## Objectif

L'app PC a un écran de réglages fidèle à celui d'Android pour toutes les options qui ont un sens sur un PC, enregistrées dans le dossier de
données de l'app, et un point d'extension qui permet aux sous-étapes parallèles (13 verrouillage, 15 sauvegardes, 16 démarrage
automatique, 05/07 appareils et synchro) d'ajouter leurs sections dans leurs propres fichiers.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Décisions prises » (fonctions hors PC), « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [09](09-desktop-ecran-principal.md) et de la [08](08-design-compose.md)
4. Android : `presentation/activity/main/fragment/settings/SettingsFragment.kt` et son dossier, la classe des préférences
   (`presentation/viewmodel/preference/NotesPreferences.kt`), `documentation/docs/settings.mdx`

## Contexte utile

- Options sans objet sur PC : données dans un dossier public, biométrie (remplacée par le mot de passe de session, 13), widgets, barre
  d'état. Toute autre exclusion est notée dans « Choix à vérifier ».
- Les sous-étapes 13, 15 et 16 tournent en même temps : le point d'extension doit leur éviter de modifier les fichiers de la 14.
- Une option propre au PC à prévoir : thème (clair, sombre, celui du système), langue (traductions de la 08).

## Tâches

1. Stockage des réglages côté PC (lecture observable, écriture hors du fil de l'interface).
2. Écran de réglages avec sections et lignes communes (composants de la 08), et le point d'extension pour les autres sous-étapes.
3. Toutes les options Android pertinentes, avec le même effet sur l'app PC (tri par défaut, affichage, aperçus, thème, langue, etc.).
4. Section « Appareils et synchro » branchée sur ce que la 05 et la 07 exposent (liste des appareils, dernière synchro), si elles sont
   terminées ; sinon, emplacement prévu.
5. Tests et images de référence.

## Hors périmètre

Le contenu des sections verrouillage (13), sauvegardes (15), démarrage automatique (16).

## Conditions de succès

- Tests de `:desktop` verts ; `ktfmtCheck` vert.
- Tableau dans « Notes du sous-agent » : chaque option Android, reprise ou non sur PC, et pourquoi.
- Captures de la fenêtre de l'app jointes au rapport.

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

### Ce qui a été fait (2026-11-12)

L'app PC a l'écran des réglages d'Android (menu ⋮ → « Paramètres »), avec les options qui ont un sens sur un PC, gardées dans
`<dossier de données>/settings.json` sous **les clés et au format de `NotesPreferences` d'Android** : un fichier de réglages exporté
par le téléphone s'importe sur le PC, et inversement. L'écran principal y garde ce qui était en mémoire depuis la 09 (vue, tri,
onglets) et les étiquettes masquées de l'accueil (« Masquer de l'accueil » de l'écran des libellés, repris d'Android).

Fichiers (`desktop/src/main/kotlin/com/klaver/notes/desktop/`) :

| Fichier | Contenu |
| --- | --- |
| `settings/SettingsStore.kt` | `SettingKey<T>` (nom, défaut, lecture et écriture JSON) et ses fabriques (`booleanSetting`, `intSetting`, `longSetting`, `stringSetting`, `stringSetSetting`, `choiceSetting`, `numberChoiceSetting`) ; `SettingsStore` : `settings.json` lu au lancement, `get` / `set` / `edit` aussitôt en mémoire (fil de l'interface), écriture en fond (dernier état, fichier temporaire puis déplacement atomique), `flow` / `state`, `export` / `import` (JSON d'Android), `reset`, `flush` / `close` |
| `settings/AppSettings.kt` | Les réglages de l'app : `ThemeMode` (`themeMode` 0/1/2), `Accent` (`accentChoice`, 0 « fond d'écran » → Menthe), `Language` (`desktopLanguage`, propre au PC), `View` (`view`, `list`/`grid`, grille par défaut sur le PC), `SortBy` / `SortDirection` (`notesSorting`, `notesSortingDirection`), `OverviewTab` / `HiddenOverviewTab`, `LabelsHiddenInNavigation` ; `AppSettings.all` |
| `settings/AppLanguage.kt` | Langue de l'app : change la locale par défaut de la JVM (textes Compose et dates), « langue de la session » remet celle d'avant ; noms des langues dans leur langue |
| `settings/SettingsSection.kt` | **Point d'extension** : `SettingsSlot` (ordre d'Android + places du PC), `SettingsContext` (réglages, modèle, synchro, dossier de données, `openPage`, `keys`), `SettingsSection` (`slot`, `keys`, `isShown`, `Content`, `pages`), `SettingsPage` |
| `settings/SettingsSections.kt` | `SettingsSections.all` (la liste des sections) ; sections Synchronisation (Appareils), Sécurité (`LockSettingsSection` de la 13), Avancé (dossier des données) |
| `settings/AppearanceSettingsSection.kt` | « Aspect et comportement » : ligne « Apparence » → page (thème segmenté, accent), ligne « Langue » → dialogue (langue de la session + les 31 langues, triées par nom) |
| `settings/ManageSettingsSection.kt` | « Paramètres » : exporter (`Notes_Settings.json`), importer, réinitialiser, avec les questions et messages d'Android ; dialogues de fichiers par `LocalFilePicker` (12) |
| `settings/BackupSettingsSection.kt`, `settings/DesktopIntegrationSettingsSection.kt` | Places de la 15 et de la 16, cachées (`isShown = false`) : chacune remplit **son** fichier |
| `settings/SettingsScreen.kt` | `SettingsScreen` (sections montrées, triées par emplacement, colonne de lecture) et `SettingsPageScreen` |
| `ardoise/ArdoiseAccentPicker.kt` | Portage de `ArdoiseAccentPicker` de Commons (`ArdoiseChoices.kt`), sans « Fond d'écran » |
| `main/MainModel.kt` | `Screen.SettingsPage(id)`, paramètre `settings`, vue / tri / onglets lus et gardés, suivis après un import ou une réinitialisation (`followSettings`), `hiddenLabels`, `setLabelHidden` (renommage et suppression suivis), `summary(hiddenLabels)`, `FeedbackKind.SETTINGS_*` et `TEXT` |
| `main/LabelsScreen.kt` | « Masquer de l'accueil » / « Afficher dans l'accueil » dans le menu d'une étiquette, icône et « · masqué de l'accueil » |
| `main/MainScreen.kt` | « Appareils » retiré du menu ⋮ (il est dans les réglages, comme Android) |
| `App.kt`, `Main.kt`, `LaunchOptions.kt` | Thème (sauf `--theme`), accent et langue des réglages appliqués à la fenêtre (`key(locale)`), écrans des réglages, messages ; `SettingsStore.inDataDir` ouvert au lancement, langue appliquée avant la fenêtre, fermé à l'arrêt ; option `--settings` (et `-Pcapture.settings`) ; `--theme` sans défaut (`null` : réglages) |
| `lock/LockSettingsSection.kt` | `ProvisionalSettingsScreen` retiré (la section reste celle de la 13) |

Ailleurs : générateur du design commun (`StringsGenerator.languagesFile`, `Main.kt`) qui écrit `NotesLanguages.kt` (les langues des
traductions de Notes) ; `android/src/main/res/values{,-fr}/strings.xml` (3 chaînes PC `desktop_language_session`,
`desktop_data_folder`, `desktop_data_folder_footer`, bloc commenté « Réglages de l'app PC ») ; `desktop/build.gradle.kts`
(`-Pcapture.settings`) ; `CLAUDE.md` (section « Réglages (desktop) », lignes de la 09 et de la 13 mises à jour), `AGENTS.md`
(une ligne).

### Les options d'Android, reprises ou non

Écran des réglages d'Android (`SettingsFragment`, `fragment_settings.xml`, préférences au schéma 4) :

| Option Android (section) | Sur le PC | Pourquoi |
| --- | --- | --- |
| Apparence › Thème : Automatique, Sombre, Clair (Aspect et comportement) | **Repris** : même page « Apparence », même clé `themeMode` | — ; « Automatique » suit le thème de la session (`isSystemInDarkTheme`) ; `--theme` le force encore pour les essais |
| Apparence › Couleur d'accent | **Repris** sans « Fond d'écran » (Menthe, Océan, Lavande, Corail, Ambre) | Pas d'accent tiré du fond d'écran sur le PC (pas de schéma tonal, 08) ; `accentChoice = 0` importé → Menthe |
| Apparence › « Ouvrir les réglages d'affichage du système », pied « suivent les réglages du téléphone » | Non | Propres au téléphone |
| Sauvegardes : sauvegarder maintenant, dossier, sauvegardes automatiques, fréquence, nombre gardé, en quittant une note, mot de passe ; Restaurer | **Place gardée** pour la 15 (`BackupSettingsSection`, cachée) | Hors périmètre (15) |
| Synchronisation › Appareils (noms des appareils appairés) | **Repris** + dernière synchronisation en pied | — ; la ligne n'existe que si la synchro tourne (pas avec `--no-sync`) |
| Confidentialité › Verrouillage biométrique ou code | **Remplacé** par « Verrouiller l'app avec le mot de passe de session » (section « Sécurité » de la 13) | Pas de biométrie sur le PC (décision de la spec) |
| Confidentialité › Interdire les captures d'écran (`secureFlag`) | Non | Une app ne peut pas interdire la capture de sa fenêtre sous X11 / XWayland ni KWin |
| Avancé › Stocker les données dans le dossier public | Non ; à la place « Dossier des données » (lecture seule) | Sans objet sur le PC (le dossier se choisit au lancement, `--data-dir`) |
| Paramètres › Exporter / Importer / Réinitialiser les paramètres | **Repris**, au format d'Android | — ; le verrouillage n'est ni exporté ni réinitialisé (comme le verrou d'Android) |
| — (propre au PC) | **Langue** : celle de la session ou l'une des 31 traductions | Android suit la langue choisie pour l'app dans le système ; demandé par la fiche |

Préférences d'Android sans ligne dans l'écran des réglages :

| Préférence | Sur le PC | Pourquoi |
| --- | --- | --- |
| `view` (menu « Affichage et tri ») | **Gardée** (grille par défaut sur le PC, choix de la 09) | — |
| `notesSorting`, `notesSortingDirection` | **Gardées** | — |
| `overviewTab`, `hiddenOverviewTab` | **Gardées** (onglet ouvert au lancement) | — |
| `labelsHiddenInNavigation` (écran Libellés › « Masquer de l'accueil ») | **Repris** : pas de puce, notes absentes de l'accueil et des nombres des onglets, comptées dans la gestion des libellés ; suivi du renommage et de la suppression | Laissé à la 14 par la 09 |
| Fixes depuis le schéma 4 : tailles du texte (éditeur, aperçu), éléments / lignes / lignes du titre des cartes, étiquettes et images cachées des cartes, date des cartes, écran de départ, tri des éléments des listes (`listItemSorting`), vidage de la corbeille, délai d'enregistrement | Non : mêmes valeurs par défaut fixes (`CardOptions`, `ListItemSort.DEFAULT` dans `NoteEditorState`) ; enregistrement à 1 s (choix de la 10) | Android ne les propose plus (« ne sont plus des réglages : ils gardent leur valeur par défaut ») ; la 11 laissait `listSorting` à brancher : sans réglage à Android, il reste fixe |
| `defaultNoteColor` (changée par « Modifier » une couleur personnalisée) | Non | Les couleurs personnalisées ne sont pas sur le PC (10) |
| `maxLabels` (navigation) | Non | Pas de tiroir sur le PC |
| `biometricLockEncryptsDb`, clés de la base | Non | Base du PC chiffrée en entier, clé dans KDE Wallet ou un fichier (06) |
| Widgets | Non | Hors PC |

### Point d'extension (pour 15, 16 et la suite)

- Une section = un `object` qui implémente `SettingsSection`, dans son propre fichier de `settings/` : `slot` (place dans l'ordre
  d'Android), `Content(context)` (un ou plusieurs `ArdoiseListGroup`), `keys` (ses `SettingKey`, exportées, importées et
  réinitialisées avec les autres), `isShown`, `pages` (écrans ouverts par `context.openPage(id)`, avec « Retour »).
- **15** : remplir `settings/BackupSettingsSection.kt` (rien d'autre à toucher) ; réglages d'Android à reprendre sous leurs clés
  (`autoBackup` = dossier, `backupOnSave`, `periodicBackups`…, à déclarer par `stringSetting`, `booleanSetting`…). Le mot de passe
  des sauvegardes est chiffré sur Android (pas exporté) : ne pas le mettre dans `settings.json` en clair (base chiffrée ou clé à
  part). L'import de sauvegardes Android contient aussi les réglages (`NotesPreferences.toJsonString`) : `settings.import(texte,
  context.keys)` les applique.
- **16** : remplir `settings/DesktopIntegrationSettingsSection.kt` (démarrage avec la session, barre système).
- Un message après une action : `context.model.showMessage(FeedbackKind.TEXT, texte)`.
- **17** : une section « Rappels » si besoin (nouvel emplacement de `SettingsSlot`).

### Comparaison avec Android

Comparé à l'image Roborazzi d'Android `android/src/screenshots/ScreenshotTests/redesign_{light,dark}/05_settings.png` et à
l'écran « Apparence » de Commons (`AppearanceActivity`) : même barre (retour, « Paramètres »), mêmes titres de groupe en
capitales, mêmes groupes en encart, mêmes libellés. Écarts : icônes de tête sur toutes les lignes (comme la section « Sécurité »
de la 13 ; Android n'en a pas), colonne de 640dp centrée (place du bureau), pas de « Fond d'écran » dans les accents.
(`08_settings_display.png` d'Android est une image périmée : plus aucun test ne la produit, l'écran « Affichage » n'existe plus.)

### Tests (`desktop/src/test/kotlin/com/klaver/notes/desktop/`)

| Classe | Ce qui est vérifié |
| --- | --- |
| `settings/SettingsStoreTest` (10) | Défauts sans fichier (aucun fichier écrit), valeur gardée et relue, fichier illisible (défauts, jamais supprimé), mauvais type → défaut, **import d'un export d'Android** (thème, accent, vue, tri, onglets, étiquettes ; clés inconnues du PC non gardées), accent « fond d'écran » → Menthe, import qui n'est pas des réglages (rien ne change ; valeur illisible ignorée), **export lu par Android et par le PC** (aller-retour), réinitialisation des seules clés données, `flow` |
| `settings/AppLanguageTest` (2) | Langues = traductions de Notes (en d'abord, pt-BR, zh-TW…), noms (« Français »), choix puis retour à la langue de la session, langue inconnue |
| `main/MainModelSettingsTest` (4) | Vue, tri et onglet gardés pour le lancement suivant (fichier réel) ; import et réinitialisation suivis par la fenêtre ; étiquette masquée de l'accueil (puce, notes, nombres, écran de l'étiquette) ; renommée puis supprimée |
| `settings/SettingsScreenTest` (6) | Souris et clavier : sections dans l'ordre (pas de synchro → pas d'Appareils, places 15/16 cachées), Échap ; thème et accent (page « Apparence ») ; **langue changée aussitôt** (« Settings ») puis langue de la session ; **exporter puis importer** (faux dialogues de fichiers, fichier d'Android, fichier qui n'en est pas, annulé) ; réinitialiser (question) ; « Masquer de l'accueil » par le menu d'une étiquette |
| `settings/SettingsScreenshotTest` (7) | Images `Settings_light`, `Settings_dark` (synchro lancée), `Settings_appearance_{light,dark}` (thème et accent pris des réglages), `Settings_language_light`, `Settings_english_light` (toute la fenêtre en anglais), `Labels_hidden_light` |
| `LaunchOptionsTest` (+1) | `--theme` sans défaut, `--settings` |

Mis à jour : `NotesAppScreenshotTest` (Appareils ouvert depuis les réglages), `HiddenNotesScreenshotTest` (`Lock_settings_*` : les
réglages défilés jusqu'à « Sécurité », images réenregistrées), `main/MainScreenTesting.kt` (`showMainWindow` : réglages, faux
dialogues de fichiers, synchro, dossier de données montré fixe).

### Limites connues

- Changer la langue recompose toute la fenêtre (un éditeur ouvert perdrait son historique « Annuler » ; on ne change la langue
  que depuis les réglages). La langue change la locale par défaut de toute la JVM (voulu : dates comprises).
- `settings.json` n'est pas chiffré (aucun secret dedans : thème, tri, noms des étiquettes masquées de l'accueil). Les noms
  d'étiquettes y sont en clair, comme dans les préférences d'Android.
- Un import de réglages d'Android garde `labelsHiddenInNavigation` tel quel (noms d'étiquettes du téléphone : les mêmes grâce à
  la synchro).

### Vérifications (JBR, `export JAVA_HOME=~/android-studio/jbr`)

- `./gradlew ktfmtFormat`, puis `./gradlew ktfmtCheck :desktop:cleanTest :desktop:check :desktop:verifyRoborazziJvm assembleDebug
  --continue` → **BUILD SUCCESSFUL** : `:desktop` **559 tests, 0 échec, 0 ignoré** (529 avant, +30), images du PC vérifiées
  (7 nouvelles `Settings_*`, `Labels_hidden_light` ; `Lock_settings_{light,dark}` réenregistrées : les vrais réglages défilés
  jusqu'à « Sécurité »), `checkArdoiseSources` vert, `ktfmtCheck` vert sur les trois modules, `assembleDebug` vert (seules des
  chaînes ont changé côté Android ; tests Android non relancés, `:shared` non touché).
- Seul échec en cours de route : le test de la 05/08b qui ouvrait « Appareils » par le menu ⋮ (déplacé dans les réglages), mis à
  jour. Aucun test de transport en échec.
- **Vraie fenêtre** (`captureWindow`, dossier `desktop/build/tmp/capture-data` vidé avant, `--no-sync`, clé dans un fichier,
  langue de la session : anglais) : (1) `-Pcapture.sampleData -Pcapture.settings -Pcapture.theme=light` → l'écran des réglages ;
  (2) `settings.json` écrit à la main (`themeMode` 1, `accentChoice` 4, `view` list, tri par titre croissant), sans
  `--theme` → accueil sombre, accent Corail, une colonne, « Others · by title » : les réglages sont lus au lancement. Fenêtres
  refermées par l'app, journal sans erreur. Captures dans le dossier temporaire de l'agent
  (`window-settings-light.png`, `window-main-from-settings.png`).
- Aucun téléphone utilisé (l'image de référence d'Android suffisait), rien installé, Commons non modifié, `Notes-essai` non
  touché, jamais `--key-store wallet`.

### Statut

`done`, commit « feat: réglages de l'app desktop (apparence, langue, appareils, export et import au format d'Android) », non
poussé.

## Questions pour l'utilisateur

Aucune question bloquante.

**Vérifications visuelles à faire par l'utilisateur au moment de la revue** (dossier de données d'essai) :

0. Dans un terminal : `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && ./gradlew :desktop:run --args="--data-dir /tmp/notes-revue-14 --sample-data"`
   (à la fin : fermer la fenêtre, puis `rm -r /tmp/notes-revue-14`).
1. Menu ⋮ (à droite de la barre de recherche) → « Paramètres » → groupes « Aspect et comportement », « Synchronisation »,
   « Sécurité », « Avancé », « Paramètres » ; « Appareils » n'est plus dans le menu ⋮.
2. « Apparence » → « Sombre » → toute la fenêtre passe en sombre aussitôt ; « Clair », puis « Automatique » → suit le thème de
   Plasma. Choisir « Corail » → boutons, interrupteurs et onglet choisi en corail.
3. « Retour », « Langue » → « English » → la fenêtre passe en anglais aussitôt (« Settings ») ; « Language » → « Language of the
   session » → retour au français.
4. Fermer la fenêtre, relancer la commande du point 0 → le thème, l'accent (et la langue s'il en reste une) sont ceux choisis.
5. Icône de tri → « Liste » et « Titre », onglet « Listes » ; fermer, relancer → toujours en liste, par titre, sur « Listes ».
6. ⋮ → « Modifier les libellés » → menu ⋮ de « Voyage » → « Masquer de l'accueil » → « 2 notes · masqué de l'accueil » ;
   « Retour » → plus de puce « Voyage », « Week-end à la mer » n'est plus dans les notes.
7. Paramètres → « Exporter les paramètres… » → « Exporter » → dialogue de fichiers de KDE → enregistrer dans `/tmp` → « Paramètres
   exportés avec succès » ; ouvrir le fichier : JSON avec `themeMode`, `view`… (les clés d'Android).
8. Facultatif : sur le téléphone, Paramètres → « Exporter les paramètres… » ; copier le fichier sur le PC ; « Importer les
   paramètres… » → ce fichier → thème, accent (sauf « Fond d'écran » → Menthe), vue, tri du téléphone.
9. « Réinitialiser les paramètres… » → question → « Réinitialiser les paramètres » → tout revient aux valeurs par défaut (grille,
   thème automatique, Menthe) ; le verrouillage de l'app (section Sécurité) ne change pas.
10. Dire ce qui ne va pas à chaque point (ou « tout est bon »).

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants :

1. **Seulement les options de l'écran des réglages d'Android d'aujourd'hui** : Android a retiré au schéma 4 les tailles du texte,
   les options des cartes, l'écran de départ, le tri des éléments des listes, le vidage de la corbeille et le délai
   d'enregistrement (« ils gardent leur valeur par défaut ») ; le PC ne les propose pas non plus et garde les mêmes valeurs.
   Où les ajouter si besoin : une section de plus (`SettingsSection`) avec ses `SettingKey` sous les clés d'Android.
2. **Réglages sous les clés et au format d'Android** (`settings.json`), pour que l'export d'un appareil s'importe sur l'autre
   (pas de synchro des réglages : chaque appareil garde les siens, comme Android). Où : `settings/AppSettings.kt`.
3. **« Appareils » quitte le menu ⋮** pour la section « Synchronisation » des réglages (comme Android ; la 09 l'avait mis dans le
   menu en attendant). Où : `mainMenu` (`main/MainScreen.kt`), `SyncSettingsSection`.
4. **Langue** propre au PC (réglage `desktopLanguage`) : langue de la session par défaut, ou l'une des 31 traductions ; change la
   locale de toute l'app (textes et dates) aussitôt. Où : `settings/AppLanguage.kt`, `AppearanceSettingsSection`.
5. **Verrouillage hors de `settings.json`** : reste dans `lock.properties` (13), ni exporté, ni importé, ni réinitialisé, comme le
   verrou biométrique d'Android est hors de son export. Où : `SecuritySettingsSection`, `lock/LockSettings.kt`.

Mineurs :

6. Page « Apparence » comme Commons (thème en contrôle segmenté Automatique / Sombre / Clair, puis accents) ; sans « Fond
   d'écran » ni « Ouvrir les réglages d'affichage du système ». Pas de réglage « contraste élevé » (Android le prend du système ;
   le PC ne le lit pas, 08). Où : `AppearancePage`.
7. **Icônes de tête sur toutes les lignes** des réglages (comme la section « Sécurité » de la 13) alors qu'Android n'en met pas.
   Où : les sections de `settings/`.
8. « Avancé » montre le **dossier des données** (lecture seule, pied « notes et pièces jointes chiffrées, et ses réglages ») à la
   place de « Stocker les données dans le dossier public » d'Android. Où : `AdvancedSettingsSection`.
9. « Confidentialité › Interdire les captures d'écran » non repris (impossible pour une app sous X11 / XWayland / KWin) ; la
   section du PC s'appelle « Sécurité » (choix de la 13), pas « Confidentialité ».
10. « Synchronisation » : sous « Appareils », les noms des appareils appairés (Android) et, en pied, la dernière synchronisation
    du plus récent ; groupe absent avec `--no-sync`.
11. Questions avant exporter / importer / réinitialiser : textes d'Android, titre = l'action sans « … » ; réinitialiser en rouge.
    Export : toutes les valeurs (défauts compris) ; import : seulement les clés connues du PC, valeurs lisibles.
12. « Masquer de l'accueil » d'Android repris dans l'écran des libellés (menu de l'étiquette, icône œil barré, « · masqué de
    l'accueil ») ; sans l'opacité 0,6 du titre d'Android. Où : `LabelRow` (`main/LabelsScreen.kt`), `MainModel.hiddenLabels`.
13. Option de lancement `--settings` (et `-Pcapture.settings`) pour ouvrir la fenêtre sur les réglages (essais, captures) ;
    `--theme` force encore le thème (sans lui : celui des réglages).
14. 3 chaînes PC ajoutées aux chaînes de Notes Android (anglais, français), bloc commenté « Réglages de l'app PC ».
