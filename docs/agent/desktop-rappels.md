# Rappels (desktop)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

`desktop/src/main/kotlin/com/klaver/notes/desktop/reminders/` et `integration/DesktopNotifications.kt`. Mêmes rappels qu'Android :
bouton « Rappel… » de la barre d'outils de l'éditeur, pastille sous le titre (avec les étiquettes), entrée « Rappels » du menu de gauche (avec leur nombre) dès qu'une note a un rappel
(`Screen.Reminders` : à venir, passés, tous), rappel sur les cartes ; notifications du bureau (`org.freedesktop.Notifications`, par
`integration/dbus`) à l'heure prévue, avec ou sans fenêtre (`ReminderService`, lancé par `Main.kt` sauf `--headless` et capture).

```bash
# Tests : politique des notifications (horloge du test), écran et dialogues, notifications sur un bus privé, images Reminders_*
./gradlew :desktop:test --tests '*reminders*' --tests '*DesktopNotificationsTest*'
# Les dates des rappels sont les mêmes des deux côtés (2 000 rappels aléatoires)
./gradlew testDebugUnitTest --tests '*SharedReminderTimesTest*'
# Commandes de l'app lancée avec fenêtre ou --background (pas --headless : pas de rappels) : état (JSON : actif,
# notifications montrées, prochaine échéance), retirer les notifications
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "reminders status"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "reminders close"
```

- **Dates** : `ReminderTimes` de `:shared` (`shared/src/jvmCommonMain/…/shared/reminder`), portage de `ModelExtensions.kt`
  d'Android, qu'Android garde : changer les deux ensemble (`SharedReminderTimesTest`).
- **Politique** (`ReminderAlarms`) : chaque appareil notifie les siens (réglage « Notifier sur cet ordinateur »,
  `desktopReminderNotifications`, activé par défaut) ; une occurrence n'est notifiée qu'une fois ; une occurrence manquée app
  arrêtée est notifiée au lancement si elle a moins d'un jour (« Rappel manqué ») ; un rappel déjà passé quand le PC l'apprend
  n'est jamais notifié ; seules les notes du dossier Notes notifient ; une notification que le bureau ne peut pas montrer est
  retentée. `reminders.properties` du dossier de données garde jusqu'où l'app a regardé.
- **Note masquée** : notification sans rien d'elle ; le clic demande le mot de passe puis ouvre la note dans un onglet de l'écran des notes masquées (une note non masquée : dans un onglet, sur l'écran de notes affiché, ou sur la vue d'ensemble si l'écran n'a pas de liste). Écrire des rappels ne date
  jamais la note (`MainModel.setReminders`, comme `updateReminders` d'Android).
- **Jamais de vraie notification dans un test** : faux notifieur ou `dbus-daemon` privé avec un faux serveur (`TestBus`,
  `scripts/e2e-desktop/fake_notifications.py`). L'APK installé par adb n'a ni l'autorisation des notifications ni celle de l'alarme
  exacte : le téléphone ne notifie pas un rappel créé par adb sans elles.
- Détails (politique, choix, limites) : `archive/app-linux-synchro/17-rappels.md`.
