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

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
