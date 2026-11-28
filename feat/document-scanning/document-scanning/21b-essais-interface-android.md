# 21b Essais de l'interface Android par les agents

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-11-28 à la demande de l'utilisateur.
> Modèles : boucle `sonnet` / `high` (essai) puis `opus` / `high` (correction). Dépend de : 21 (deuxième passage). Statut : tableau de la
> spec.

## Objectif

Les points **téléphone** de la liste finale de 21 sont vérifiés par des agents, sur le Pixel 7 de test, avec des captures d'écran et
`uiautomator`, au lieu de l'utilisateur. Les défauts trouvés sont corrigés. Il ne reste à l'utilisateur que ce qu'un agent ne peut pas
faire (scan d'un vrai papier, tout ce qui demande la caméra) et son jugement sur le design. Le PC est hors de cette sous-étape (on verra
ensuite, décision de l'utilisateur).

## Boucle (décision de l'utilisateur)

« Une boucle de sonnet high qui teste et opus high qui corrige ; tant qu'il y a des bugs, on continue la boucle de ce qui peut être fait
par les agents ; je me chargerai des derniers tests qui demandent la caméra. Pour l'instant on fait que téléphone. »

1. **Tour d'essai** (`sonnet` / `high`, agent neuf à chaque tour) : parcourt les points, note chaque anomalie dans « Anomalies »
   ci-dessous, revérifie les anomalies marquées `corrigée`, coche les points vérifiés. Il ne touche pas au code.
2. **Tour de correction** (`opus` / `high`, agent neuf à chaque tour) : prend les anomalies `ouverte`, corrige chacune avec un test qui
   échoue d'abord (règle de `CLAUDE.md`), ou la classe `pas un défaut` (avec la raison : conforme au design, à une décision, ou au
   comportement d'Android) ou `question` (un choix de design ou de produit que seul l'utilisateur peut trancher).
3. On recommence tant qu'un tour d'essai trouve une anomalie `ouverte` ou qu'une `corrigée` ne passe pas. La boucle s'arrête quand un
   tour d'essai ne trouve plus rien. L'orchestrateur prévient l'utilisateur après **4 tours d'essai** si la boucle n'a pas convergé, et
   pose les `question` à la fin (ou tout de suite si elles bloquent).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : « Suivi des sous-étapes », notes d'orchestration, « Points relevés
   en route », « Reprise de l'orchestration ».
3. Ce fichier en entier, puis [`21-essais-bout-en-bout.md`](21-essais-bout-en-bout.md), section « Liste de vérifications finale (pour
   l'utilisateur) » : blocs **Téléphone** (points 1 à 61) et « Avant de commencer ».
4. `feat/document-scanning/design/design.md` et `maquette.html` (écrans M1 à M11) : le résultat attendu à l'écran.
5. `docs/agent/documents-scan.md` (récepteur de debug `SyncDebugReceiver` : `document`, `paper=true`, `share`, `export`, `open`,
   `ocr-*`, `paper-text`), `docs/agent/android-tests-instrumentes.md`.
6. Pour le tour de correction : le fichier de la sous-étape qui a fait l'écran en cause (09 à 16) et ses « Notes du sous-agent ».

## Contexte utile

- **Pixel 7 de test** (`ANDROID_SERIAL=$PIXEL7_SERIAL`, toujours `adb -s`, vérifier `adb devices -l`, **jamais le Pixel 9a**) :
  l'utilisateur donne tous les droits aux agents dessus, captures (`adb exec-out screencap -p`), `uiautomator dump`, `input`
  (tap, swipe, draganddrop, keyevent, text), réglages rapides, notifications. Les captures vont dans le scratchpad de l'agent, jamais
  dans le dépôt ; l'agent les lit avec son outil de lecture d'images. Le code de l'écran du téléphone est donné dans le prompt (ne pas
  l'écrire dans le dépôt).
- **Hors de cette sous-étape** : les points qui demandent la caméra (scan, capture, « Scanner encore », test
  `DocumentScanInstrumentedTest#theCameraOfADocument`) et le scan d'un vrai papier : laissés à l'utilisateur ; le PC (points 62 à
  96) ; la partie PC des points 97 à 107.
- Pages d'essai sans caméra : récepteur de debug (`paper=true`), photos de référence de `:scan-core`, fichiers de
  `Download/essai-notes-21/` et `essai-notes-13/`.
- Les sélecteurs du système (photos, documents, SAF, « Ouvrir avec ») se pilotent avec `uiautomator` ; pour « Ouvrir avec », un lecteur
  PDF doit être installé (dire lequel est là ; ne rien installer depuis un store sans le noter).
- Langue du téléphone : `en-FR`, donc les textes sont en anglais ; vérifier aussi quelques écrans en français si la liste le demande
  (`cmd locale` ou réglage de langue de l'app).
- Réseau instable : voir la consigne de la spec (le téléchargement d'une langue peut traîner).
- **Jamais** `am instrument` sur une classe `UiTestBase` (elle abîme les vraies données de l'app, vu en 21) ; jamais `pm clear` sans le
  noter (les données d'essai de 21 sont sur le téléphone : les sauver avant, comme 21 l'a fait).

## Tâches

### Tour d'essai (`sonnet` / `high`)

1. Installer la dernière version debug (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`) si le code a changé depuis le dernier
   tour (comparer avec le commit noté dans « Tours »).
2. Revérifier d'abord chaque anomalie `corrigée` : `vérifiée` si elle passe, sinon `ouverte` de nouveau avec ce qui a été vu.
3. Parcourir les points téléphone non encore cochés (hors caméra), dans l'ordre de la liste. Pour chacun : faire le geste, capturer,
   comparer au résultat attendu et à la maquette. Cocher `[x]` dans « Points vérifiés » ci-dessous (pas dans la liste de 21) ;
   `[~]` si le point n'est faisable qu'en partie (dire quoi) ; `[c]` si c'est un point caméra laissé à l'utilisateur.
4. Pour chaque écart : une anomalie, avec le point, les étapes pour reproduire (commandes `adb` exactes), l'attendu, l'observé, le nom
   des captures dans le scratchpad, et une gravité (bloquante, importante, mineure). Un écart de design par rapport à la maquette
   compte ; un choix noté dans un « Choix à vérifier » d'une sous-étape n'est pas une anomalie, sauf s'il casse un point de la liste.
5. Noter le tour dans « Tours » (date, commit testé, points faits, anomalies ouvertes). Committer ce fichier seul
   (`git commit -m … -- <ce fichier>`). Rapport en trois points : mission, anomalies ouvertes (nombre et titres), suite (correction ou
   fin de boucle).

### Tour de correction (`opus` / `high`)

1. Pour chaque anomalie `ouverte` : la reproduire, écrire un test qui échoue (JVM, Robolectric, Roborazzi ou instrumenté), corriger,
   constater le vert ; ou classer `pas un défaut` / `question` avec la raison.
2. Tests des modules touchés verts (`./gradlew --stop` avant une grosse suite si la mémoire manque), `ktfmtFormat` avant de committer,
   commits en nommant les chemins ; un changement de liste touche les deux côtés (règle de `CLAUDE.md`).
3. `installDebug` sur le Pixel 7, vérification rapide à l'écran de chaque correction, puis passer l'anomalie à `corrigée (commit)`.
4. Mettre à jour la documentation touchée (`docs/agent/documents-scan.md`…) dans le même commit. Noter le tour dans « Tours ».
   Rapport en trois points.

## Hors périmètre

- Le PC et la partie PC des points 97 à 107 (plus tard, à décider avec l'utilisateur).
- La caméra et le scan d'un vrai papier (l'utilisateur).
- Les « Choix à vérifier » des sous-étapes : ils vont à la revue finale (22), sauf s'ils cassent un point de la liste.

## Conditions de succès

- Chaque point téléphone hors caméra est `[x]` ou `[~]` (avec ce qui manque) dans « Points vérifiés ».
- Le dernier tour d'essai ne trouve aucune anomalie `ouverte` et toutes les `corrigée` sont `vérifiée`.
- Build et tests des modules touchés verts après chaque tour de correction.
- La liste de ce qui reste à l'utilisateur (caméra, design) est écrite en fin de fichier, prête à lui donner.

## Actions de l'utilisateur

Aucune pendant la boucle, sauf les `question` qui bloquent. À la fin : les points caméra et le scan réel, puis son avis sur le design.

## Fin de la sous-étape

- Statut à `done` dans le tableau de la spec quand la boucle a convergé (c'est l'orchestrateur qui le passe).
- Commit des tours (chacun fait le sien).

## Points vérifiés

<!-- rempli par les tours d'essai : un point par ligne, « [x] 12 : … », « [~] 30 : … (ce qui manque) », « [c] 20 : caméra » -->

## Anomalies

<!-- rempli par les tours : « A1 · point 14 · importante · ouverte : titre » puis les détails ; statuts : ouverte, corrigée (commit),
vérifiée, pas un défaut (raison), question -->

## Tours

<!-- « Tour d'essai 1, 2026-11-28, commit testé xxxx : points faits, anomalies ouvertes » ; « Tour de correction 1 : … » -->

## Notes du sous-agent

<!-- rempli par chaque tour : ce qui a été fait, fichiers, commandes, problèmes, écarts -->

## Questions pour l'utilisateur

<!-- rempli par les tours ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par les tours : choix mineurs tranchés seuls -->

## Ce qui reste à l'utilisateur

<!-- rempli à la fin de la boucle : points caméra, scan réel, jugement du design, points [~] -->
