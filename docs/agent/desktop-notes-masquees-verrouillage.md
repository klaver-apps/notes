# Notes masquées et verrouillage (desktop)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

`desktop/src/main/kotlin/com/klaver/notes/desktop/lock/`. Les notes masquées et le verrouillage de l'app s'ouvrent avec le **mot
de passe de la session Linux**, demandé par polkit (`pkcheck`, dialogue de l'agent du bureau : l'app ne voit jamais le mot de
passe). `NotesLock` tient les deux verrous (créé par `Main.kt`, gardé d'une fenêtre à l'autre, passé à `NotesApp` puis à
`MainModel.lock`) ; `PolkitAuthenticator` pose la question ; options dans `<dossier de données>/lock.properties`.

```bash
# Tests : verrou (faux mot de passe, horloge de test), polkit (faux pkcheck ; sur le vrai système seulement ce qui ne demande rien),
# notes masquées dans la fenêtre (modèle, souris, clavier), images Hidden_* et Lock_*
./gradlew :desktop:test --tests '*lock*' --tests '*HiddenNotes*'
./gradlew :desktop:recordRoborazziJvm --tests '*HiddenNotesScreenshotTest*'
# L'action polkit de Notes est-elle installée ? (ne demande rien)
pkaction --action-id com.klaver.notes.unlock
```

- **Jamais le vrai mot de passe dans un test ou un essai** : les tests passent un `FakeAuthenticator` (`lock/FakeAuthenticator.kt`) ;
  `NotesLock.unavailable()` (défaut de `NotesApp` et `MainModel`) ne déverrouille jamais rien. Ne jamais lancer `pkcheck` avec
  `--allow-user-interaction` dans un test.
- **Action polkit** : `desktop/polkit/com.klaver.notes.policy` (deux actions `auth_self`, `com.klaver.notes.show-hidden-notes` et
  `com.klaver.notes.unlock`, rien de gardé par polkit). Sans elle, masquer est refusé et un dialogue dit pourquoi. Installée par le
  paquet ; pendant les essais, par l'utilisateur seulement :
  `sudo install -m 644 desktop/polkit/com.klaver.notes.policy /usr/share/polkit-1/actions/` (jamais par un agent).
- **Notes masquées** : entrée « Notes masquées » du menu de gauche → mot de passe → `Screen.HiddenNotes(folder)` dans la colonne
  des notes (leurs Notes / Listes, puces Archivées / Corbeille, recherche à elles) ; « Masquer » / « Ne plus masquer » dans le menu de la sélection et de l'éditeur (l'onglet se ferme), avec
  « Annuler ». Reverrouillées en quittant leurs écrans, fenêtre réduite ou fermée, 2 min sans usage (`HIDDEN_NOTES_IDLE_MILLIS`),
  app verrouillée ; leurs écrans sont alors quittés et **les onglets de notes masquées se ferment**, enregistrés
  (`EditorTabs.closeHidden`). Verrouillées, aucune note masquée ne s'ouvre dans un onglet (`EditorTabs.open` renvoie `null`), et
  l'onglet d'une note masquée ailleurs (téléphone, sélection) se ferme. Lues seulement déverrouillées (`hiddenNotesOf`,
  `hiddenSummary`).
- **Verrouillage de l'app** (désactivé par défaut) : section « Sécurité » des réglages (`LockSettingsSection`, options à part dans
  `lock.properties`) ; l'activer demande le mot de passe. Verrouillée au lancement puis après le délai
  sans usage (touche ou souris dans la fenêtre) ou dès que la fenêtre est quittée ; la fenêtre ne montre alors que `LockScreen`.
  Les onglets de l'éditeur sont enregistrés aussitôt et **gardés** (ceux des notes masquées fermés) : ils reviennent au
  déverrouillage de l'app.
- Détails (choix, limites) : `archive/app-linux-synchro/13-desktop-notes-masquees-verrouillage.md`.
