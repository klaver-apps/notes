# 21f Corrections après le test de 21e

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-12-08 après les tests manuels de 21e
> par l'utilisateur. Lot A (Android) et lot B (PC et corbeille) en parallèle, puis lot C (progression de la synchro, deux apps).
> Modèle : `opus` / `high`. Statut : tableau de la spec.

## Objectif

Chaque point est un retour de l'utilisateur (mot pour mot entre guillemets), à faire tel quel. Bug : test qui échoue d'abord (règle de
`CLAUDE.md`). Affichage : images Roborazzi. Chaque lot ajoute ses points à la section « 21f » de `../tests-manuels.md`, au minimum de
texte (titre en gras, action, « → » résultat attendu, une ligne).

## À lire avant de commencer

`CLAUDE.md`, `AGENTS.md`, la spec (« Suivi des sous-étapes », « Règles apprises en route » de la dernière « Reprise de
l'orchestration »), ce fichier, [21e](21e-corrections-choix.md) (notes des lots A, B, C), `docs/agent/documents-scan.md` et les pages de
`docs/agent/` du sujet touché.

## Lot A · Android (`opus` / `high`)

- **A1 · titre d'une liste dans la barre du haut** : « le titre passe dans le header de la note quand plus visible mais il ne le fait
  pas tout de suite, il attend que la barre de progression de la liste ne soit plus visible alors que dans une note dès qu'il est
  caché il apparaît en haut, fix ça » → dans l'éditeur des listes, le titre apparaît dans la barre du haut dès que le titre de la page
  sort de l'écran, comme dans une note (et dans un document). Règle des listes de `CLAUDE.md` : regarder si le PC a l'équivalent.
- **A2 · page en grand après la photo** (A4 de 21e) : « passer à 1.5 s et mettre une animation + assombrir la caméra pour faire
  ressortir le scan » → 1,5 s, une animation d'entrée (et la sortie vers la bande déjà là), aperçu de la caméra assombri pendant
  l'affichage ; le déclencheur reste utilisable.
- **A3 · ordre des réglages** : « dans les settings mettre la section sync avant backups » → section Synchronisation avant Sauvegardes
  dans les réglages d'Android (le lot B aligne le PC si ses réglages ont les deux sections dans l'autre ordre).
- **A4 · page grise après une synchro** (C1 de 21e) : « on est obligé de quitter puis revenir dans le doc sur téléphone car sinon la
  page affiche juste du gris avec l'icône PDF » → une page changée par la synchro pendant que le document est ouvert (éditeur, page
  ouverte, revue) se redessine d'elle-même (cache des rendus `PdfPageCache` / vignettes à invalider quand le fichier change).
- **A5 · « Deleted » → « Bin »** : « sur PC la corbeille est "Bin" mais sur téléphone "Deleted" ; corrige l'UI et les messages pour
  remplacer delete par bin » → sur Android, tout ce qui parle de la corbeille dit « Bin » comme le PC (écran, menu, « Move to bin »,
  messages, confirmations, widgets, site) en anglais, et l'équivalent français (« Corbeille ») ; une suppression **définitive** garde
  « Delete » / « Supprimer ». Ne pas toucher aux clés de préférences ni au format.

## Lot B · PC et corbeille (`opus` / `high`)

- **B1 · ouvrir après l'export** (C3 de 21e) : « dans la popup qui s'affiche une fois exporté, ajouter un bouton/lien pour ouvrir dans
  l'app par défaut » → le message de fin d'export du PC (PDF, JPEG, et exports à côté des notes si même message) a « Ouvrir » qui
  ouvre le fichier exporté avec l'app par défaut (`PrivateTemp` ou chemin exporté, comme « Ouvrir avec l'app par défaut »).
- **B2 · ordre des réglages et « Bin » sur le PC** : aligner l'ordre des sections du PC sur A3 si besoin ; vérifier que le PC dit
  partout « Bin » / « Corbeille » (A5).
- **B3 · document modifié pas sorti de la corbeille** (C2 de 21e, **bug**) : « la liste ou document dans la corbeille avec nom modifié
  n'est pas restauré ni même quand on écrit dedans » → refaire le cas réel : téléphone et PC appairés, une liste et un document mis à
  la corbeille sur un appareil (Wi-Fi coupé ou pas), titre changé puis texte écrit sur l'autre ; à la synchro, ils doivent sortir de la
  corbeille des deux côtés. Les tests de C2 (21e) passaient : trouver ce qui diffère du vrai cas (qui met à la corbeille, sens de la
  synchro, liste vs note, l'éditeur du PC sur une note à la corbeille, date de mise à la corbeille, `NoteMerger.rewritten`…), test
  rouge qui reproduit, correction des deux côtés (`:shared` si commun). Essai réel avec le Pixel 7 (`sync-e2e.sh` si un scénario
  convient, sinon à la main par `--control` et le récepteur de debug).

## Lot C · progression de la synchro (`opus` / `high`, après A et B)

- **C1** : « la sync ne donne pas assez d'infos, j'ai juste "Synchronising... File: 0%", ça serait bien d'avoir une barre de
  progression globale sur les 2 appareils » → pendant une synchro, les deux apps montrent une barre de progression **globale**
  (notes et fichiers à échanger, octets si connus) avec un texte du type « 12 sur 48 · 3,2 Mo sur 40 Mo », là où l'état de la synchro
  s'affiche (écran « Devices », menu du PC, ligne de l'appareil) ; plus de « File: 0% » seul. Si le protocole ne donne pas le total,
  l'ajouter de façon compatible (règles de version de `docs/agent/synchronisation.md`), test des deux côtés.

## Hors périmètre

21e.C1 et 21e.C4 : on garde l'app d'aujourd'hui (réponses de l'utilisateur, 2026-12-08). Le reste de 21e est validé.

## Conditions de succès

Chaque point fait ; tests rouges puis verts ; `ktfmtCheck` ; tests ciblés verts ; images regardées ; doc et site à jour ; points de
test ajoutés. « Tout vérifier » est relancé par l'orchestrateur à la fin, groupe par groupe (mémoire juste).

## Fin de la sous-étape

`done` quand les trois lots sont faits et que l'utilisateur a refait ses points de test. Puis 22.

## Notes du sous-agent

## Questions pour l'utilisateur

## Choix à vérifier avec l'utilisateur en fin d'étape
