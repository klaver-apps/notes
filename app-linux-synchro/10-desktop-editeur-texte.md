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
   [08](08-ardoise-compose.md)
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

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
