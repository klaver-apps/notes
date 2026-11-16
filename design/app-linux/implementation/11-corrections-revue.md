# 11 Corrections de la revue

> Sous-étape de [implementation](../implementation.md). Modèle : `sonnet` / `high`. Dépend de : 10. Statut : tableau de la spec.
> Ajoutée par l'orchestrateur le 16/11/2026, après la revue du rapport `10-rapport-revue.md` avec l'utilisateur.

## Objectif

Appliquer les corrections et changements de choix décidés par l'utilisateur après la revue finale, et rien d'autre.

## À lire avant de commencer

1. `design/app-linux/implementation/10-rapport-revue.md` (anomalies avec fichier:ligne et correctif proposé, avis sur les choix).
2. Les « Notes du sous-agent » de 03 (onglets, choix 7 : note archivée ou mise à la corbeille), 01 et 06 (titre du document,
   choix 01-3 et 06-15), 07 (Ctrl+W, fenêtre étroite), 09b (anneau de focus `FocusRingNode`, `ardoiseFocusRing`, `AudioRow`).
3. `docs/agent/desktop-editeur.md`, `docs/agent/desktop-ecran-principal.md`, `docs/agent/desktop-regles.md`.

## Tâches (à faire)

1. **`android/translations.xlsx`** : le committer tel que le build le régénère (seule différence attendue : les chaînes `desktop_*`
   du chantier ; le vérifier avant), dans un commit à part.
2. **Ctrl+W en fenêtre étroite** (`App.kt` vers la ligne 578, remarque du rapport) : quand la liste est devant l'éditeur, Ctrl+W ne
   doit pas fermer un onglet invisible. Comportement voulu par défaut : sans effet tant que l'éditeur n'est pas affiché (le noter dans
   les choix). Correction de bug : **test qui échoue d'abord**, puis correction.
3. **Anneau de focus de la rangée d'un enregistrement audio** (`EditorAttachments.kt` vers la ligne 505) : utiliser l'anneau Ardoise
   (`ardoiseFocusRing`, visible seulement au clavier, comme les autres éléments depuis 09b). Test qui échoue d'abord.
4. **Onglet d'une note mise à la corbeille par l'utilisateur sur le PC** (changement du choix 03-7, décision de l'utilisateur) : quand
   l'utilisateur met lui-même une note à la corbeille sur le PC (sélection de la colonne, et aussi depuis le menu ⋮ de l'éditeur si ce
   n'est pas déjà le cas), son onglet se ferme (après enregistrement). Quand c'est la synchro (le téléphone) qui la met à la corbeille,
   l'onglet reste ouvert en lecture seule, comme aujourd'hui. Archiver : ne pas changer. Test de chaque cas (fermé par l'utilisateur,
   gardé par la synchro).
5. **Titre du document à 30 sp comme la maquette** (changement des choix 01-3 et 06-15) : ajouter le style manquant dans Ardoise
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

- Mettre à jour : sa ligne du tableau de la spec (`design/app-linux/implementation.md` : statut, commentaire bref), les sections
  ci-dessous.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape
