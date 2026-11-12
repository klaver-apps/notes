# 17 Rappels

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 07, 10, 11 à 16 (placée en dernier par
> choix de l'utilisateur). Statut : tableau de la spec.

## Objectif

L'app PC gère les rappels comme Android : ajout, modification et suppression depuis l'éditeur, écran des rappels, notification sur le
bureau à l'heure prévue, sans doublon gênant avec le téléphone (politique à choisir et justifier).

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Décisions prises », « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [07](07-synchro-bidirectionnelle.md), [10](10-desktop-editeur-texte.md) et
   [16](16-desktop-integration-paquet.md) (fonctionnement en fond)
4. Android, sous `android/src/main/java/com/klaver/notes/` : `data/model/Reminder.kt`, `utils/AlarmExtensions.kt`,
   `presentation/activity/note/reminders/` (`RemindersActivity`, `RemindersFragment`, `ReminderReceiver`, `RemindersUtils`),
   `DatePickerFragment.kt`, `TimePickerFragment.kt`

## Contexte utile

- Les rappels sont déjà synchronisés comme données (04, 07) ; ici, l'interface et les notifications du PC.
- Notifications du bureau : standard freedesktop (D-Bus `org.freedesktop.Notifications`). Elles ne partent que si l'app tourne (en fond,
  16) ; rattrapage des rappels manqués à prévoir.
- Les notes masquées ne doivent jamais apparaître dans une notification (13).
- L'entrée « Rappels » de la navigation, réservée par la 09, devient visible.

## Tâches

1. Rappels dans l'éditeur (date, heure, répétition comme Android) et écran des rappels.
2. Notifications sur le bureau, rattrapage, action pour ouvrir la note.
3. Politique de doublon avec le téléphone.
4. Tests (horloge simulée) et images de référence.

## Hors périmètre

Changement du comportement des rappels sur Android.

## Conditions de succès

- Tests de `:desktop` verts ; `ktfmtCheck` vert ; Android vert si `:shared` a changé.
- Essai réel : un rappel créé sur le Pixel 7 déclenche une notification sur le PC à l'heure prévue (le noter).

## Actions de l'utilisateur

En fin d'étape, préparer une liste numérotée : créer un rappel proche sur le PC, constater la notification, vérifier le comportement sur
le Pixel 7.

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

### Ce qui a été fait (2026-11-12, première partie : tout sauf l'essai réel avec le Pixel 7)

L'app PC a les rappels d'Android : ajout, modification, suppression depuis l'éditeur, écran « Rappels » (puce de l'accueil), rappel
sur les cartes, et les notifications du bureau à l'heure prévue, avec ou sans fenêtre.

| Où | Contenu |
| --- | --- |
| `shared/src/jvmCommonMain/…/shared/reminder/ReminderTimes.kt` | Les dates des rappels (`next`, `last`, `nextOf`, `lastOf`, `isUpcoming`, `ReminderPeriod`) : portage exact de `ModelExtensions.kt` d'Android (heure locale gardée au changement d'heure, 31 du mois, n-ième jour de la semaine, répétition 0 lue comme 1). Android garde ses fonctions (hors périmètre) ; `android/src/test/…/data/sync/SharedReminderTimesTest.kt` compare les deux sur 2 000 rappels aléatoires (Europe/Paris) |
| `desktop/…/reminders/ReminderAlarms.kt` | `ReminderAlarms` : la politique (ci-dessous), `check` (ce qui est dû, ce qui doit disparaître, prochaine échéance), `run` (attente jusqu'à l'échéance, une minute au plus, recalcul à chaque changement de la base) ; `ReminderWatch` / `FileReminderWatch` (`reminders.properties` du dossier de données : une date, rien des notes) |
| `desktop/…/reminders/ReminderService.kt` | Le service lancé par `Main.kt` (ni `--headless`, ni capture), le réglage `desktopReminderNotifications` et la section « Rappels » des réglages (`SettingsSlot.REMINDERS`) |
| `desktop/…/integration/DesktopNotifications.kt` | `DesktopNotifier` et `FreedesktopNotifier` : `org.freedesktop.Notifications` par la couche D-Bus de la 16 (Notify avec l'icône de l'app en `image-data`, `desktop-entry`, actions « default » et « Ouvrir la note », `ActionInvoked` / `NotificationClosed`, `CloseNotification`), reconnexion si le bus est perdu |
| `desktop/…/reminders/ReminderTexts.kt` | Textes d'Android (`toRepetitionText`, `Repetition.toText`, jour du mois), formats de date, texte de la notification (`createNotification` d'Android : titre ou « Note », texte ou éléments ✅/🔳, échappé ; note masquée : rien d'elle) |
| `desktop/…/reminders/ReminderDialogs.kt` | Dialogue des rappels d'une note (`RemindersActivity` : liste, modifier, supprimer avec question, « Ajouter un rappel »), dialogue d'un rappel (date en saisie ou calendrier de Material 3, heure `TimeInput` 12/24 h selon la langue, répétition : aucune, tous les jours, semaines, mois au jour, 1er à 4e / dernier jour de la semaine du mois, ans, personnalisée valeur + unité) ; `ReminderChip` de l'éditeur |
| `desktop/…/reminders/ReminderList.kt`, `ReminderRows.kt` | Écran des rappels : à venir par période (Aujourd'hui, Demain, Cette semaine, Plus tard), passés, tous, mêmes tris qu'Android ; lignes de `ReminderRowVH` (heure, jour, pastille de couleur, titre, répétition ou libellés), clic, Ctrl/Maj+clic et clic droit comme les cartes |
| `main/MainModel.kt` | `DesktopFeatures.reminders = true`, `Screen.Reminders` (liste, recherche), `ReminderFilter`, `setReminders` (n'écrit que les rappels, sans dater la note, comme `updateReminders`), `openReminderNote` (note masquée : après déverrouillage, au-dessus des notes masquées) ; `NotesReader.notesWithAlarms` |
| `main/MainScreen.kt`, `main/NoteCard.kt` | Puce « Rappels », contrôle À venir / Passé / Tous, état vide ; rappel des cartes (`setupReminderMeta` : cloche, date, icône de répétition, barré une fois passé) |
| `editor/NoteEditor.kt`, `EditorContent.kt` | Menu ⋮ « Rappel… » (une note neuve est d'abord enregistrée ; grisé tant qu'elle est vide), pastille du rappel avant les libellés |
| `integration/AppWindows.kt`, `Main.kt` | `AppRequest` devient une interface scellée, avec `OpenNote(id)` : un clic sur la notification rouvre la fenêtre (ou la ramène) sur la note |
| `sync/ControlSocket.kt` | Commandes `reminders status` (JSON : actif, notifications montrées, prochaine échéance) et `reminders close` (essais) |
| `android/src/debug/…/SyncDebugReceiver.kt` | `create` accepte `reminder-at` (millisecondes) : rappel posé et alarme réglée comme l'éditeur, pour l'essai réel |
| `android/src/main/res/values{,-fr}/strings.xml` | 8 chaînes `desktop_*` (bloc « Rappels de l'app PC ») ; correction de la traduction française `of_the_month_last` (« Dernier jour du%1$s mois » → « Dernier %1$s du mois ») |
| `desktop/src/test/…/integration/dbus/TestBus.kt` | Le bus de test n'a plus les dossiers de services du système : sans cela, un appel à `org.freedesktop.Notifications` sans serveur faisait lancer `plasma_waitforname` par l'activation D-Bus (constaté une fois dans un test, sur le bus privé du test ; aucun effet sur la session) |

### Politique de doublon avec le téléphone (tâche 3)

Les deux appareils ont les mêmes rappels (synchro). Choix retenu, dans `ReminderAlarms` :

1. **Chaque appareil notifie les siens** : l'utilisateur est devant l'un ou l'autre ; le PC peut être coupé dans ses réglages
   (« Rappels › Notifier sur cet ordinateur », activé par défaut). *Écartés* : notifier sur un seul appareil (lequel ? le téléphone
   ne sait pas si le PC est allumé, et inversement sans échange en direct) ; échanger « notification vue / fermée » (l'état
   `isNotificationVisible` ne s'échange pas, choix de la 04 ; il faudrait changer le format d'échange et Android).
2. **Une occurrence n'est notifiée qu'une fois**, quand elle arrive pendant que l'app tourne ; une notification d'un rappel répété
   remplace la précédente (comme Android, même étiquette).
3. **Rattrapage** : une occurrence manquée pendant que l'app ne tournait pas (arrêtée, PC en veille) est notifiée au lancement ou au
   réveil, **si elle date de moins d'un jour** (`CATCH_UP_MILLIS`), une seule fois par rappel (la dernière), avec « Rappel manqué :
   date ». Premier lancement : rien du passé.
4. **Un rappel déjà passé quand le PC l'apprend** (reçu du téléphone, restauré, importé, modifié vers le passé) n'est pas notifié :
   l'appareil qui l'avait l'a fait ; Android ne notifie pas non plus un rappel réglé dans le passé.
5. Une notification disparaît quand son rappel est supprimé, ou que sa note quitte le dossier Notes (archive, corbeille,
   suppression) ; les rappels sont suivis par leur date et leur répétition, pas par leur numéro (une fusion peut renuméroter : 04).
6. Seules les notes du dossier Notes notifient (Android : `folder != NOTES` → rien).

Points des autres sous-étapes : **04** (renumérotation) traité par le suivi par date et répétition, l'état « notification affichée »
reste local ; **13** : une note masquée notifie comme sur Android, **sans rien d'elle** (« Note masquée » / « Cliquez pour l'afficher avec
le mot de passe de votre session »), le clic demande le mot de passe puis ouvre la note au-dessus des notes masquées ; l'écran des
rappels ne les montre pas ; **15** : restauration et import n'ont rien à replanifier, les alarmes relisent la base à chaque changement
(et les rappels passés ne sont pas notifiés, point 4) ; **16** : les notifications passent par `integration/dbus`, l'app les donne
fenêtre fermée.

### Vérifications

- Tests nouveaux : `:shared` `ReminderTimesTest` (9) ; Android `SharedReminderTimesTest` (1, 2 000 cas) ; `:desktop`
  `ReminderAlarmsTest` (14, horloge du test : une fois, répété, rattrapage, plus d'un jour, premier lancement, passé à l'arrivée,
  coupé, dossiers, disparition, renumérotation, clic, sans serveur, arrêt, boucle `run` en temps virtuel), `ReminderListTest` (7 :
  filtres, périodes, texte des notifications, note masquée), `DesktopNotificationsTest` (4, bus privé avec un faux serveur :
  arguments de Notify, icône, remplacement, signaux d'une autre app ignorés, fermeture, sans serveur), `RemindersScreenTest` (3 :
  puce et filtres, ligne qui ouvre la note, pastille → ajout « tous les jours » à l'heure suivante, suppression avec question, date de
  la note inchangée, menu « Rappel… » d'une note sans rappel).
- Images : 7 nouvelles `Reminders_*` (écran à venir clair/sombre, tous, éditeur, dialogue des rappels, nouveau rappel,
  répétition personnalisée), comparées à `android/…/redesign_light/06_reminders.png` ; réenregistrées (changement voulu) :
  `Main_*` (puce « Rappels » et rappel des cartes), `NotesApp_empty_*`, `Settings_*`, `Lock_settings_*` (section « Rappels »).
  `MainScreenScreenshotTest` fixe le fuseau Europe/Paris (heure du rappel d'une carte).
- Passage complet (JBR) : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test
  :desktop:verifyRoborazziJvm :desktop:check --continue` (12 min 50 s) : tout vert sauf **un** test Android sensible au temps,
  `DevicesViewModelTest.forgettingADeviceTellsItSoThatItForgetsThisPhone` (761 tests, 1 échec ; code non touché), **vert relancé
  seul** avec `SharedReminderTimesTest`. `:desktop` : 682 tests (+35), images vérifiées ;
  `:shared` JVM et Android verts.
- Aucune notification réelle posée, aucune app PC lancée sur le bus de la session, Pixel 7 non touché (réservé à l'utilisateur).

### Statut

**En partie** : code, tests et images faits et commités (commit « feat: rappels de l'app desktop … », non poussé) ; **l'essai réel
avec le Pixel 7 attend** que l'utilisateur libère le téléphone (consigne de l'orchestrateur). Ligne du tableau laissée `ongoing`.

### Reste à faire (seconde partie, Pixel 7 libre)

Essai réel : rappel créé sur le Pixel 7 (`SyncDebugReceiver create --es reminder-at …`, APK debug à installer), synchro avec une
app PC d'essai (dossier et `XDG_CONFIG_HOME` d'essai), notification constatée par `--control "reminders status"` et le journal de
l'app (`Rappel notifié`), puis retirée (`reminders close`).

### Ce que la suite doit savoir

- **18** : `reminders status` / `reminders close` ; `create … --es reminder-at <ms>` côté téléphone.
- **19** : documenter la politique ci-dessus et le réglage ; la page des rappels de Docusaurus décrit Android.
- `ReminderTimes` et `ModelExtensions.kt` doivent rester égaux (`SharedReminderTimesTest`).


## Questions pour l'utilisateur

Aucune question bloquante.

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants :

1. **Politique de doublon** (« Notes du sous-agent ») : les deux appareils notifient, le PC peut être coupé ; rattrapage d'un jour au
   plus ; rien pour un rappel déjà passé à son arrivée. Où : `ReminderAlarms` (`CATCH_UP_MILLIS`), `ReminderSettings`.
2. **Note masquée** : notification sans rien d'elle (comme Android), plutôt qu'aucune notification. Où : `reminderNotification`.
3. **Un seul dialogue** pour un rappel (date, heure, répétition) au lieu des trois dialogues successifs d'Android ; date en saisie
   (bouton pour le calendrier). Où : `ReminderEditDialog`.

Mineurs :

4. Un nouveau rappel propose **l'heure pleine suivante** (Android : maintenant). Où : `nextHour`.
5. Une note sans rappel ouvre directement « Ajouter un rappel » et le dialogue se ferme après l'enregistrement (Android reste sur la
   liste). Où : `NoteRemindersDialog`.
6. Répétition mensuelle sur un jour de la semaine : le jour est celui de la date choisie (Android garde l'ancien tant qu'on ne
   rechoisit pas l'option). Où : `RepetitionChoice.repetition`.
7. Notification : bouton « Ouvrir la note » seulement (Android a aussi « Supprimer ») ; la notification n'est pas mise à jour quand
   la note change (Android la rafraîchit) ; elle reste dans l'historique de Plasma si l'app est quittée. Durée : celle du serveur.
8. Clic sur une notification d'une note masquée alors que l'app est verrouillée : rien (déverrouiller l'app d'abord).
9. Traduction française `of_the_month_last` corrigée (« Dernier vendredi du mois ») : elle s'affiche aussi sur Android.
10. Section « Rappels » des réglages entre « Sécurité » et « Bureau » ; « Rappel… » en deuxième entrée du menu ⋮ de l'éditeur (après
    « Rechercher », comme la tuile d'Android).
11. `AppRequest` est passée d'une `enum` à une interface scellée (même noms) pour porter l'identité de la note.
