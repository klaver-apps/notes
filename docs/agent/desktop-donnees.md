# Données (desktop)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

`desktop/src/main/kotlin/com/klaver/notes/desktop/data/`. L'app ouvre ses données au démarrage (`NotesStorage`), avec ou sans
fenêtre.

```bash
# Lancer avec le jeu de notes d'essai (base vide, dossier d'essai seulement : --trial)
./gradlew :desktop:run --args="--data-dir /tmp/notes-essai --trial --sample-data"
desktop/build/launcher/notes-desktop --headless --data-dir /tmp/notes-essai --trial --sync-port 0 --no-discovery --sample-data &

# Regarder la base de l'app lancée (elle est chiffrée : sqlite3 ne l'ouvre pas)
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "data status"   # JSON : notes, révision, clé…
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "data dump"     # JSON : tout, notes comprises (dossier d'essai)

# Après un changement de schéma (nouvelle migration dans Schema.MIGRATIONS) : enregistrer desktop/schemas/<version>.sql
./gradlew :desktop:test --tests '*SchemaTest*' -Pnotes.schema.record
```

- **Fichiers du dossier de données** : `notes.db` (SQLite chiffré en entier, format SQLCipher 4), `attachments/` (pièces jointes
  chiffrées), `key.json` (où est la clé), `master.key` (la clé, quand elle est dans un fichier), `notes.lock`, `sync/`
  (`identity.p12`, clé de l'appareil, lisible par l'utilisateur seul et fermée par la clé des données ; `devices.json`, appareils
  appairés), `settings.json` (réglages), `lock.properties` (verrouillage), `backup-password.bin` (mot de passe des sauvegardes,
  chiffré), `reminders.properties` (jusqu'où les rappels ont été regardés), `logs/`, `control.sock` (canal des commandes, dans
  `$XDG_RUNTIME_DIR` si le chemin est trop long), `.notes-trial` (marque d'un dossier d'essai), `cache/` (cache des polices
  d'Apache PDFBox, `.pdfbox.cache` : pour tout dossier autre que celui par défaut, qui a le sien dans
  `$XDG_CACHE_HOME/com.klaver.notes`, `~/.cache/com.klaver.notes` ; `resolveCacheDirectory`, `usePdfBoxFontCache` au
  démarrage, jamais `~/.pdfbox.cache` ; les tests : `desktop/build/tmp/test-cache/pdfbox`, A8 de la revue 22 de
  `archive/document-scanning`). Schéma actuel de la base : 4
  (`desktop/schemas/4.sql` ; la version 4 ajoute l'index du texte des pages des documents, [documents-scan](documents-scan.md)). Le dossier est créé en `rwx------`, avec `attachments/`, `sync/` et `logs/` ; seul le dossier par
  défaut est remis en `rwx------` s'il était plus ouvert : l'app ne change jamais les droits d'un dossier existant donné par
  `--data-dir`, seulement ceux de ses sous-dossiers à elle (`prepareDataDirectory`, sous-étapes 21 et 23).
- **Clé** : option `--key-store auto|wallet|file` (ou `NOTES_KEY_STORE`). Par défaut (`auto`), KDE Wallet pour le vrai dossier de
  données de l'utilisateur, un fichier `master.key` (`rw-------`) pour tout dossier donné par `--data-dir` ou `NOTES_DATA_DIR` : les
  essais ne touchent donc jamais au portefeuille. **Ne jamais lancer un essai avec `--key-store wallet`** sans l'accord de
  l'utilisateur (c'est son gestionnaire de mots de passe) ; les tests utilisent un faux portefeuille (`FakeSessionBus`). Une clé du
  vrai dossier mise dans un fichier faute de portefeuille (`"walletLater"` dans `key.json`) y est déplacée au premier lancement où
  il répond (`KeyVault.moveToWallet`) ; Réglages › Avancé dit où est la clé, et qu'elle a été déplacée (`"movedFromFile"`).
- **Accès aux données** : l'interface lit par des `Flow` (`database.observeNotes(NoteQuery(…))`, `observe { … }`) et écrit par les
  fonctions `suspend` (`saveNote`, `updateNotes`, `write { … }`) ; la synchro utilise `readBlocking` / `writeBlocking(origin)`.
  Toute écriture d'une note ou d'une étiquette passe par `NotesWriter`, qui tient le suivi des changements (révision, origine,
  traces de suppression) ; jamais de SQL ailleurs. Les notes masquées ne sortent d'une liste qu'avec `hidden = true`.
- **Écritures de la fenêtre** : toute écriture d'une action de la fenêtre (épingle, couleur, étiquettes, déplacement,
  suppression, corbeille vidée, masquer, ordre des étiquettes, rappels, « Annuler », import d'un document, pages
  retravaillées, dernier enregistrement d'un onglet) passe par `PendingWrites` (`MainModel.writes` : `launch`, ou `await`
  quand la fenêtre attend le résultat), jamais par la seule portée de la fenêtre (`rememberCoroutineScope`, annulée quand
  elle s'en va : l'écriture serait perdue). `RunningApp.close` (`Main.kt`) les attend (5 s au plus) avant de fermer les
  données. Test : `WindowWritesTest` (remarque 1 de la revue 22 de `archive/document-scanning`). Ce qui ne passe que par
  l'interface avant d'écrire (enregistrer les onglets d'une note mise à la corbeille, demander si le mot de passe peut
  être demandé avant de masquer) reste dans la portée de la fenêtre : un geste fait pendant cette étape et la fenêtre
  fermée aussitôt est perdu.
- **Dans un test** : `NotesStorage.open(dossierTemporaire, KeyStorePreference.FILE)` puis `SampleData.fill(storage)` pour le jeu
  d'essai (20 notes, toujours les mêmes).
- Mode d'emploi complet (API pour l'interface et pour la synchro, format des fichiers) : `archive/app-linux-synchro/06-desktop-base-donnees.md`.
