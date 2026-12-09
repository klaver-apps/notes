# 22b Corrections de la revue finale

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-12-09. Source : le rapport
> [22-rapport-revue.md](22-rapport-revue.md) et sa vérification [22-verification.md](22-verification.md) (26 points confirmés avec
> preuve). Décision de l'utilisateur : **16.5 → A** (garder le comportement, corriger le texte) ; **tout le reste est à corriger**.
> Lancement après la session « Crash de l'onglet documents sur Pixel 9 » (qui touche les `*BottomSheet.kt` et les éditeurs).
> Lots L1 (Android) et L2 (PC et commun) en parallèle, puis L3 (documentation) et L4 (essais de bout en bout). Statut : tableau de la spec.

## Règles communes

Lire `CLAUDE.md`, `AGENTS.md`, les « Règles apprises en route » de la spec, ce fichier, puis pour chaque point sa ligne dans
`22-rapport-revue.md` **et** dans `22-verification.md` (la preuve et la vraie cause : elle prime sur le rapport, par exemple pour A3).
Bug : test qui échoue d'abord. Mémoire juste : Gradle avec `--no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx2560m
-XX:+UseParallelGC" -Pkotlin.compiler.execution.strategy=in-process`, commandes longues sous `timeout`, jamais de boucle d'attente
sans borne, jamais `./gradlew --stop`. Le hook pre-commit réindexe les `.kt` entiers : `git show --stat` après chaque commit. Notes
du sous-agent et choix dans ce fichier (préfixés par le lot).

## L1 · Android (`opus` / `high`)

- **A1** : « Detect » du recadrage hors du fil principal (décodage OpenCV, LiteRT) ; mesure avant / après sur le Pixel 7.
- **A3** : sauvegardes concurrentes du même éditeur qui écrivent une version fusionnée que l'éditeur ne montre pas (graine 24 de
  `NoteModelLifecycleFuzzTest`) : cause exacte d'après `22-verification.md`, test déterministe, correction ; le fuzz vert sur
  plusieurs graines et répétitions.
- **A4** : `Migration14EncryptedTest` (Pixel 7) attend une révision périmée. **Décision de l'utilisateur (2026-12-09) : pas besoin de
  supporter les anciennes versions de l'app pour les migrations de base** : simplifier ou retirer ce test de migration ancienne (le
  dire dans le commit) ; la migration de la version installée (15 → 16) reste testée.
  **Minimum à supporter (utilisateur, 2026-12-09)** : la version installée sur le Pixel 9a, Notes 7.11.4 debug (`versionCode`
  71140, installée le 2026-11-21, build du commit `053640c5`), base **version 15** : la mise à jour 15 → 16 doit garder toutes ses
  données (notes, listes, images, fichiers, labels, notes masquées, rappels, réglages, appairage), base chiffrée comprise.
- **Anciennes bases d'Android (utilisateur, 2026-12-09)** : « on peut retirer le support des anciennes bases avant celle du Pixel 9a ;
  aucun autre téléphone n'a une version plus ancienne » → retirer les migrations Room d'Android **avant la version 15** et leurs
  tests (dont `Migration14EncryptedTest`, qui règle A4), garder 15 → 16 et ses tests (base chiffrée comprise). Une base plus
  ancienne que 15 ne doit **pas** être effacée en silence (pas de `fallbackToDestructiveMigration`) : échec clair. Schémas exportés
  anciens : les garder s'ils servent aux tests restants, sinon les retirer. Le PC n'est pas concerné (ses migrations restent).
- **A6** : les tests instrumentés qui créent « Essai revue » et « Essai OCR » les suppriment à la fin.
- **A7** : garde-fou contre `am instrument` sur une classe `UiTestBase` (le test refuse de tourner hors de
  `connectedDebugAndroidTest`, ou équivalent sûr) ; `docs/agent/android-tests-instrumentes.md` à jour (nombre de tests compris).
- **02.6** : retirer l'écran de démonstration Compose (la condition de retrait de 02 est remplie).

## L2 · PC et commun (`opus` / `high`)

- **A2** : un PDF importé signé dont une page a été retirée n'est plus « signé » : exporté nettoyé comme les autres (signature
  vérifiée valable, pas seulement présente), mêmes octets sur les deux apps.
- **A5** : message des notes masquées vides du PC qui cite les documents (et `hidden-notes.mdx` si L3 ne l'a pas).
- **A8** : PDFBox n'écrit plus `~/.pdfbox.cache` (propriété `pdfbox.fontcache` vers le dossier de cache de l'app, ou dossier d'essai
  pour `--trial`).
- **A10** : barre « Ajout des fichiers » du PC en Ardoise, texte dans les chaînes (`desktop_*`).
- **deleteLabel** : les écritures ponctuelles du modèle du PC passent par `PendingWrites` (ou équivalent) et sont attendues à l'arrêt.
- **A30/G2** : `Scrollbars.kt` (Compose) déplacé dans Commons (D34), les autres apps compilent ; `ImageDotsView` : le dire dans les
  choix si laissé dans Notes.

## L3 · Documentation (`sonnet` / `high`, après L1 et L2)

- **A9** : politique de confidentialité et site : le téléchargement d'une langue envoie l'en-tête `User-Agent` standard d'Android.
- **16.5 → A** : le texte dit que le téléchargement continue tant que l'écran des langues est ouvert, même si l'app passe en fond, et
  s'arrête en quittant l'écran.
- **D1 à D9, 14.7, 18.8** : tels que décrits dans `22-rapport-revue.md` et confirmés dans `22-verification.md` (site, `AGENTS.md`,
  `VERSION = 4`, spec à jour des décisions D4 / D18 / D24 modifiées, statuts du tableau et des fichiers 21 à 21d, `design.md`,
  mesure Wi-Fi faite, `choix-a-valider.md` avec les réponses).

## L4 · Essais de bout en bout (`sonnet` / `high`, après L1 et L2)

- **A11** : `scripts/sync-e2e.sh` complet et `scripts/backup-e2e.sh --reset-phone` sur le Pixel 7 (autorisés par l'utilisateur ; le
  script oublie son PC d'essai), Wi-Fi puis câble si le réseau perd des paquets ; tout `ok`, ou anomalie écrite.

- **Mise à jour réelle depuis la version du Pixel 9a** : sur le **Pixel 7** (jamais le 9a, qui a les vraies notes), installer le build
  de `053640c5` (worktree à côté du dépôt, `installDebug`), y créer un jeu de données varié (notes, listes avec sous-tâches, images,
  fichiers, enregistrement audio, labels, couleurs, rappels, notes masquées, archive, corbeille, réglages, base chiffrée si l'option
  existe), puis installer `HEAD` par-dessus (`installDebug`, sans désinstaller) et vérifier que tout est là et que l'app s'ouvre sans
  erreur. Pour repartir de zéro et remettre ensuite le Pixel 7 dans son état, passer par le même chemin que `backup-e2e.sh
  --reset-phone` (autorisé par l'utilisateur), données du Pixel 7 sauvegardées avant et restaurées après.

## Fin

« Tout vérifier » vert (orchestrateur, groupe par groupe), puis archivage de `feat/document-scanning` et URL de publication (Q17).

## Notes du sous-agent

### L2 · PC et commun

- **A2** (`cf49ef7c`) : `isSigned` (`scan-core/src/pdfbox/…/DocumentPdfWriter.kt`, même source pour les deux apps) ne se
  contente plus d'un `/Sig` avec `/ByteRange` : la signature doit encore couvrir le fichier (`/ByteRange` bien formé, son trou
  est exactement son `/Contents` en hexadécimal `<…>`, la fin de ce qu'elle signe tombe sur le `%%EOF` d'une révision). Un
  PDF signé réécrit sans une page (P9) n'est donc plus « signé » : fusionné seul, sans `/Info` ni XMP. Test du contrat (deux
  apps) `aSignedPdfThatLostAPageIsMergedAsAnyOther` : rouge avant (« signed: copied byte for byte »), vert après ; le PDF signé
  intact reste copié à l'octet (`aDocumentThatIsOneSignedImportedPdfIsThatPdfByteForByte`).
- **A5** (`552e9330`) : `desktop_empty_hidden_notes_message` cite les documents (EN, FR), `hidden-notes.mdx` nomme l'onglet
  **Documents**. Test `HiddenNotesScreenTest.theEmptyHiddenNotesSayThatDocumentsCanBeHiddenToo` rouge avant (texte introuvable),
  vert après. Aucune image Roborazzi ne montrait ce message (`verifyRoborazziJvm` vert).
- **A8** (`63ce660f`) : `usePdfBoxFontCache(resolveCacheDirectory(dataDir))` au démarrage (`Main.kt`) : `pdfbox.fontcache`
  vers `$XDG_CACHE_HOME/com.klaver.notes` (`~/.cache/com.klaver.notes`) pour le dossier par défaut, `<dossier de
  données>/cache` pour tout autre (essais compris) ; les tests du PC vers `desktop/build/tmp/test-cache/pdfbox`
  (`desktop/build.gradle.kts`). `PdfBoxFontCacheTest` rouge avant (propriété absente), vert après. L'ancien
  `~/.pdfbox.cache` (475 Ko, 2026-11-22, chemins de polices seulement) est laissé : l'utilisateur peut le supprimer.
- **A10** (`552e9330`) : la barre « Ajout des fichiers » est `ArdoiseProgressIndicator(linear = true)`, texte
  `desktop_adding_files_progress` (`%1$s · %2$d/%3$d`, le mot `adding_files` de chaque langue gardé). `ImportProgressTest`
  rouge avant (pas de barre d'Ardoise), vert après ; images `ImportProgress_light/dark`.
- **Écritures du modèle du PC** (`6234a673`) : épingle, couleur, étiquettes de la sélection, déplacement, suppression
  définitive, corbeille vidée, masquer / afficher, suppression et ordre des étiquettes passent par `PendingWrites.launch` ; ce
  que la fenêtre attend (rappels, « Annuler », import d'un document, pages retravaillées de `DocumentViewerState`) par
  `PendingWrites.await` (la fenêtre annulée cesse d'attendre, l'écriture continue et est attendue à l'arrêt).
  `WindowWritesTest` rouge avant (« pinned » : rien d'écrit quand la fenêtre s'en va avant que la coroutine parte), vert après.
  `desktop-donnees.md` donne la règle.
- **A30/G2** : `Scrollbars.kt` déplacé dans Commons (`ArdoiseScrollbar.kt`, commit Commons `feat(ardoise): discreet vertical
  scrollbar…`), mêmes noms (`Modifier.verticalScrollbar`, public) ; côté Android, seuls la suppression du fichier et deux imports
  (`DocumentPageViewer.kt`, `PdfAttachmentViewer.kt`). `:desktop:updateArdoiseSources` (empreinte du nouveau fichier) : le PC a
  déjà sa barre (`ArdoiseVerticalScrollbar`, tenue à la souris), rien à porter. Les huit autres apps qui incluent `../commons`
  (Calendar, Clock, Contacts, Files, Launcher, Messages, Phone, Voice-Recorder) compilent (`compileFossDebugKotlin`, une à la
  fois ; Clock avec les changements non commités d'une autre session, non touchés).
- Vérifié : `:desktop:test` complet (1297 tests, 0 échec) et `:desktop:verifyRoborazziJvm` verts avant les commits ;
  `:desktop:checkArdoiseSources` vert.
- Reste, hors du lot : l'ajout de pièces jointes à une note (`AttachmentsController`, portée de l'éditeur) n'est pas passé par
  `PendingWrites` (fichiers copiés puis ajoutés à l'état de l'éditeur, enregistrés par l'onglet). La règle `ModifierComposed`
  de detekt (Compose) pourrait signaler le `composed {}` de la barre dans Commons (detekt de Commons non lancé).


## Questions pour l'utilisateur

## Choix à vérifier avec l'utilisateur en fin d'étape

- **L2 · A2** : « signature valable » = vérification de structure (la signature couvre encore ce fichier), pas vérification
  cryptographique (pdfbox-android est sans BouncyCastle). Un PDF signé puis complété par une mise à jour incrémentale reste
  « signé » (sa signature couvre une révision) et est copié à l'octet.
- **L2 · A8** : cache des polices dans `~/.cache/com.klaver.notes` pour le vrai dossier, dans `<dossier>/cache` pour tout autre
  dossier de données (pas seulement `--trial`).
- **L2 · A10** : barre aux couleurs d'Ardoise (accent sur `surfaceHigh`) et non plus à l'encre de la couleur de la note ; texte
  `%1$s · %2$d/%3$d` sans mot propre, pour garder « Ajout des fichiers » traduit dans toutes les langues d'Android.
- **L2 · écritures** : les écritures de la fenêtre tournent sur `Dispatchers.IO` (`PendingWrites`) et non plus en file sur le fil
  de l'interface : deux gestes à quelques millisecondes d'écart peuvent s'écrire dans un autre ordre (chaque écriture reste une
  transaction). Enregistrer les onglets avant une mise à la corbeille et demander si le mot de passe peut être demandé avant de
  masquer restent dans la portée de la fenêtre.
- **L2 · G2** : `ImageDotsView` reste dans Notes : c'est une `View`, D34 ne vise que les composants Compose et les ressources.
  Les samples de Commons n'ont pas de galerie des composants Compose d'Ardoise : rien à y ajouter pour la barre.

