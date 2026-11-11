# 13 Notes masquées et verrouillage desktop

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md). Modèle : `opus` / `high`. Dépend de : 06, 09. Statut : tableau de la spec.

## Objectif

L'app PC a les notes masquées comme Android : elles n'apparaissent nulle part (listes, recherche, étiquettes, rappels, notifications) hors
de leur section, qui s'ouvre avec le **mot de passe de la session Linux** (décision de l'utilisateur). Le verrouillage de l'app suit la même
logique qu'Android (option des réglages, verrouillage après inactivité ou mise en arrière-plan).

## À lire avant de commencer

1. `CLAUDE.md` (section Desktop), `AGENTS.md`
2. La spec : « Décisions prises », « Règles communes » (règle 1 : rien sur la configuration système)
3. Ce fichier, puis les notes du sous-agent de la [06](06-desktop-base-donnees.md) (chiffrement, accès aux notes masquées) et de la
   [09](09-desktop-ecran-principal.md) (emplacement prévu dans la navigation)
4. Android, sous `android/src/main/java/com/klaver/notes/` : `data/model/BaseNote.kt` (commentaire de `hidden`), `presentation/activity/LockedActivity.kt`, `utils/security/`, les
   requêtes qui filtrent `hidden` dans `data/dao/BaseNoteDao.kt`

## Contexte utile

- Déverrouillage par le mot de passe de session : par polkit ou PAM (KDE Plasma 6). L'app ne stocke jamais le mot de passe et ne
  l'affiche pas. Ne pas installer de règle polkit système (règle 1) : si une action polkit propre à l'app est nécessaire, la préparer et la
  donner à l'utilisateur comme action.
- Tests : jamais avec le vrai mot de passe de l'utilisateur ; un authentificateur simulé pour les tests automatiques.
- Les réglages (14) tournent en parallèle : les options de verrouillage s'ajoutent par le point d'extension de l'écran de réglages (voir
  les notes de la 14) ou, s'il n'existe pas encore, dans un fichier à part que la 14 branchera.

## Tâches

1. Section des notes masquées et son déverrouillage par le mot de passe de session.
2. Masquer et démasquer une note depuis l'éditeur et les actions groupées.
3. Vérifier que les notes masquées n'apparaissent nulle part ailleurs.
4. Verrouillage de l'app (option, délai, reverrouillage).
5. Tests (authentificateur simulé) et images de référence.

## Hors périmètre

Chiffrement de la base (06), synchro des notes masquées (07).

## Conditions de succès

- Tests de `:desktop` verts ; `ktfmtCheck` vert.
- Tests prouvant qu'aucune liste, recherche ou étiquette ne montre une note masquée tant que la section n'est pas déverrouillée.

## Actions de l'utilisateur

En fin d'étape, préparer une liste numérotée : ouvrir les notes masquées avec le vrai mot de passe, se tromper de mot de passe, constater
le reverrouillage ; et, si besoin, les commandes d'installation d'une action polkit à lancer par l'utilisateur.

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
