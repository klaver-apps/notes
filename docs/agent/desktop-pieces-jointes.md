# Pièces jointes (desktop)

> Page de détail de `CLAUDE.md` (index : « Où lire quoi »). Les chemins sont relatifs à la racine du dépôt.

`desktop/src/main/kotlin/com/klaver/notes/desktop/attachments/` (import, fichiers en clair temporaires, dialogues de fichiers, son)
et, dans l'éditeur, `editor/AttachmentsController.kt`, `EditorAttachments.kt`, `ImageViewer.kt`, `PdfViewer.kt`, `RecordAudioDialog.kt`. Bouton
« Joindre… » de la barre d'outils (images, fichier, enregistrement, « Lier une note »), images en haut du document, fichiers sous le titre,
enregistrements à la fin ; glisser-déposer de fichiers depuis le bureau (« Déposer pour joindre à la note » : cible
`rememberFileDropTarget`, faite une fois pour la note affichée, jamais recréée par une recomposition, sinon la fenêtre refuse les
fichiers : P6 de 21c ; dépôt accepté en copie, `acceptAsCopy` ; test `DesktopDropTest` avec de vrais événements AWT, voir
[documents-scan](documents-scan.md), sous-étape 17, « Cibles du glisser »).

```bash
# Tests : son (enregistrement, encodage, décodage, lecteur), import, éditeur (souris, clavier), images Attachments_*
./gradlew :desktop:test --tests '*attachments*' --tests '*EditorAttachments*' --tests '*NoteEditorAttachmentsTest*'
./gradlew :desktop:recordRoborazziJvm --tests '*AttachmentsScreenshotTest*'
# Essai de bout en bout : enregistrement du PC lu par Android, enregistrement du téléphone lu par le PC (par le câble)
scripts/sync-e2e.sh --usb appairage audio
# Commandes d'essai (app lancée avec un dossier d'essai) : enregistrer un son synthétique, décoder un enregistrement
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "attachment record-synthetic 3 440"
desktop/build/launcher/notes-desktop --data-dir /tmp/notes-essai --control "attachment probe <nom> 440"
```

- **Micro et haut-parleurs : jamais dans les tests ni les essais.** `LocalAudioDevices` (micro `MicrophoneCapture`, sortie
  `SpeakerOutput`) est remplacé dans les tests par `TestAudioDevices` (son synthétique `SyntheticCapture`, sortie muette
  `SilentOutput`) ; de même `LocalFilePicker` (dialogues `kdialog`, `zenity` ou Swing) et `LocalFileOpener` (`xdg-open`) par des
  faux (`editor/AttachmentTesting.kt`) : aucun test n'ouvre de dialogue ni d'application.
- **Format des enregistrements** : celui d'Android (AAC LC dans un MPEG-4, `.m4a`), encodé par `ffmpeg` pendant
  l'enregistrement ; sans `ffmpeg` (`NOTES_FFMPEG=none` pour essayer), WAV, qu'Android lit aussi. La lecture décode par `ffmpeg`
  (sans lui : WAV seulement). Le paquet dépend de `ffmpeg`.
- **Fichiers en clair** (enregistrement en cours, lecture, fichier ouvert avec une autre application) : seulement dans
  `PrivateTemp` (`$XDG_RUNTIME_DIR/com.klaver.notes/<pid>`, en mémoire, `rwx------` ; sans `XDG_RUNTIME_DIR`, un dossier de
  l'utilisateur seul dans `/dev/shm`, vérifié ; le dossier de données en dernier recours, avec un avertissement au journal), vidé à
  l'arrêt et, après un arrêt brutal, au lancement suivant. Les pièces jointes restent chiffrées dans `attachments/`.
- **PDF joint** (P10 de 21c, demande de l'utilisateur ; il s'ouvrait dans l'app par défaut) : un clic sur sa pastille
  (`NoteFile.isPdf` : type `application/pdf`, ou nom en `.pdf` sans type) l'ouvre dans la visionneuse de Notes, un calque sur
  l'éditeur comme `ImageViewer` (`PdfViewer`, `AttachmentsController.viewedPdf`) : le lecteur des documents (`Reader` de
  `DocumentViewer.kt`, pages dessinées par PDFBox depuis le fichier déchiffré en mémoire, `DocumentPageImages`, jamais sur le
  disque ni gardées pour une note masquée, sans numéro dessiné dessus, P14 de 21c ; zoom « − 100 % + », ajusté à la largeur
  sans dépasser une page A4, un clic sur la valeur pour la pleine largeur, P15), « Page 1 sur N » (la page la plus
  visible), « Ouvrir avec l'app par défaut » (le comportement d'avant, `openWithDefaultApp`, aussi au clic droit de la
  pastille) et « Enregistrer sous… » ; Échap ou la flèche le ferment. Icône de la pastille d'un PDF : celle des documents
  (`NotesIcons.Document`). « Page 1 sur N » est un champ (P13 de 21c, `PageNumberField`) : un clic ou Ctrl+G, un numéro et
  Entrée vont à la page, Échap ferme le champ (pas la visionneuse). Tests `EditorPdfViewerTest`, images
  `Attachments_pdf_viewer_*`. Côté Android : A26 et A27 de 21b.
- **Images d'une note** (G2 de 21g, demande de l'utilisateur) : dès deux images, « 2 / 5 » dans le coin de l'image (`ImagePosition`,
  pastille `DarkBadge` de `main/NoteCard.kt`, celle du nombre de pages des documents) et un point par image dessous, celui de l'image
  affichée en accent (`ImageDots`, tag `EDITOR_IMAGE_DOT_TAG`, état `selected` ; ceux qui tiennent autour de l'image affichée s'ils
  sont trop nombreux), toujours visibles ; les flèches restent au survol. Une seule image : ni l'un ni l'autre. Même chose sur
  Android (`ImageDotsView`, `ImagePreviewPosition` d'`activity_edit.xml`, `EditActivity.showImagePosition`). Tests
  `EditorAttachmentsScreenTest` (`severalImages…`, `aSingleImage…`), `NoteImagesIndicatorTest` d'Android ; images
  `Attachments_note_*` et `NoteImagesIndicatorTest/`.
- **Molette sur les images d'une note** (G3 de 21g) : la molette et le pavé tactile (vertical ou de côté, et les boutons AWT 4 et
  5 du glissement de côté sous X11) au-dessus des images montrent la suivante ou la précédente, **une par geste** (`ImageWheel` :
  évènements à moins de `GESTURE_GAP_MILLIS`, 200 ms, les uns des autres ; petits pas cumulés jusqu'à un cran). Pas de boucle : au
  bout, le geste va à la note, qui défile. Un geste commencé pendant que les images bougent (la note qui défile les amène sous le
  pointeur) va à la note en entier. Passe `Initial`, avant le pager et la note. Tests `EditorImageWheelTest` (vrais évènements :
  ceux du test et ceux d'AWT sous X11, pas à pas par image).
- **Visionneuse d'une image** (`ImageViewer`, G4 de 21g) : les flèches ← → (déjà là avant G4), les boutons ronds et la molette ou le
  pavé tactile sur l'image (`Modifier.imageWheel`, le même `ImageWheel` que les images de la note : une image par geste, pas de
  boucle ; au bout, rien) montrent l'image précédente ou suivante. « Enregistrer sous… » a l'icône du même bouton d'Android
  (`ViewImageActivity` : `R.drawable.save`, donc `NotesIcons.Save`) ; la visionneuse des PDF et les menus des pièces jointes
  gardent `NotesIcons.SaveAs`. Tests `EditorImageViewerTest` (vrais évènements de clavier et de molette d'AWT), images
  `Attachments_viewer_{light,dark}`.
- Une pièce jointe retirée d'une note n'est pas supprimée aussitôt : `deleteUnused` la retire après un jour. Un fichier
  attendu de l'autre appareil (`PendingAttachment`) s'affiche « En attente de la synchronisation » puis apparaît à son arrivée.
- Détails (choix, limites) : `archive/app-linux-synchro/12-desktop-pieces-jointes.md`.
- **Enregistrement avant le clic** (09b) : `AudioRow` (`EditorAttachments.kt`) est dans le même encadré arrondi que le lecteur : icône de
  forme d'onde (`ArdoiseIcons.Waveform`, ajoutée dans Commons : `ardoise_ic_waveform`), date, durée, et un bouton lecture rond
  (anneau et triangle en accent) ; un clic n'importe où sur la rangée, bouton compris, ouvre le lecteur qui joue aussitôt ; la rangée a l'anneau de focus du design commun (au clavier seulement, 11). Tags de test :
  `EDITOR_AUDIO_WAVEFORM_TAG`, `EDITOR_AUDIO_PLAY_TAG` ; images `Attachments_recording_*`.
