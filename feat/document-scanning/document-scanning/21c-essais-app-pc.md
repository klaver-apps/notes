# 21c Essais de l'app PC par les agents

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-12-03 à la demande de l'utilisateur
> (« je te laisse le PC pour la nuit, fais les tests de l'app PC »). Modèles : boucle `sonnet` / `high` (essai) puis `opus` / `high`
> (correction), comme 21b. Dépend de : 21b. Statut : tableau de la spec.

## Objectif

Les points **PC** de la liste finale de 21 (points 62 à 96, puis la partie PC des points 97 à 107) sont vérifiés par des agents, sur des
dossiers d'essai neufs, au lieu de l'utilisateur. Les défauts trouvés sont corrigés. Il ne reste à l'utilisateur que ce qu'un agent ne
peut pas faire sur le PC (voir « Contexte utile ») et son jugement sur le design.

## Boucle

Même boucle que 21b : un **tour d'essai** (`sonnet` / `high`, agent neuf à chaque tour) note les anomalies dans « Anomalies » ci-dessous
et revérifie les `corrigée` ; un **tour de correction** (`opus` / `high`, agent neuf) corrige chacune avec un test qui échoue d'abord,
ou la classe `pas un défaut` ou `question`. On s'arrête quand un tour d'essai ne trouve plus rien ; l'orchestrateur prévient
l'utilisateur après 4 tours d'essai sans convergence. Les statuts et la forme des anomalies sont ceux de 21b (numéros `P1`, `P2`…).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`, `docs/agent/desktop-commandes.md`, `docs/agent/desktop-regles.md`, et les pages `docs/agent/desktop-*`
   des écrans touchés.
2. La spec : « Suivi des sous-étapes », notes d'orchestration, « Points relevés en route », « Reprise de l'orchestration ».
3. Ce fichier, puis `21-essais-bout-en-bout.md`, section « Liste de vérifications finale (pour l'utilisateur) » : blocs **PC** (62 à
   96) et « Les deux appareils » (97 à 107).
4. `feat/document-scanning/design/design.md` et `maquette.html` (écrans P1 à P7).
5. `docs/agent/documents-scan.md` : sections 17, 18, 19 (commandes `--control` des documents : `document pdf`, `document export`,
   `document rework`, `data search`…).

## Contexte utile

- **Ce que l'agent peut faire** : lancer l'app PC sur un dossier d'essai **neuf** marqué `--trial` (`--data-dir /tmp/notes-essai-21c-…
  --trial --sample-data`), en `--headless` avec `--control`, et voir l'écran par `:desktop:captureWindow` / `--capture` (images dans le
  scratchpad, lues avec l'outil de lecture d'images) ; tests Compose hors écran et Roborazzi ; vérifier les PDF par `pdfinfo` /
  `pdftotext` / `mutool`. Refermer chaque app lancée, effacer chaque dossier d'essai.
- **Interdit par `CLAUDE.md`, même la nuit** : outils de capture du système, vrais dialogues de fichiers, ouvrir une autre application
  (`xdg-open`), presse-papiers et navigateur de la session, bus D-Bus de la session, vraies notifications, micro, haut-parleurs, le vrai
  dossier de données, un autre port que 47231, `--key-store wallet`. Ces points-là (glisser-déposer depuis le gestionnaire de fichiers,
  « Ouvrir avec l'app par défaut » réel, sélecteur de fichiers réel, rendu à l'œil sur l'écran de l'utilisateur) se marquent `[u]`
  (pour l'utilisateur) après avoir vérifié ce qui peut l'être par le modèle, `--control` ou les faux des tests.
- **Points 97 à 107 (les deux appareils)** : ils demandent le Pixel 7. Un seul agent à la fois dessus ; ne les fais que si
  l'orchestrateur te dit dans ton prompt que le téléphone est libre. Sinon, marque-les `[p]` (attendent le Pixel 7).
- **D'autres agents tournent en parallèle** (corrections Android, comparaison à la maquette) : **jamais `./gradlew --stop`** ; si
  Gradle attend un verrou, patiente ; si la mémoire manque, découpe les commandes.
- `:desktop:checkArdoiseSources` est rouge à cause de commits de Commons d'une autre session (séparateurs Ardoise) : pas une anomalie de
  21c, ne le corrige pas.

## Tâches

### Tour d'essai (`sonnet` / `high`)

1. Revérifier d'abord chaque anomalie `corrigée` : `vérifiée` ou de nouveau `ouverte`.
2. Parcourir les points PC non cochés, dans l'ordre. Pour chacun : faire l'action (modèle, `--control`, capture de la fenêtre), comparer
   au résultat attendu et à la maquette. Cocher dans « Points vérifiés » : `[x]`, `[~]` (en partie, dire quoi), `[u]` (pour
   l'utilisateur), `[p]` (attend le Pixel 7).
3. Chaque écart : une anomalie (point, étapes exactes, attendu, observé, captures du scratchpad, gravité).
4. « Tours » rempli ; commit de ce seul fichier ; rapport en trois points.

### Tour de correction (`opus` / `high`)

Comme 21b : test rouge d'abord, correction, vert ; `ktfmtFormat` avant chaque commit, commits en nommant les chemins ; `:desktop:test
:desktop:verifyRoborazziJvm :desktop:check` (hors `checkArdoiseSources`) verts, `:shared:allTests` si le code commun change, Android si
une règle commune change ; vérification par `--control` / capture de la fenêtre ; anomalies à `corrigée (commit)` ; documentation à
jour ; « Tours » rempli.

## Conditions de succès

- Chaque point PC est `[x]`, `[~]`, `[u]` ou `[p]`, et le dernier tour d'essai ne trouve plus d'anomalie `ouverte`.
- Tests du PC verts après chaque tour de correction.
- « Ce qui reste à l'utilisateur » (en fin de fichier) liste les `[u]`, les `[~]` et le jugement du design, prêt pour `tests-manuels.md`.

## Points vérifiés

<!-- « [x] 64 : … », « [~] 70 : … », « [u] 72 : … », « [p] 99 : … » -->

## Anomalies

<!-- « P1 · point 66 · importante · ouverte : titre », puis les détails -->

## Tours

## Notes du sous-agent

## Questions pour l'utilisateur

## Choix à vérifier avec l'utilisateur en fin d'étape

## Ce qui reste à l'utilisateur
