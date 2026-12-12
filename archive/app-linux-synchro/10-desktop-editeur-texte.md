# 10 Éditeur de texte desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `xhigh`. Dépend de : 09. Statut : tableau de la spec.

## Objectif

L'app PC édite une note texte comme Notes Android : cadre commun de l'éditeur (titre, barre du haut où le titre et la progression passent
quand ils défilent hors de l'écran, étiquettes, couleur, épinglage, archive, suppression, dates, mode lecture et mode édition), mise en
forme du texte (tous les types de `SpanRepresentation`, liens), annuler et rétablir, enregistrement avec les mêmes règles de dates
qu'Android. Le cadre servira aussi aux listes (11) et aux pièces jointes (12).

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Objectif », « Règles communes »
3. Ce fichier, puis les notes du sous-agent de la [09](09-desktop-ecran-principal.md), [06](06-desktop-base-donnees.md) et
   [08](08-design-compose.md)
4. Android, sous `android/src/main/java/com/klaver/notes/` : `presentation/activity/note/EditActivity.kt`, `EditNoteActivity.kt`,
   `EditTextPlainActivity.kt`, `FormattingActionModeCallback.kt`, `presentation/viewmodel/edit/NoteModel.kt` (règles de
   `modifiedTimestamp`), `utils/changehistory/` (annuler et rétablir), `data/model/SpanRepresentation.kt`,
   `presentation/view/note/action/MoreNoteBottomSheet.kt`

## Contexte utile

- Le texte enrichi en Compose est la difficulté principale : les spans doivent rester justes pendant la frappe, le collage, l'annulation et
  après une synchro reçue pendant l'édition (la note change en base pendant qu'elle est ouverte).
- Les règles de dates (modification, simple déplacement) doivent être identiques à Android : sinon la synchro (03, 07) voit de faux
  changements. Si la logique peut passer dans `:shared` sans changer Android, c'est préférable (tests Android verts).
- Le Pixel 7 sert de référence visuelle et de comportement (captures permises).

## Tâches

1. Cadre commun de l'éditeur, extensible pour la 11 et la 12.
2. Édition du texte avec mise en forme (barre ou menu de mise en forme, raccourcis clavier), liens cliquables en mode lecture.
3. Annuler et rétablir.
4. Enregistrement et règles de dates comme Android ; gestion d'une modification reçue par la synchro pendant l'édition.
5. Actions de la note (étiquettes, couleur, épingler, archiver, supprimer, dates).
6. Tests de comportement et images de référence (clair et sombre).

## Hors périmètre

Listes de tâches (11), pièces jointes (12), notes masquées (13), rappels (17).

## Conditions de succès

- Tests de `:desktop` verts ; `ktfmtCheck` vert ; Android vert si `:shared` a changé (`./gradlew assembleDebug testDebugUnitTest
  verifyRoborazziDebug`).
- Tests couvrant : chaque type de mise en forme, annuler et rétablir après mise en forme, collage, modification reçue pendant l'édition.
- Captures de la fenêtre de l'app (mécanisme de la 02) jointes au rapport.

## Actions de l'utilisateur

Aucune pendant la sous-étape. En fin d'étape, préparer une liste numérotée de vérifications de l'éditeur (action et résultat attendu).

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

L'app PC a son éditeur de notes, sur le modèle de `EditActivity` / `EditNoteActivity` de Notes Android : barre du haut (retour,
titre compact quand le titre a défilé, épingler, menu ⋮ avec les dates et les actions), titre, étiquettes en pastilles avec
« + Libellé », texte mis en forme, barre du bas (« Aa », couleurs | annuler, rétablir), fond et barres à la couleur de la note
(variantes sombres), colonne de lecture de 640dp centrée. L'éditeur provisoire de la 09 (`editor/DraftEditor.kt`) est supprimé ;
les listes gardent son édition provisoire des éléments, dans le nouveau cadre (`ListItemsDraft.kt`), jusqu'à la 11.

| Fichier (`desktop/src/main/kotlin/com/klaver/notes/desktop/`) | Contenu |
| --- | --- |
| `editor/RichText.kt` | Logique pure du texte : `StyleRun` (un style sur une plage, comme un span d'Android), conversion `NoteSpan` ↔ runs (`toStyleRuns`, `toNoteSpans` : les runs d'une même plage en un span, comme `getFilteredSpans`), `detectEdit` (ce qu'un changement du champ a fait : frappe, collage, coupure, suppression, composition), `afterEdit` (les runs suivent le texte comme `SPAN_EXCLUSIVE_EXCLUSIVE`), `withFormat` / `withoutFormat` / `hasFormat` / `linkAt`, mot au curseur, adresses web d'un collage, liens `note://`, occurrences d'une recherche |
| `editor/RichTextStyles.kt` | `richText` (texte + styles + surlignage de recherche ; styles superposés cumulés, ex. lien barré) et `RichTextTransformation` (le champ garde le texte brut, l'affichage met la forme) ; aussi utilisé par les cartes (`NoteCard`) |
| `editor/EditHistory.kt` | Annuler / rétablir : `FieldChange` (différence, pas d'instantané : notes longues), regroupement de la frappe par mot et de l'effacement, 1 000 pas comme `ChangeHistory` |
| `editor/NoteEditorState.kt` | L'éditeur sans l'interface : champs (`TextFieldValue`), runs, actions (styles, liens, annuler, épingler, couleur, étiquettes, déplacer, supprimer définitivement, recherche), enregistrements, fusion de ce qui change en base, fermeture ; `EditorClipboard` (mise en forme du dernier texte copié) |
| `editor/EditorStore.kt` | Lecture et écriture de la base pour l'éditeur : `save(id, base, note)` fusionne avec la base si elle a changé depuis `base` (dans la même transaction), `deleteEmptied`, tenue de la note (`editing.begin/end`) |
| `editor/NoteEditor.kt` | L'écran : barres, champs, panneaux, raccourcis, menu, dialogues ; `EDITOR_BOTTOM_BAR_HEIGHT` |
| `editor/EditorContent.kt` | Champ du texte (mise en forme, bulle du lien, Ctrl+clic, curseur seul ramené à la vue), pastilles des étiquettes, dates, défilement vers le curseur et l'occurrence cherchée, presse-papiers |
| `editor/EditorPanels.kt` | Panneau « Aa » (styles à bascule, explication et « Sélectionner le mot », « Lien… », « Lier une note », « Supprimer le formatage »), rangée des couleurs, infobulles avec raccourcis |
| `editor/EditorDialogs.kt` | Dialogue du lien (texte affiché, adresse ; « Effacer »), choix d'une note à lier (recherche) |
| `editor/LinkOpener.kt` | Ouverture des adresses (`Desktop.browse`, sinon `xdg-open`) ; `LocalLinkOpener` remplacé dans les tests |
| `editor/ListItemsDraft.kt` | Édition **provisoire** des éléments d'une liste (repris de `DraftEditor`), à remplacer par la 11 |
| `main/MainModel.kt` | `Screen.Editor(id, draft, session)` (`EditorSession` garde l'identité d'une note neuve créée, pour le retour depuis un lien), `PendingWrites` (écritures qui survivent à la fenêtre), `editorStore`, `openNote(id)` (lien), `notesToLink`, `onEditorEvent` (snackbars : déplacement avec « Annuler », étiquette retirée, texte coupé), `showMessage`, `clock` public, `Feedback.argument` et 5 nouveaux `FeedbackKind` |
| `App.kt`, `Main.kt`, `LaunchOptions.kt` | `NoteEditor` à la place de `DraftEditor`, snackbar au-dessus de la barre de l'éditeur, Ctrl+N depuis l'éditeur, messages ; `Main.kt` attend les derniers enregistrements (5 s au plus) avant de fermer les données ; option `--open-note <identité>` |
| `main/SelectionBar.kt`, `main/NoteCard.kt` | `LabelsDialog` générique (sélection ou note de l'éditeur), `ColorSwatch` partagé (icône « sans couleur » sur la couleur par défaut, comme Android) ; cartes mises en forme par `richText` |
| `ardoise/` | `ArdoiseIconButton(disabledTint)`, `ArdoiseOverflowMenu` / `ArdoiseDropdownMenu(header, tint)`, `ArdoiseDialog(neutralLabel)` |

Ailleurs : `shared/…/model/NoteEdits.kt` (`Note.datedForSave`, `dateWithoutMove`, `isSameAs`, `MAX_NOTE_TEXT_LENGTH`) et son test
(`:shared`, JVM et Android) ; `android/src/test/…/SharedModelsTest.kt` (la limite de longueur est celle d'Android) ;
`android/src/main/res/values{,-fr}/strings.xml` (3 chaînes PC, bloc « Éditeur de l'app PC ») ; `desktop/build.gradle.kts`
(`-Pcapture.note`) ; `CLAUDE.md` (« Éditeur (desktop) »), `AGENTS.md` (une ligne). L'app Android ne change pas (code de
production intact).

### Comme Android

- **Dates** (`Note.datedForSave`, dans `:shared`, reprise exacte de `NoteModel.saveNote` / `keepDateOfMove` / `keepDateOfFold` et
  de `BaseNote.equals`) : rien n'est écrit si seule la date diffère ; un changement date la note de l'enregistrement ;
  archivée, restaurée, masquée : sa date reste ; à la corbeille : datée de la suppression ; tâches seulement repliées : date
  gardée. « Annuler » d'un déplacement fait dans l'éditeur rend le dossier et, si la corbeille est en jeu, la date sans le
  déplacement (`dateWithoutMove`, comme `modifiedTimestampWithoutMove` + `moveBaseNoteBack`).
- **Mise en forme** : gras, italique, chasse fixe, barré, lien (adresse web ou note), « Supprimer le formatage » ; un style se
  met ou s'enlève sur la sélection (enlevé s'il y est déjà en partie), comme le panneau « Aa ». Les runs suivent le texte comme
  les spans d'Android : texte tapé au bord d'un mot gras : pas gras ; dedans : gras ; une sélection tapée par-dessus le début
  ou la fin d'un run reste dans le run.
- **Collage** : un texte copié dans un éditeur de l'app (Ctrl+C, Ctrl+X) se colle avec sa mise en forme (l'app la garde en
  mémoire, le presse-papiers du système ne garde que le texte) ; sinon ses adresses web deviennent des liens (Android :
  `findWebUrls` au collage).
- **Liens** : le curseur dans un lien montre une bulle (ouvrir, copier ou changer de note, modifier, supprimer), l'équivalent
  du dialogue qu'ouvre un toucher sur Android ; Ctrl+clic ouvre directement. « Supprimer le lien » enlève aussi son texte
  quand c'est l'adresse elle-même ou un lien vers une note (Android). Un lien vers une note s'ouvre dans l'éditeur (« Retour »
  revient à la première) ; « Lier une note » choisit une note (notes et archives, jamais une note masquée) et insère son titre
  (sans titre : le dialogue du lien demande le texte). Les liens sont `note://<identité>/<NOTE|LIST>` (07).
- **Annuler / rétablir** : texte et mise en forme du titre et du texte (pas les étiquettes, la couleur, l'épinglage, comme
  Android) ; boutons et Ctrl+Z / Ctrl+Maj+Z (ou Ctrl+Y) ; le champ concerné reprend le focus.
- **Actions** : épingler (barre du haut) ; couleur (rangée au-dessus de la barre du bas) ; étiquettes (« + Libellé » : dialogue
  des étiquettes ; clic sur une pastille : « Retirer », snackbar avec « Annuler ») ; menu ⋮ : dates (« Modifié … · Créé le … »),
  Rechercher, Libellés…, Archiver / Désarchiver, Supprimer ; dans la corbeille : Rechercher, Restaurer, Supprimer
  définitivement… (question, sans « Annuler », comme Android). Un déplacement ferme l'éditeur et la liste propose « Annuler ».
- **Recherche dans la note** (tuile « Rechercher » d'Android) : Ctrl+F ou menu ; occurrences surlignées, « 2/40 », précédente /
  suivante (Entrée, Maj+Entrée), Échap ferme.
- **Note neuve** : le curseur dans le texte ; créée seulement une fois non vide. **Note vidée** (titre et texte) puis fermée :
  supprimée définitivement (`checkSave` d'Android). **Titre** : un paragraphe, Entrée va au texte, enregistré sans les espaces
  des bords. **Longueur** : 393 216 caractères au plus (limite d'Android, `MAX_NOTE_TEXT_LENGTH`), au-delà le texte collé est
  coupé avec le message d'Android.

### Synchro et note changée pendant l'édition

- L'éditeur **tient sa note** (`database.editing.begin`) dès l'ouverture d'une note existante (ou la création d'une neuve),
  jusqu'à la fin de son dernier enregistrement (`end` dans `NoteEditorState.close`) : ce que la synchro reçoit pour elle
  attend (règle de la 07, comme Android).
- Ce qui change quand même la note en base pendant l'édition (renommage ou suppression d'une étiquette, reçu ou fait ici,
  commandes d'essai `--control note update`, action de l'écran principal) est **fusionné dans l'éditeur** dès que la base le
  dit (`onStored` : `mergeNote` entre la version d'où vient l'éditeur, l'éditeur et la base), le curseur suit son texte, la
  mise en forme reçue est gardée. Une note supprimée définitivement pendant l'édition ferme l'éditeur sans la recréer.
- **Un enregistrement n'écrase jamais la base** : `EditorStore.save(id, base, note)` relit la note dans la transaction
  d'écriture ; si elle n'est plus `base`, il écrit la fusion, et ce qui a été tapé pendant l'écriture est refait dessus. Un
  enregistrement commencé n'est jamais annulé (sinon sa note serait écrite sans que l'éditeur le sache).
- La fermeture (même celle de la fenêtre) fait le dernier enregistrement dans `PendingWrites` (fil à part) ; `Main.kt` attend
  ces écritures 5 s au plus avant de fermer la synchro et les données.

### Problèmes rencontrés

- **La note sautait en haut quand on cliquait dans un long texte** : à la prise du focus, le champ de Compose demande à montrer
  tout le champ, puis son curseur tel qu'il était avant le clic (le début). Corrigé par un `BringIntoViewResponder` entre le
  champ et le défilement, qui répond toujours « le curseur actuel » (`CursorOnlyBringIntoView`) ; test
  `aClickInALongNoteDoesNotMoveIt`.
- Le champ de Compose a son propre « Annuler » (Ctrl+Z) : intercepté avant lui (l'historique de l'éditeur suit aussi la mise
  en forme). Le champ ne garde pas de styles dans son texte : la mise en forme est tenue à part et affichée par une
  `VisualTransformation`.
- Les tests ont un faux presse-papiers et un faux navigateur (`EditorTesting.kt`) : aucun test ne lit ni n'écrit le
  presse-papiers de la session, n'ouvre le navigateur.
- `kotlin.test` n'est pas dans les dépendances de test du PC : tests en JUnit.

### Pour la suite

- **11 (listes)** : remplacer `ListItemsDraft` dans `NoteEditor.kt` (`when (note.type)`), passer par
  `NoteEditorState.setItems` ; l'historique (`EditHistory`, `FieldChange`) ne connaît que le titre et le texte : à étendre aux
  éléments (Android : `ListManager`). Le repli (`collapsed`) garde déjà la date (`datedForSave`). Pas encore de recherche ni de
  « Convertir en liste / en note » (Android : menu ⋮ « Convertir ») : à ajouter avec les listes.
- **12 (pièces jointes)** : bouton « + » de la barre du bas (Android : ajouter des images, joindre un fichier, enregistrer,
  « Lier une note ») ; « Lier une note » est aujourd'hui dans le panneau « Aa » (à déplacer ou garder). `note.images/files/
  audios` sont dans `NoteEditorState.note` ; une note avec seulement des pièces jointes n'est pas « vide ».
- **13 (notes masquées)** : action « Masquer » à ajouter au menu ⋮ (`editorMenu`) ; masquer est un déplacement pour les dates
  (`datedForSave`) ; l'événement `Moved` ne suit que le dossier.
- **14 (réglages)** : taille du texte de l'éditeur (Android `textSizeNoteEditor`, 16 par défaut : titre = texte × 1,25),
  délai d'enregistrement (Android 5 s, ici 1 s fixe : `NoteEditorState.SAVE_DELAY_MILLIS`), couleur par défaut d'une note
  neuve, couleurs personnalisées (« Autres couleurs… »).
- **17 (rappels)** : pastille du rappel sous le titre (Android `EditNoteReminderChip`), tuile « Rappel… ».
- **Côte à côte au-delà de 840dp** : non fait (voir « Choix à vérifier », 2).

### Vérifications (JBR, `export JAVA_HOME=~/android-studio/jbr`)

- Premier passage : `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test
  :desktop:verifyRoborazziJvm :desktop:check --continue` (14 min 37 s) : `assembleDebug` vert, `:shared` **198 sur la JVM et
  198 sur Android** (193 avant, +5 `NoteEditsTest`), `:desktop:test` et `:desktop:verifyRoborazziJvm` verts,
  `checkArdoiseSources` vert ; deux échecs : `ktfmtCheckTest` (un fichier de test modifié après le formatage, reformaté) et
  **`EditListCheckedSubtasksTest` d'Android** (ligne 206 : la note enregistrée en arrière-plan à la fermeture de l'éditeur
  Android n'était pas encore écrite sous la charge du passage complet ; le code Android n'a pas changé, seulement 3 chaînes
  et `SharedModelsTest`) : relancé seul, vert.
- Second passage, après le formatage et les derniers changements du focus de l'éditeur : `./gradlew ktfmtCheck :desktop:test
  :desktop:verifyRoborazziJvm :desktop:check verifyRoborazziDebug --continue` → **BUILD SUCCESSFUL (12 min 59 s)** : Android
  **753 tests, 0 échec** (images Android vérifiées), `:desktop` **270 tests, 0 échec** (214 avant : +58 nouveaux, −2 de
  l'éditeur provisoire), images du PC vérifiées, `ktfmtCheck` vert sur les trois modules.
- Nouveaux tests (`desktop/src/test/kotlin/com/klaver/notes/desktop/editor/`) :

  | Classe | Ce qui est vérifié |
  | --- | --- |
  | `RichTextTest` (13) | Chaque type de `SpanRepresentation` ↔ runs et retour ; frappe au bord / dedans d'un run, effacement, sélection tapée par-dessus (règles d'Android) ; chaque style mis et enlevé, runs réunis, « effacer » au milieu ; ce qu'un changement du champ a fait (frappe, collage, coupure, retour arrière, mot effacé, composition) ; adresses d'un collage ; liens `note://` ; mot au curseur ; recherche ; styles superposés affichés |
  | `NoteEditorStateTest` (20, base réelle) | Note neuve créée une fois non vide, datée de l'enregistrement, tenue puis rendue ; note ouverte non réécrite ; dates (changement, épinglage et couleur depuis l'éditeur, archivage, corbeille, « Annuler » avec la date sans déplacement) ; note vidée supprimée ; « Supprimer définitivement » ; texte trop long coupé ; **chaque mise en forme** enregistrée ; **annuler / rétablir après une mise en forme** et la frappe dans un mot gras ; pas du titre ; **collage** (mise en forme copiée, adresses) ; liens ajoutés, modifiés, supprimés ; **modification reçue pendant l'édition** (étiquette renommée et note changée par un autre appareil, fusionnées, curseur suivi), enregistrement qui fusionne au lieu d'écraser, mise en forme reçue gardée, note supprimée pendant l'édition, note de l'écran périmée ; étiquette retirée et « Annuler » (éditeur ouvert ou fermé) ; recherche |
  | `NoteEditorScreenTest` (14, souris et clavier) | Raccourcis de mise en forme + Ctrl+Z / Ctrl+Maj+Z ; panneau « Aa » (styles grisés, « Sélectionner le mot », bascule, « Lien… ») ; bulle du lien (ouvrir, copier) et Ctrl+clic ; lien vers une note ouvert puis « Retour » ; « Lier une note » ; collage (Ctrl+C / Ctrl+V : mise en forme, adresse) ; boutons annuler / rétablir ; épingler, étiquettes, « Retirer » + « Annuler » ; archiver par le menu + « Annuler » (date gardée) ; supprimer définitivement (question) ; **étiquette renommée en base pendant l'édition** ; un clic dans une longue note ne la fait pas sauter (titre compact) ; Échap ferme le panneau puis l'éditeur ; note neuve (focus dans le texte, titre sans espaces) |
  | `EditorScreenshotTest` (10 images `Editor_*`) | Note colorée mise en forme (clair, sombre), panneau « Aa » avec sélection (clair) et sans (sombre), bulle d'un lien, rangée des couleurs, recherche, note neuve, liste (provisoire), fenêtre étroite |
  | `NoteEditsTest` (`:shared`, 5) | Dates d'enregistrement d'Android : rien si seule la date diffère, changement, déplacement, corbeille, restauration, repli, date sans déplacement |

  Plus `LaunchOptionsTest` (+1, `--open-note`) et `SharedModelsTest` d'Android (la limite de longueur est la même).
- **Fenêtre réellement lancée** (`./gradlew :desktop:captureWindow -Pcapture.sampleData -Pcapture.note=… -Pcapture.theme=light|dark`,
  dossier `desktop/build/tmp/capture-data`, `--no-sync`, clé dans un fichier) : « Réunion d'équipe » en clair et
  « Courses de la semaine » en sombre, rendus comme dans les tests (langue de la session : anglais) ; fenêtres refermées par
  l'app, journal sans erreur. Les images de référence `desktop/src/screenshots/Editor_*.png` ont été regardées une à une et
  comparées aux images d'Android (`redesign_{light,dark}/10_editor_note`, `13_editor_colors`, `14_editor_format_panel`,
  `11_editor_list`, `12_editor_more_options`).
- Aucun téléphone utilisé (consigne : le Pixel 7 sert aux essais de l'utilisateur), aucun outil installé, Commons non modifié,
  `Notes-essai` non touché, aucune app lancée avec le port de synchro.

### Statut

`done`, commit « feat: éditeur de texte de l'app desktop (mise en forme, liens, annuler, dates d'Android, note changée
pendant l'édition) », non poussé.

## Questions pour l'utilisateur

Aucune question bloquante.

**Vérifications à faire par l'utilisateur au moment de la revue** (fenêtre de l'app avec le jeu d'essai, dossier de données
d'essai, sans synchro) :

0. Dans un terminal : `cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && ./gradlew :desktop:run --args="--data-dir /tmp/notes-revue-10 --sample-data --no-sync"`
   (à la fin : fermer la fenêtre, puis `rm -r /tmp/notes-revue-10`).
1. Cliquer la carte « Réunion d'équipe » → l'éditeur prend la fenêtre, fond bleu, titre, pastille « Travail », « + Libellé »,
   texte avec gras, italique, lien, chasse fixe, barré, barre du bas « Aa », palette, flèches → ressemble à l'éditeur du
   téléphone.
2. Cliquer après « Budget », taper un mot → il s'insère ; cliquer « ← » → la carte montre le mot ; rouvrir la note → il y est.
3. Double-cliquer un mot, Ctrl+B → gras ; Ctrl+I, Ctrl+E (chasse fixe), Ctrl+Maj+X (barré) ; Ctrl+M → la mise en forme du mot
   disparaît. Taper au milieu d'un mot gras → gras ; juste après lui → pas gras.
4. Bouton « Aa » (bas à gauche) → panneau : sans sélection, styles grisés, « Sélectionnez du texte… » et « Sélectionner le mot » ;
   avec une sélection, les boutons s'allument quand le texte a le style ; Échap ferme le panneau.
5. Ctrl+Z plusieurs fois → les changements s'annulent mot par mot (mise en forme comprise), Ctrl+Maj+Z les refait ; les flèches
   du bas sont grisées quand il n'y a rien à annuler ou à refaire.
6. Cliquer dans le lien → une bulle sous lui : ouvrir (le navigateur s'ouvre sur example.org), copier (message « Lien copié… »),
   modifier (dialogue), supprimer ; Ctrl+clic sur le lien l'ouvre directement.
7. Sélectionner un mot, Ctrl+K (ou « Lien… » du panneau) → dialogue « Éditer le lien » ; saisir une adresse, « Enregistrer » →
   le mot devient un lien.
8. Sélectionner du texte en gras, Ctrl+C, Ctrl+V ailleurs dans la note → collé en gras ; copier une adresse dans le navigateur
   et la coller → elle devient un lien.
9. Panneau « Aa » → « Lier une note » → choisir « Lectures » → le mot « Lectures » est un lien ; cliquer dedans → bulle →
   « Ouvrir la note » → « Lectures » s'ouvre ; « ← » revient à « Réunion d'équipe ».
10. Palette (bas) → rangée des couleurs → une couleur → fond et barres changent ; « ← » → la carte a la couleur.
11. Punaise (haut) → la note se désépingle (l'icône change) ; « + Libellé » → cocher « Voyage » → pastille ajoutée ; cliquer la
    pastille « Travail » → « Retirer » → snackbar « « Travail » retiré de la note · Annuler » → « Annuler » → elle revient.
12. Menu ⋮ → en haut, les dates (« Modifié … · Créé le … ») ; « Archiver » → retour à la liste, snackbar « 1 note archivée ·
    Annuler » → « Annuler » → la note revient à sa place.
13. Ouvrir « Lectures » (longue), faire défiler → le titre passe dans la barre du haut ; cliquer au milieu du texte → la vue ne
    saute pas ; Ctrl+F, taper « défiler » → occurrences surlignées, « 1/40 », Entrée → suivante ; Échap ferme la recherche.
14. Menu ⋮ de l'écran principal → « Éléments supprimés » → ouvrir « Brouillon à jeter » → ⋮ → « Supprimer définitivement… » →
    question → « Supprimer » → la note disparaît.
15. Ctrl+N → note neuve, le curseur dans le texte ; taper une ligne, Échap → la carte apparaît ; Ctrl+N puis Échap sans rien
    taper → aucune note créée. Ouvrir une note, effacer son titre et son texte, « ← » → la note est supprimée (comme Android).
16. Relancer avec `--theme dark` → mêmes écrans, couleurs lisibles (notes colorées en variantes sombres).
17. Plus tard, avec le téléphone appairé (facultatif) : ouvrir une note sur le PC et la modifier sur le téléphone → la
    modification arrive sur le PC à la fermeture de l'éditeur du PC (la note est tenue pendant l'édition) ; renommer son
    étiquette sur le téléphone pendant qu'elle est ouverte sur le PC → la pastille change aussitôt sur le PC.
18. Dire ce qui ne va pas à chaque point (ou « tout est bon »).

## Choix à vérifier avec l'utilisateur en fin d'étape

Structurants :

1. **Structure de l'éditeur du téléphone gardée** : barre du haut (retour, épingler, ⋮) et barre du bas (« Aa », couleurs |
   annuler, rétablir), comme Android. Les guides de bureau déconseillent les commandes en bas de fenêtre ; l'autre choix serait
   une barre d'outils en haut. Où : `NoteEditor.kt` (`EditorTopBar`, `EditorBottomBar`).
2. **Pas de côte à côte liste / note au-delà de 840dp** (le design commun le prévoit pour une app à un seul but) : l'éditeur prend la
   fenêtre, texte en colonne de 640dp centrée. Raisons : la place de lecture (une note longue à côté d'une grille réduite), la
   navigation de la 09 (pile d'écrans, sélection, raccourcis) à revoir, et le risque pour les tests de la 09. Si l'utilisateur
   le veut : `MainModel` calculerait la liste de « l'écran sous l'éditeur », `NotesWindow` poserait `NotesScreen` et
   `NoteEditor` dans une `Row` au-delà de 840dp, un clic sur une carte remplacerait l'éditeur (l'éditeur fusionne déjà ce que
   la liste change dans sa note).
3. **Mode lecture et mode édition** : Android n'a plus de mode lecture (retiré, la valeur `viewMode` est seulement gardée) ;
   une note existante s'ouvre sans curseur (lecture), un clic place le curseur (édition), un lien s'ouvre par sa bulle ou par
   Ctrl+clic. Pas de bouton lecture / édition ; `viewMode` des notes laissé tel quel (Android le remet à « édition » au premier
   enregistrement). Où : `NoteEditor.kt`.
4. **Note tenue pendant toute l'édition** (consigne de la 07, comme Android) : une modification du téléphone sur une note
   ouverte sur le PC n'arrive qu'à la fermeture de l'éditeur ; sur un PC, une note peut rester ouverte longtemps. Comme
   l'éditeur fusionne ce qui change en base et n'écrase jamais rien, il pourrait ne tenir la note que pendant qu'elle a des
   changements non enregistrés (la modification du téléphone arriverait alors en direct dans l'éditeur ouvert). Où :
   `NoteEditorState.hold` / `close`.
5. **Dates exactement celles de l'éditeur d'Android** (`datedForSave` dans `:shared`) : depuis l'éditeur, épingler, changer la
   couleur ou les étiquettes date la note de l'enregistrement (c'est ce que fait Android dans son éditeur ; depuis la sélection
   de l'écran principal, la date ne change pas). Où : `shared/…/model/NoteEdits.kt`.
6. **Une note vidée puis fermée est supprimée définitivement**, sans « Annuler », comme Android (`checkSave`). Où :
   `NoteEditorState.finalSave`.
7. **Enregistrement 1 s après le dernier changement** (Android : 5 s par défaut, réglable), à la fermeture et par Ctrl+S : la
   synchro envoie ainsi les changements presque en direct. Où : `NoteEditorState.SAVE_DELAY_MILLIS`.

Mineurs :

8. **Annuler mot par mot** (Android : caractère par caractère), 1 000 pas ; l'historique est vidé quand le texte change par
   ailleurs (fusion) ; ne couvre que le titre et le texte (comme Android).
9. **Raccourcis** : Ctrl+B, Ctrl+I, Ctrl+E (chasse fixe), Ctrl+Maj+X (barré), Ctrl+K (lien), Ctrl+M (supprimer le formatage),
   Ctrl+Z, Ctrl+Maj+Z / Ctrl+Y, Ctrl+F (rechercher dans la note), Ctrl+S, Échap, Ctrl+N ; rappelés dans les infobulles
   (« Gras (Ctrl+B) »). Où : `NoteEditor.kt` (`onKey`).
10. **Panneau « Aa » complet** (celui d'Android sans clavier) au-dessus de la barre du bas, avec **« Lier une note »** (Android :
    dans la feuille « + », que la 12 ajoutera). Ses boutons ne prennent pas le focus (la sélection reste).
11. **Collage** : mise en forme gardée seulement pour un texte copié dans l'app ; adresses reconnues : `http(s)://`, `www.`,
    `mailto:` (Android reconnaît aussi un nom de domaine seul, `example.com`). Où : `RichText.findWebUrls`.
12. **« Supprimer le lien » n'enlève que le lien** (Android enlève aussi le gras, l'italique… de son texte).
13. **Clic sur une pastille d'étiquette : menu « Retirer »** (Android : petit bouton sous la pastille ; appui long : renommer,
    non repris, le renommage est dans « Modifier les libellés »).
14. **Titre** en graisse du jeton du design commun `title` (650) alors que le téléphone l'affiche en graisse normale (même question que
    le choix 9 de la 09) ; tailles d'Android : titre 20sp, texte 16sp ; pastilles en `subtext`.
15. **Dates du menu** : « Modifié à 14:32 » pour aujourd'hui (Android : « Modifié il y a 5 min », formule relative que le JDK
    n'a pas) ; trois chaînes PC ajoutées aux chaînes de Notes Android (`desktop_modified_at`, `desktop_with_shortcut`,
    `desktop_key_shift`, anglais et français).
16. **Pastille de couleur par défaut** avec l'icône « sans couleur » (comme Android), aussi dans le dialogue des couleurs de la
    sélection (09).
17. **Option `--open-note <identité>`** (et `-Pcapture.note`) pour ouvrir une note au lancement (essais, captures).
18. Composants du design du PC étendus (sans toucher Commons) : `ArdoiseIconButton(disabledTint)`, menus avec en-tête (dates),
    `ArdoiseDialog` avec bouton neutre (« Effacer » du lien).
19. À la fermeture de la fenêtre, l'app attend le dernier enregistrement 5 s au plus (`Main.kt`).
