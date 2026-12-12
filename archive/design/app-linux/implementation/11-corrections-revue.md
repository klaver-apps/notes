# 11 Corrections de la revue

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 10. Statut : tableau de la spec.
> Ajoutée par l'orchestrateur le 16/11/2026, après la revue du rapport `10-rapport-revue.md` avec l'utilisateur.

## Objectif

Appliquer les corrections et changements de choix décidés par l'utilisateur après la revue finale, et rien d'autre.

## À lire avant de commencer

1. `archive/design/app-linux/implementation/10-rapport-revue.md` (anomalies avec fichier:ligne et correctif proposé, avis sur les choix).
2. Les « Notes du sous-agent » de 03 (onglets, choix 7 : note archivée ou mise à la corbeille), 01 et 06 (titre du document,
   choix 01-3 et 06-15), 07 (Ctrl+W, fenêtre étroite), 09b (anneau de focus `FocusRingNode`, `ardoiseFocusRing`, `AudioRow`).
3. `docs/agent/desktop-editeur.md`, `docs/agent/desktop-ecran-principal.md`, `docs/agent/desktop-regles.md`.

## Tâches (à faire)

1. **`android/translations.xlsx`** : le committer tel que le build le régénère (seule différence attendue : les chaînes `desktop_*`
   du chantier ; le vérifier avant), dans un commit à part.
2. **Ctrl+W en fenêtre étroite** (`App.kt` vers la ligne 578, remarque du rapport) : quand la liste est devant l'éditeur, Ctrl+W ne
   doit pas fermer un onglet invisible. Comportement voulu par défaut : sans effet tant que l'éditeur n'est pas affiché (le noter dans
   les choix). Correction de bug : **test qui échoue d'abord**, puis correction.
3. **Anneau de focus de la rangée d'un enregistrement audio** (`EditorAttachments.kt` vers la ligne 505) : utiliser l'anneau de focus commun
   (`ardoiseFocusRing`, visible seulement au clavier, comme les autres éléments depuis 09b). Test qui échoue d'abord.
4. **Onglet d'une note mise à la corbeille par l'utilisateur sur le PC** (changement du choix 03-7, décision de l'utilisateur) : quand
   l'utilisateur met lui-même une note à la corbeille sur le PC (sélection de la colonne, et aussi depuis le menu ⋮ de l'éditeur si ce
   n'est pas déjà le cas), son onglet se ferme (après enregistrement). Quand c'est la synchro (le téléphone) qui la met à la corbeille,
   l'onglet reste ouvert en lecture seule, comme aujourd'hui. Archiver : ne pas changer. Test de chaque cas (fermé par l'utilisateur,
   gardé par la synchro).
5. **Titre du document à 30 sp comme la maquette** (changement des choix 01-3 et 06-15) : ajouter le style manquant dans le design commun
   (Commons, `../commons`, branche `klaver`, commit à part, ressource ou jeton générés comme en 01, jamais une valeur recopiée dans
   `desktop/`), puis l'utiliser pour le titre du document de l'éditeur (note et liste). Vérifier que le titre long passe à la ligne
   proprement dans un panneau étroit. Images Roborazzi refaites et regardées (clair et sombre).
6. Documentation : pages `docs/agent/` touchées, notes des sous-étapes dont un choix change (03, 01/06 : une ligne « changé en 11 »),
   site si un comportement visible y est décrit.

## Hors périmètre (décidé avec l'utilisateur : ne pas corriger)

- `main/Thumbnails.kt` (miniature gardée après `forget`) : non retenu pour l'instant.
- La fragilité du test `MainScreenScreenshotTest > selectionLight`.
- La barre d'outils étroite (un bouton à moitié caché à 420 dp) : on la laisse défiler.
- Toute autre remarque du rapport.

## Conditions de succès

- `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck assembleDebug` verts (avec
  `export JAVA_HOME=~/android-studio/jbr`), `checkArdoiseSources` compris.
- Pour 2 et 3 : test rouge avant, vert après (noté dans les notes et le message de commit).
- `git status` propre à la fin (`translations.xlsx` committé).

## Actions de l'utilisateur

Aucune pendant la sous-étape. Préparer dans les notes une courte liste numérotée de vérifications sur son bureau (titre à 30 sp,
corbeille depuis la colonne, Ctrl+W en fenêtre étroite, anneau au clavier sur un enregistrement, voile de focus après un clic de 09b).

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (`archive/design/app-linux/implementation.md` : statut, commentaire bref), les sections
  ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

Commits (Notes, branche `archive/design/app-linux-maquette`) : `6615bf00` (translations.xlsx) puis le commit « fix: Ctrl+W sans effet… (sous-étape 11) » (corrections, tests, images, documentation ; ce
fichier y est inclus) ; Commons : `362f3acad` (style `DocumentTitle`, branche `klaver`, non poussé).

1. **`translations.xlsx`** : seule différence avec `HEAD`, vérifiée en comparant les chaînes partagées des deux classeurs : 20 entrées
   ajoutées (les `desktop_*` du chantier, en et fr), aucune retirée ni changée. Committé tel quel, commit à part (`6615bf00`).
2. **Ctrl+W en fenêtre étroite** : `App.kt` garde un `editorShown` (écrit à côté de `listShown`, valeur de `withEditor`), et Ctrl+W
   n'agit que s'il est vrai. Test `MainFrameTest.ctrlWLeavesTheTabAloneWhileTheListIsInFrontOfTheEditor` : **rouge avant** (`expected:<[…01]>
   but was:<[]>` : l'onglet caché était fermé), **vert après** ; il vérifie aussi que Ctrl+W ferme de nouveau l'onglet une fois l'éditeur
   remis devant. Ctrl+Tab / Ctrl+Pg ne sont pas touchés (ils remettent l'éditeur devant, `showTab`).
3. **Anneau de la rangée audio** : `AudioRow` prend `ardoiseFocusRing(colors, shape)` placé avant le `clip` (sinon l'anneau serait coupé).
   Test `EditorAttachmentsScreenTest.theRowOfARecordingHasTheFocusRingOnlyWithTheKeyboard` (Tab pour passer en mode clavier, focus sur la
   rangée, `FocusRingShownKey` vrai) : **rouge avant** (`expected:<true> but was:<null>` : la rangée n'avait pas le modificateur), **vert
   après**. Le cas « jamais après un clic » est celui, générique, de `ArdoiseFocusRingTest`.
4. **Corbeille par l'utilisateur** : `MainModel.move` (sélection de la colonne : « Supprimer » puis confirmation) enregistre l'onglet des
   notes concernées (`state.save()`), écrit la corbeille, puis ferme l'onglet (`editors.close`) seulement pour `NoteFolder.DELETED`.
   Le menu ⋮ de l'éditeur fermait déjà l'onglet (`onMove` → `leave()`), pour tout déplacement, archives comprises : rien à changer, test
   d'écran ajouté (`ButtonsAndShortcutsTest.deleteInTheMenuOfTheEditorClosesItsTab`, vert d'emblée). Tests du modèle
   (`EditorTabsTest`) : `aNoteMovedToTheBinByTheUserClosesItsTabSaved` (**rouge avant** : `Never happened`, l'onglet restait ; vert après,
   le texte tapé avant la corbeille est en base) et `aNoteMovedToTheBinByTheSynchronisationKeepsItsTabAndAnArchiveToo` (le cas « gardé par
   la synchro » et l'archive depuis la sélection : onglets gardés, vert avant et après, c'est ce que la correction ne doit pas changer).
   « Annuler » du snackbar remet la note dans ses notes mais ne rouvre pas l'onglet.
5. **Titre à 30 sp** : Commons, `ardoise_type.xml` : `ardoise_text_document_title` 30sp, `ardoise_line_document_title` 36sp et le style
   `TextAppearance.Ardoise.DocumentTitle` (graisse 700, -0,015 em, valeurs de la maquette) ; le générateur le reprend sans changement
   (`ArdoiseTextStyles.documentTitle`, `ArdoiseDimens.textDocumentTitle` / `lineDocumentTitle`). `TitleField` l'utilise ; `titleStyle()` et
   `TITLE_SCALE` sont supprimés (le titre ne suit plus la taille du texte des cartes). Test
   `NoteEditorScreenTest.theTitleOfTheDocumentIs30spAndAVeryLongOneWraps` (note et liste, panneau de 420 dp : 30 / 36 sp, plusieurs lignes,
   pas de dépassement). Images : 32 refaites (toutes celles où un titre d'éditeur apparaît : `Editor_*`, `List_*`, `Attachments_*`,
   `Reminders_*` des éditeurs) et 2 nouvelles (`Editor_long_title_narrow_light` et `_dark`, titre long dans 420 dp), regardées : le titre
   passe à la ligne sur 4 lignes sans coupure, les étiquettes dessous ; `Editor_note_light`, `Editor_list_dark` regardées aussi.
6. **Documentation** : `docs/agent/desktop-editeur.md`, `desktop-ecran-principal.md`, `desktop-regles.md`, `desktop-pieces-jointes.md`,
   site (`using-the-app.mdx` : Ctrl+W en fenêtre étroite, onglet fermé à la corbeille), notes de 01, 03, 06 (« Changé en 11 ») et
   `correspondance-jetons.md`.
7. **Vérifications** (avec `export JAVA_HOME=~/android-studio/jbr`) : `./gradlew :desktop:test :desktop:verifyRoborazziJvm :desktop:check ktfmtCheck assembleDebug --continue` : BUILD SUCCESSFUL, 858 tests, 0 échec, `checkArdoiseSources` vert, images vérifiées contre celles enregistrées ; `selectionLight` (fragile) vert.

### À vérifier sur le bureau de l'utilisateur

1. **Titre à 30 sp** : ouvrir une note puis une liste : le titre est nettement plus grand qu'avant (30 sp, gras), comme la maquette ; en
   écrire un très long dans une fenêtre étroite : il passe à la ligne sans sortir du panneau.
2. **Corbeille depuis la colonne** : ouvrir deux notes, taper un mot dans la première, la sélectionner dans la colonne (clic droit) et
   « Supprimer » : son onglet se ferme, l'autre reste, la note est dans la corbeille avec le mot tapé. Depuis le menu ⋮ de l'éditeur, « Supprimer »
   ferme aussi l'onglet. Depuis le téléphone (mise à la corbeille puis synchro) : l'onglet reste, en lecture seule.
3. **Ctrl+W en fenêtre étroite** : rétrécir la fenêtre sous environ 720 dp, ouvrir une note, cliquer « Archivées » dans le menu (la liste passe devant) :
   Ctrl+W ne ferme rien ; rouvrir une note (l'éditeur revient) : Ctrl+W ferme son onglet.
4. **Anneau au clavier sur un enregistrement** : dans une note avec un enregistrement, Tab jusqu'à sa rangée : l'anneau de focus du design commun
   l'entoure (pas seulement un voile) ; un clic sur la rangée n'en montre pas.
5. **Voile de focus après un clic** (choix 09b-2) : cliquer un bouton (puis un élément de la colonne) : l'anneau ne s'affiche pas ; le léger
   voile du ripple peut rester, dire si cela gêne.

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Ctrl+W sans effet quand l'éditeur n'est pas à l'écran** (fenêtre étroite, liste devant), au lieu de remettre l'éditeur devant puis de
   fermer : le choix par défaut demandé par la sous-étape.
2. **Onglet fermé pour toute mise à la corbeille faite depuis le PC, « Annuler » compris** : « Annuler » du snackbar remet la note dans ses
   notes mais ne rouvre pas l'onglet (il faut la rouvrir).
3. **Le titre ne suit plus la taille du texte** : avant, il valait 1,25 fois le corps ; il est maintenant le style fixe de 30 sp (le corps
   de l'éditeur est lui aussi fixe, `body`, donc rien ne change pour l'utilisateur sinon la taille).
4. **Images Roborazzi** : toutes les images dont l'éditeur montre un titre ont changé (taille du titre) et ont été refaites ; deux images
   nouvelles de titre long, claire et sombre.
5. **Style `DocumentTitle` nommé d'après le rôle** (titre du document) plutôt que d'après la taille ; le commentaire en tête de
   `ardoise_type.xml` de Commons (« sept styles de texte ») était déjà en retard et n'est pas modifié.
