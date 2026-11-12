# 12 Pièces jointes desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 10. Statut : tableau de la spec.

## Objectif

Dans l'app PC, une note affiche et gère ses pièces jointes comme sur Android : images (ajout, miniatures, affichage en grand, suppression),
fichiers (ajout, ouverture avec l'app par défaut, suppression), enregistrements audio (lecture et enregistrement). Les formats sont
compatibles avec Android, puisque les pièces jointes passent d'un appareil à l'autre.

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Règles communes » (règle 4 : jamais le micro réel ; règle 5 : outils)
3. Ce fichier, puis les notes du sous-agent de la [10](10-desktop-editeur-texte.md) et de la [06](06-desktop-base-donnees.md) (stockage
   des pièces jointes)
4. Android, sous `android/src/main/java/com/klaver/notes/` : `presentation/activity/note/ViewImageActivity.kt`, `PlayAudioActivity.kt`,
   `RecordAudioActivity.kt`, `utils/audio/`, `data/model/FileAttachment.kt`, `Audio.kt`, l'affichage des pièces jointes dans l'éditeur

## Contexte utile

- **Micro du laptop : jamais** (règle 4, et règle de confidentialité de l'utilisateur). L'enregistrement se teste avec une source audio
  simulée ou injectée ; l'essai avec le vrai micro est une action de l'utilisateur.
- `ffmpeg` est installé sur le laptop. Le format d'enregistrement d'Android est à vérifier dans `utils/audio/`.
- Ouverture d'un fichier avec l'app par défaut : ne pas lancer d'app externe sur le bureau pendant les tests (point d'injection pour les
  tests).
- La synchro des pièces jointes est faite par la 07 ; ici, seulement l'interface et le stockage local via la 06.

## Tâches

1. Images : ajout (sélecteur de fichiers, glisser-déposer depuis le bureau), miniatures dans l'éditeur et sur les cartes, affichage en
   grand, suppression.
2. Fichiers : ajout, ouverture, suppression.
3. Audio : lecture (avec position et durée) et enregistrement au format compatible avec Android.
4. Tests (sources audio simulées) et images de référence.

## Hors périmètre

Transfert des pièces jointes entre appareils (07), scan de texte (OCR, hors PC).

## Conditions de succès

- Tests de `:desktop` verts ; `ktfmtCheck` vert.
- Un enregistrement fait sur le PC (source simulée) se lit sur le Pixel 7 après synchro, et inversement (si la 07 est terminée ; sinon,
  vérifier la compatibilité du format par un test).
- Captures de la fenêtre de l'app jointes au rapport.

## Actions de l'utilisateur

En fin d'étape, préparer une liste numérotée : enregistrer un court message avec le vrai micro sur le PC, le réécouter, le retrouver sur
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

### Ce qui a été fait (2026-11-12)

L'éditeur du PC gère les pièces jointes comme celui d'Android : bouton « + » de la barre du bas (« Ajouter des images », « Joindre
un fichier », « Enregistrer un audio », et pour une note « Lier une note », la feuille `AddNoteBottomSheet` d'Android), images au
-dessus du titre (une à la fois, recadrées, « 2/3 », précédente / suivante au survol), fichiers en pastilles sous le titre,
« Enregistrements audio » à la fin de la note (date et durée, comme `recycler_audio`). Les cartes montraient déjà la première
image (09).

| Fichier (`desktop/src/main/kotlin/com/klaver/notes/desktop/`) | Contenu |
| --- | --- |
| `attachments/AttachmentImport.kt` | `ImageType` (PNG, JPEG, WebP reconnus par leur contenu, comme `mimeTypeToFileExtension` d'Android ; GIF, BMP, TIFF, HEIF refusés « Format d'image non supporté », le reste « Image invalide »), `AttachmentImporter` (nom aléatoire + extension, nom d'origine gardé, type MIME, chiffré dans `AttachmentStore`), `addDropped` (images aux images, le reste aux fichiers) |
| `attachments/NoteAttachments.kt` | Ce que l'éditeur fait des fichiers : ajouter, « Enregistrer sous… », ouvrir avec une autre application (copie en clair sous son nom d'origine dans `PrivateTemp`), disponibilité de chaque fichier (`PRESENT`, `WAITING` = attendu de l'autre appareil, `MISSING`), enregistreur et lecteur ; `AudioDevices` / `LocalAudioDevices` (micro, sortie, `ffmpeg`) |
| `attachments/PrivateTemp.kt` | Dossier des fichiers en clair le temps d'un usage : `$XDG_RUNTIME_DIR/com.klaver.notes/<pid>` (mémoire, `rwx------`), sinon `<données>/tmp/<pid>` ; vidé à l'arrêt (`Main.kt`), ceux d'une app tuée au lancement suivant (`sweep`) |
| `attachments/SystemTools.kt` | `FilePicker` (dialogue de KDE `kdialog`, sinon `zenity`, sinon Swing ; dernier dossier retenu) et `FileOpener` (`xdg-open`, sinon `Desktop.open`), remplaçables (`LocalFilePicker`, `LocalFileOpener`) |
| `attachments/audio/` | `Pcm.kt` (format, niveau, mesure d'une fréquence), `AudioCapture` (`MicrophoneCapture` : Java Sound ; `SyntheticCapture` : son de N Hz, temps réel ou non), `AudioEncoder` (`AacEncoder` par `ffmpeg`, `WavEncoder`), `AudioRecorder` (démarrer, pause, reprendre, arrêter une fois, annuler ; les pauses ne comptent pas), `AudioDecoder` (`FfmpegDecoder` depuis une position, `JavaSoundDecoder` pour le WAV), `AudioOutput` (`SpeakerOutput`, `SilentOutput` au rythme réel ou accéléré), `AudioPlayer` (lecture, pause, saut, fin, durée trouvée à la fin si la note ne la donne pas), `Ffmpeg` (`NOTES_FFMPEG`, sinon le `PATH`) |
| `editor/AttachmentsController.kt` | Entre l'écran, la note (`NoteEditorState`) et les fichiers : ajout (dialogue, dépôt), progression, erreurs, questions avant suppression, image affichée en grand, fin d'un enregistrement |
| `editor/EditorAttachments.kt` | Écrans : bouton « + » et son menu, `ImagePager`, `FileChips` (clic : ouvrir ; clic droit : Ouvrir, Enregistrer sous…, Supprimer), `AudioSection` (clic : lecteur dans la ligne : lecture / pause, barre de position, « 0:01 / 0:02 », menu Enregistrer sous… / Supprimer), progression « Ajout des fichiers », dialogues (fichiers non ajoutés, « Supprimer… ? »), cible du glisser-déposer |
| `editor/ImageViewer.kt` | Une image dans toute la fenêtre (`ViewImageActivity`) : « 2 / 3 », Enregistrer sous…, Supprimer, ← / →, Échap |
| `editor/RecordAudioDialog.kt` | `RecordAudioActivity` : chronomètre, niveau du son, Enregistrer / Pause / Reprendre, Arrêter ; fermé pendant l'enregistrement : « Sauvegarder l'enregistrement ? » (Enregistrer / Annuler) ; sans micro : « Aucun micro n'est utilisable… » |

Ailleurs : `editor/NoteEditorState.kt` (`addImages`, `removeImage`, `addFiles`, `removeFile`, `addAudio`, `removeAudio` : changements
de la note, datés comme Android, hors « Annuler » comme Android), `editor/NoteEditor.kt` (mise en page, « + », visionneuse,
dialogues), `main/Thumbnails.kt` (largeur et capacité réglables ; **une image absente est relue quand la base change** : une image
reçue après sa note s'affiche sur la carte et dans l'éditeur sans relancer l'app), `main/MainModel.kt` (5 messages :
`FILE_SAVED`, `NO_APP_FOUND`, `ATTACHMENT_WAITING`, `CANT_LOAD_FILE`, `SOMETHING_WENT_WRONG`), `App.kt` (`NoteAttachments` créé
avec les données, passé à l'éditeur), `Main.kt` (`PrivateTemp`), `sync/ControlSocket.kt` (commandes d'essai
`attachment record-synthetic <s> [<hz>]` et `attachment probe <nom> [<hz>]`) ; 7 chaînes PC `desktop_*` dans
`android/src/main/res/values{,-fr}/strings.xml` (bloc « Pièces jointes de l'app PC ») ; récepteur de debug Android
(`android/src/debug/…/SyncDebugReceiver.kt` : `create … audio` / `synth-audio`, `probe-audio`, empreintes des enregistrements dans
`dump` ; `SyntheticAudio.kt` : un enregistrement fait par l'encodeur AAC du téléphone, sans micro) ; scénario `audio` de
`scripts/sync-e2e.sh` ; `CLAUDE.md` (« Pièces jointes (desktop) »), `AGENTS.md` (une ligne). Le code de production d'Android ne
change pas.

### Format des enregistrements (compatibilité avec Android)

- Android enregistre avec `MediaRecorder` en `MPEG_4` + `AAC` (`.m4a`, `Temp.m4a` puis `<uuid>.m4a`). Le PC fait le **même format** :
  AAC LC, mono, 48 kHz, 64 kb/s, conteneur MPEG-4 (`ffprobe` : `aac`, `LC`, `mov,mp4,m4a…`), nom `<uuid>.m4a`, durée en ms dans
  `NoteAudio.duration` (comptée sur le son enregistré, exacte). Java ne sait ni encoder ni décoder l'AAC : **`ffmpeg` du système**
  (installé, 7.1.5) encode pendant l'enregistrement (le son lui arrive par un tube) et décode pour la lecture.
- Sans `ffmpeg` : enregistrement en **WAV** 16 bits (Android le lit : `MediaPlayer` et `MediaMetadataRetriever`) et lecture du WAV
  seulement (un `.m4a` affiche « Installe ffmpeg pour lire cet enregistrement »). Le jeu d'essai du PC a déjà un WAV.
- **Vérifié de bout en bout** (Pixel 7, par le câble, `scripts/sync-e2e.sh --usb appairage audio pieces-jointes`, 13 vérifications
  sur 13) : un enregistrement fait par le code d'enregistrement du PC (son synthétique de 440 Hz à la place du micro) arrive sur le
  téléphone avec la même empreinte et **`MediaPlayer.prepare()` d'Android le lit** (`playerDuration` 3000 ms, type `audio/mp4`) ;
  un enregistrement fait par **l'encodeur AAC du téléphone** (`MediaCodec` + `MediaMuxer`, comme `MediaRecorder`, son de 660 Hz, sans
  micro) arrive sur le PC et **le décodeur du PC le lit** (3065 ms, le son de 660 Hz retrouvé à 0,99).

### Tests (`desktop/src/test/kotlin/com/klaver/notes/desktop/`)

| Classe | Ce qui est vérifié |
| --- | --- |
| `attachments/audio/AudioPipelineTest` (11) | Fichier AAC au format d'Android (`ffprobe`), son enregistré retrouvé au décodage (fréquence), décodage depuis une position, WAV sans `ffmpeg` (taille, contenu, position), pauses non enregistrées, rien d'enregistré → pas de fichier, annuler, pas de micro, lecteur (lecture, pause, saut, fin, rejouer), durée inconnue trouvée, fichier illisible → erreur |
| `attachments/AttachmentImportTest` (8) | Formats reconnus par le contenu, images ajoutées chiffrées sous un nom neuf (extension du format), images refusées avec les raisons d'Android, fichiers (extension, type), dépôt (images / fichiers), dossier privé (`rwx------`, nettoyage d'une app tuée, repli), nom de la copie en clair, ouverture d'un fichier par sa copie |
| `editor/NoteEditorAttachmentsTest` (3, base réelle) | Ajout et retrait enregistrés et datés, une pièce jointe reçue pendant l'édition gardée avec celles de l'éditeur, note neuve avec seulement un enregistrement créée |
| `editor/EditorAttachmentsScreenTest` (11, souris et clavier) | « + » → images ajoutées (« 2/2 »), image refusée (dialogue), visionneuse (→, Enregistrer sous…, Supprimer + question, Échap), fichier ouvert (copie en clair, nom d'origine), clic droit → Enregistrer sous… / Supprimer, lecture d'un enregistrement jusqu'au bout (sortie muette), suppression depuis le lecteur, **enregistrement d'un son synthétique** (Enregistrer, Pause, Arrêter → ajouté, `.m4a`), fermé pendant l'enregistrement → « Sauvegarder ? » → Annuler, pas de micro, note neuve avec seulement une image, fichier « En attente de la synchronisation » puis image qui arrive et s'affiche |
| `editor/AttachmentsScreenshotTest` (6 images `Attachments_*`) | Note avec images, fichiers, enregistrement (clair, sombre), menu « + », visionneuse (sombre), lecteur, dialogue d'enregistrement |

Les 20 images `Editor_*` et `List_*` sont réenregistrées : seule différence, le bouton « + » de la barre du bas (vérifié image par
image sur les différences de Roborazzi). `showEditorWindow` donne maintenant à l'éditeur ses pièces jointes et les faux (dialogues,
applications, son).

### Vérifications (JBR)

- Passage complet : `./gradlew ktfmtCheck :desktop:check :desktop:verifyRoborazziJvm :shared:allTests assembleDebug
  testDebugUnitTest verifyRoborazziDebug --continue` (11 min 53 s) : **`:desktop` 483 tests, 0 échec** (442 avant), images du PC
  vérifiées (`Attachments_*` nouvelles, `Editor_*` et `List_*` réenregistrées), `checkArdoiseSources` vert ; **Android 754 tests,
  0 échec**, images Android vérifiées, `assembleDebug` vert ; **`:shared` 201 sur la JVM**, 0 échec. Seul échec : `ktfmtCheckTest`
  (un fichier de test qu'un premier `ktfmtFormat` n'avait pas fini de formater) ; reformaté, `ktfmtCheck` vert sur les trois modules.
- `EditListCheckedSubtasksTest` et les tests de transport aux délais courts sont passés dans la suite complète (pas besoin de les
  relancer seuls).

- **Fenêtre réellement lancée** (`./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.note=…`, dossier d'essai, `--no-sync`,
  clé dans un fichier, fenêtre refermée par l'app) : « Week-end à la mer » en clair (images, « 1/3 ») et « Mémo vocal » en sombre
  (« Audio Recordings », date et « 0:02 » ; langue de la session : anglais). Fichiers : `desktop/build/captures/window-attachments-light.png`,
  `window-audio-dark.png`. Les fichiers, le lecteur, la visionneuse, le menu et le dialogue d'enregistrement sont dans les images
  `desktop/src/screenshots/Attachments_*.png`, regardées une à une.
- **Pixel 7** : build debug installé (récepteur de debug étendu) ; le téléphone était verrouillé au premier essai, déverrouillé par
  l'utilisateur ; scénarios `appairage`, `audio`, `pieces-jointes` par le câble : 13/13. Aucun micro utilisé (ni du PC, ni du
  téléphone), aucun son joué sur les haut-parleurs, aucun dialogue ouvert sur le bureau, aucun outil installé, Commons non modifié,
  `Notes-essai` non touché, Pixel 9a jamais branché.

### Problèmes rencontrés

- Le premier essai de bout en bout s'est arrêté : écran du Pixel 7 verrouillé (« Notes n'est pas au premier plan »). Déverrouillé
  (par l'utilisateur, en même temps qu'un balayage par adb), il passe.
- `pkill -f "Gradle Test Executor"` tue aussi le shell qui le lance (son motif est dans la ligne de commande) : pour arrêter un
  test bloqué, chercher le processus avec `pgrep` puis le viser par son numéro.
- Un test bloqué de mon fait (une lecture de la base dans un bloc d'écriture d'un autre fil : interblocage attendu) : corrigé
  dans le test.
- Le curseur Material 3 1.9 (piste épaisse, poignée en barre) était trop lourd pour un lecteur : piste et poignée fines
  (`SliderDefaults.Track` / `Thumb`, API expérimentale).

### Pour la suite

- **13 (notes masquées)** : les images d'une note masquée sont dans le même `AttachmentStore` (chiffrées) ; les copies en clair
  (`PrivateTemp`) sont en mémoire et supprimées à l'arrêt. La visionneuse et le lecteur ne s'ouvrent que depuis l'éditeur.
- **14 (réglages)** : rien de réglable ici (qualité d'enregistrement fixe : `AacEncoder.BIT_RATE`) ; « Masquer les images » des
  cartes (`CardOptions.hideImages`) existe déjà.
- **15 (sauvegardes)** : les fichiers d'une sauvegarde Android vont dans `Images/`, `Files/`, `Audios/` ; les lire avec
  `attachments.open(kind, nom)` et les ajouter avec `AttachmentStore.add` (même nom que dans la note).
- **16 (paquet)** : **dépendre de `ffmpeg`** (sinon WAV et pas de lecture des `.m4a` d'Android) et, pour le dialogue de fichiers,
  de `kdialog` ou `zenity` de préférence (Swing sinon). `PrivateTemp.sweep` tourne au lancement.
- **18 (bout en bout)** : scénario `audio` du script ; à essayer avec le vrai micro par l'utilisateur (ci-dessous).

### Statut

`done`, commit « feat: pièces jointes de l'app desktop (images, fichiers, lecture et enregistrement audio au format d'Android) »,
non poussé.

## Questions pour l'utilisateur

Aucune question bloquante.

**Action de l'utilisateur au moment de la revue : le vrai micro** (interdit aux agents). Le Pixel 7 est en anglais (libellés
anglais, le français entre parenthèses).

0. Dans un terminal : `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && ./gradlew :desktop:run --args="--data-dir /tmp/notes-revue-12 --sample-data --devices"`
   (à la fin : fermer la fenêtre, puis `rm -r /tmp/notes-revue-12`). Appairer le Pixel 7 comme à la 07 (point 2 de son action de
   l'utilisateur), sur le vrai point d'accès Wi-Fi ; puis « ← ».
1. Ouvrir « Réunion d'équipe », cliquer « + » (bas à gauche) → menu : Ajouter des images, Joindre un fichier, Enregistrer un audio,
   Lier une note.
2. « Enregistrer un audio » → dialogue « 0:00 » ; cliquer « Enregistrer » → KDE peut demander l'accès au micro ; dire une phrase :
   le chronomètre avance, la barre de niveau bouge avec la voix (si elle ne bouge pas : le micro n'est pas celui choisi par le
   système).
3. « Pause » → le chronomètre s'arrête ; « Reprendre », une autre phrase ; « Arrêter » → le dialogue se ferme, « Enregistrements
   audio » apparaît en bas de la note avec la date et la durée.
4. Cliquer la ligne → le lecteur s'ouvre et lit : la voix s'entend, sans la pause ; « 0:03 / 0:05 » avance ; cliquer au milieu de
   la barre → la lecture saute ; Pause / Lecture.
5. « ← », attendre quelques secondes ; sur le Pixel 7, ouvrir « Réunion d'équipe » → « Audio Recordings » ; toucher
   l'enregistrement → il se lit, même voix, même durée.
6. Sur le Pixel 7 : + › Record audio, une phrase, Stop, revenir à la liste → sur le PC, rouvrir la note → le second enregistrement
   est là et se lit (attendre « En attente de la synchronisation » s'il s'affiche).
7. Ajouter une photo par « + » › Ajouter des images (dialogue de KDE), puis glisser un PDF depuis Dolphin sur la note → la photo
   au-dessus du titre, le PDF en pastille sous le titre ; cliquer la pastille → le PDF s'ouvre dans le lecteur de PDF ; clic sur
   la photo → toute la fenêtre, ← → / Échap.
8. Sur le Pixel 7, la photo et le PDF arrivent dans la note.
9. Dire ce qui ne va pas à chaque point (ou « tout est bon »).

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants :

1. **`ffmpeg` du système pour l'audio** (encoder l'AAC des enregistrements, décoder pour la lecture) : Java ne connaît pas l'AAC,
   et c'est le format d'Android. Sans `ffmpeg`, WAV (lisible par Android, 6 fois plus gros) et lecture du WAV seulement. Le paquet
   (16) devra en dépendre. *Écartés* : une bibliothèque Java AAC (anciennes, non maintenues), JavaFX Media (lourd), GStreamer.
   Où : `attachments/audio/Ffmpeg.kt`, `AudioEncoder.preferred`.
2. **Micro par le son de Java** (ALSA, PipeWire), pas par `ffmpeg -f pulse` : la pause est propre et les tests remplacent le micro
   au même endroit. Non essayé avec le vrai micro (action de l'utilisateur). Où : `MicrophoneCapture`.
3. **Fichiers en clair seulement le temps d'un usage, en mémoire de session** (`$XDG_RUNTIME_DIR`, `rwx------`, vidé à l'arrêt) :
   l'enregistrement en cours (ffmpeg écrit un fichier), la lecture (le `.m4a` d'Android a son index à la fin : pas de lecture par un
   tube), un fichier ouvert avec une autre application (sous son nom d'origine ; supprimé à l'arrêt de Notes, même si l'autre
   application l'a encore ouvert). Où : `PrivateTemp`.
4. **Dialogues de fichiers : `kdialog` (KDE), sinon `zenity`, sinon Swing**, plutôt que le portail XDG par D-Bus (le client D-Bus
   de la 06 ne connaît pas les types du portail). Le dialogue n'est pas rattaché à la fenêtre (XWayland). Où : `SystemFilePicker`.

Mineurs :

5. **Lecteur dans la ligne de l'enregistrement** (Android : un écran à part) ; il lit dès qu'on l'ouvre ; un seul ouvert à la fois ;
   « Enregistrer sous… » et « Supprimer » dans son menu ⋮. Où : `AudioPlayerRow`.
6. **Dialogue d'enregistrement** qui attend « Enregistrer » (comme Android) ; barre de niveau du son en plus ; Annuler ou Échap
   pendant l'enregistrement → « Sauvegarder l'enregistrement ? » (« Annuler » de cette question = jeter, traduction d'Android).
7. **Images de l'éditeur à 320dp de haut au plus** (Android : 3/4 de la largeur, soit 516dp dans la colonne de 688dp : la moitié de
   la fenêtre). Où : `IMAGE_HEIGHT`.
8. **Fichiers en pastilles qui passent à la ligne** (Android : une rangée qui défile) ; clic : ouvrir ; **clic droit** : Ouvrir,
   Enregistrer sous…, Supprimer (Android : appui long → supprimer).
9. **« Enregistrer sous… »** (chaîne de Commons) partout (Android : « Enregistrer sur l'appareil », et « Partager », sans objet sur
   le PC) ; nom proposé : nom d'origine, ou la date pour un enregistrement ; message « Enregistré : nom ».
10. **Pièce jointe retirée : fichier supprimé un jour après** (`deleteUnused` de la 06) et non aussitôt comme Android ; pas
    d'« Annuler », une question avant (comme Android).
11. **Images refusées comme Android** : PNG, JPEG, WebP seulement (un GIF ou un HEIC est refusé « Format d'image non supporté ») ;
    déposé sur la note, un GIF devient un fichier.
12. **Glisser-déposer sur l'éditeur seulement** (pas sur l'écran principal pour créer une note) ; pas de collage d'image depuis le
    presse-papiers.
13. **« Lier une note » dans « + »** (comme Android) **et toujours dans le panneau « Aa »** (choix de la 10).
14. **« + » masqué pour une note de la corbeille**, et pas de suppression de pièce jointe là (comme les étiquettes de la 10).
15. Qualité d'enregistrement : AAC mono 48 kHz 64 kb/s (environ 0,5 Mo la minute). Où : `AacEncoder.BIT_RATE`, `PcmFormat.RECORDING`.
16. Visionneuse sur fond presque noir, image ajustée à la fenêtre, sans zoom.
17. Sept chaînes PC ajoutées (`desktop_open_file`, `desktop_file_saved`, `desktop_no_microphone`, `desktop_attachment_waiting`,
    `desktop_drop_to_attach`, `desktop_cant_play_audio`, `desktop_audio_needs_ffmpeg`), anglais et français.
18. Commandes d'essai `attachment record-synthetic` et `attachment probe` (refusées sur les données réelles, comme les autres) ;
    récepteur de debug d'Android étendu (`synth-audio`, `audio`, `probe-audio`) ; scénario `audio` ajouté à la liste par défaut du
    script.
