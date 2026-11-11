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

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->
