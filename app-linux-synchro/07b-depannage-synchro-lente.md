# 07b Dépannage : synchro lente ou figée

> Sous-étape de [app-linux-synchro](../app-linux-synchro.md), ajoutée par l'orchestrateur le 2026-11-12 (demande de l'utilisateur).
> Modèle : `fable` / `high`. Dépend de : 07. Statut : tableau de la spec.

## Objectif

Après la 07, l'utilisateur a voulu faire l'essai à la main (liste de la section « Action de l'utilisateur » du
[fichier 07](07-synchro-bidirectionnelle.md)) : la synchro est restée « en cours » plusieurs minutes, sans aboutir. La 07 avait déjà vu
un transfert de 60 Mo se figer par moments sur le Pixel 7 (cause non trouvée ; voir ses notes, « Point non résolu », et la piste
`kill -3`). Le réseau a changé depuis : le laptop et le Pixel 7 sont maintenant tous deux clients du **partage de connexion d'un autre
téléphone**, ce qui peut rendre les échanges entre eux lents, irréguliers, voire bloqués (relais par le téléphone qui partage, isolation
des clients, mise en veille du point d'accès).

Trouver la cause et dire clairement laquelle des deux est la bonne :

- **seulement le réseau** (partage de connexion) : le prouver par des mesures, rendre la synchro robuste à ce réseau si c'est simple
  (délais, reprise, message d'état clair plutôt qu'un « en cours » sans fin), et le dire : l'utilisateur refera les essais ce soir sur son
  vrai point d'accès Wi-Fi ;
- **un défaut du code** (transport, moteur, tâches de fond, gros fichiers) : le corriger, avec un test qui le reproduit.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`
2. La spec : sections « Synchro attendue », « Environnement de test », « Règles communes à tous les sous-agents », « Pare-feu (ufw) »
3. Ce fichier, puis en entier les « Notes du sous-agent » de [05](05-transport-appairage.md), [06](06-desktop-base-donnees.md) et
   [07](07-synchro-bidirectionnelle.md)
4. `scripts/sync-e2e.sh`

## Contexte utile

- Laptop : `198.51.100.10/24` sur `$WIFI_IFACE` (nouveau réseau, partage de connexion). Les règles ufw sont liées à `$WIFI_IFACE` et restent
  valables. Le Pixel 7 (`$PIXEL7_SERIAL`) est sur le même réseau et branché en USB.
- Le Pixel 7 porte encore les notes de test de la 07, dont **quatre images de 60 Mo** : elles peuvent expliquer à elles seules une
  synchro interminable sur un réseau lent (premier appairage = tout envoyer).
- L'utilisateur a peut-être laissé tourner l'app PC de son essai (lancée depuis le worktree `~/projects/android-apps/Notes-essai`,
  données dans `/tmp/notes-essai`) : si le port 47231 est occupé, ne pas tuer ce processus ; le noter et attendre, ou travailler sur un
  autre dossier de données une fois le port libre. Ne pas modifier `Notes-essai`.

## Tâches

1. Mesurer le réseau entre le laptop et le Pixel 7 : latence et pertes (`ping` dans les deux sens), débit dans les deux sens (`nc` ou
   équivalent, comme la 07), stabilité sur quelques minutes. Comparer au débit que la synchro obtient.
2. Reproduire le blocage avec l'app : journaux des deux côtés (logcat filtré sur le paquet, journal de l'app PC), état des tâches
   WorkManager, vidage des fils (`kill -3` côté PC, `adb shell am dumpheap`/`debug` ou `kill -3` côté Android) pendant le blocage.
3. Séparer les causes : même essai sans les images de 60 Mo (notes légères), puis avec un gros fichier ; voir si le blocage suit le
   réseau ou le code.
4. Corriger ce qui relève du code (le plus simple qui règle la cause), avec un test qui le reproduit ; rendre l'état affiché honnête
   (« lent », « en attente », progression) si la synchro dure.
5. Vérifier : suite complète verte, et `scripts/sync-e2e.sh` (au moins les scénarios touchés). Si le réseau est seul en cause, dire
   précisément ce qui ne peut être vérifié qu'avec le vrai point d'accès.
6. Mettre à jour la liste de vérifications pour l'utilisateur du fichier 07 si elle change (adresses, délais, précautions).

## Hors périmètre

Toute nouvelle fonctionnalité ; l'éditeur du PC (la 10 travaille en parallèle sur `desktop/.../editor` et l'écran principal) ; la
configuration réseau ou pare-feu du laptop.

## Conditions de succès

- Cause établie et prouvée par des mesures ou un test (réseau, code, ou les deux).
- Si défaut du code : corrigé, test qui échouait avant et passe après, suite complète verte.
- Notes claires sur ce qui reste à vérifier sur le vrai point d'accès.

## Actions de l'utilisateur

Aucune pendant la sous-étape. En fin d'étape, si utile, une liste numérotée courte pour l'essai de ce soir sur le vrai point d'accès.

## Fin de la sous-étape

- Travail dans le **worktree `~/projects/android-apps/Notes-07b`** (branche `sous-etape-07b`) : la 10 travaille en même temps
  dans le dépôt principal. Committer sur la branche seulement, ne rien fusionner dans `main` (l'orchestrateur s'en charge).
- **Ne pas modifier `app-linux-synchro.md`** (l'orchestrateur tient le tableau) ; tout écrire ici, et un outil installé est à signaler
  dans le rapport.
- Gradle dans un worktree : ajouter `-x installLocalGitHooks`.
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt, lignes d'attribution
  demandées par l'environnement. Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, cause trouvée, vérifications et résultats) ;
  2. documentation faite ; 3. on peut passer à la suite (oui / non, et pourquoi).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent -->
