# Réglages (desktop)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

`desktop/src/main/kotlin/com/klaver/notes/desktop/settings/`. Entrée « Paramètres » du menu de gauche (`Screen.Settings`, à
la place de la liste et de l'éditeur, sans « Retour »), comme l'écran des réglages d'Android. Sections, dans l'ordre
(`SettingsSections.all`, `SettingsSlot`) : Apparence (thème, accent ; langue, propre au PC), Documents (qualité d'export par défaut
sous la clé d'Android `documentExportQuality`, « Demander la qualité à chaque export » `desktopAskExportQuality` ; sous-étape 18 de
`archive/document-scanning`, `DocumentSettingsSection`), Synchronisation (Appareils, si la synchro tourne), Sauvegardes
(synchro avant sauvegardes depuis 21f, comme Android), Sécurité, Rappels, Bureau, Avancé (dossier des données), Paramètres (exporter, importer,
réinitialiser), puis une ligne « Crédits et licences » sans en-tête (`CreditsSettingsSection`, `SettingsSlot.CREDITS`,
sous-étape 20b : pages des crédits, de la licence et de chaque composant ; voir `documents-scan.md`, « Crédits et licences »).

```bash
# Fenêtre ouverte sur les réglages (dossier d'essai) ; capture de la vraie fenêtre sur les réglages
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --trial --sample-data --no-sync --settings"
./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.settings -Pcapture.theme=light
# Tests : stockage, langue, écran (souris, clavier), réglages gardés par l'écran principal, images Settings_*, Labels_hidden_*
./gradlew :desktop:test --tests '*settings*' --tests '*MainModelSettingsTest*'
```

- **Stockage** : `SettingsStore`, `<dossier de données>/settings.json` (objet JSON) lu au lancement, changé aussitôt en mémoire
  (`set`, `edit`, depuis le fil de l'interface) et écrit en fond (`flush`, `close` à l'arrêt) ; observable (`flow`, `state`).
  Seules les valeurs choisies sont écrites ; un fichier illisible donne les valeurs par défaut et n'est jamais supprimé.
- **Clés d'Android** : `AppSettings` (thème `themeMode`, accent `accentChoice`, `view`, `notesSorting`, `notesSortingDirection`,
  `overviewTab`, `hiddenOverviewTab`, `labelsHiddenInNavigation`) a les clés et le format de `NotesPreferences` : un fichier
  exporté par l'un s'importe dans l'autre. Les clés propres au PC commencent par `desktop` (`desktopLanguage`,
  `desktopBackupsFolder`, `desktopRunInBackground`, `desktopReminderNotifications`) ; l'état de la fenêtre y est gardé sans être
  exporté (`desktopLabelsFolded`, onglets ouverts `desktopOpenTabs` et `desktopActiveTab`, largeur du panneau de la note d'un
  document `desktopDocumentPanelWidth`, `DocumentSettings.PanelWidth`, P15 de 21c). Le verrouillage reste dans `lock.properties`
  (ni exporté, ni importé, ni réinitialisé, comme le verrou d'Android).
- **Ajouter une section** : un `SettingsSection` (emplacement `SettingsSlot`, `Content`, `keys` exportées et réinitialisées, `pages`
  ouvertes par `context.openPage(id)`), dans son propre fichier, listé dans `SettingsSections.all`, avec ses propres `SettingKey`
  (`booleanSetting`, `stringSetting`…). Message d'une section : `model.showMessage(FeedbackKind.TEXT, texte)`.
- **Thème, accent, langue** : appliqués à toute la fenêtre aussitôt (`NotesWindow`) ; `--theme` force le thème (essais,
  captures). La langue change la locale par défaut de la JVM (`AppLanguage`, textes et dates) ; « Langue de la session » remet
  celle d'avant. Liste des langues générée depuis les traductions de Notes (`NotesLanguages`, par `generateArdoise`).
- Détails (tableau des options d'Android reprises ou non, choix) : `archive/app-linux-synchro/14-desktop-reglages.md`.
