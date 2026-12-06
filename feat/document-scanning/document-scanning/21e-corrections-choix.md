# 21e Corrections des choix de l'utilisateur

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-12-06 après la validation des choix
> par l'utilisateur (page locale de validation : 17 questions Q1–Q17, 228 choix des sous-étapes, dont 12 « vraies questions » après
> tri). Lancement demandé par l'utilisateur : **2026-12-07 à 20 h 01**. Trois lots : A (Android), B (PC), puis C (commun : synchro,
> PDF, bandeau des deux apps). Modèle : `opus` / `high` pour chaque lot. Statut : tableau de la spec.

## Objectif

Appliquer les réponses de l'utilisateur : chaque point ci-dessous est une décision prise, à faire telle quelle (pas à rediscuter).
Pour chaque point qui corrige un comportement : test qui échoue d'abord (règle de `CLAUDE.md`), puis correction ; pour un changement
d'affichage : images Roborazzi. Les identifiants (`Q3`, `06.1`…) renvoient à `feat/document-scanning/choix-a-valider.md` et aux
sections « Choix à vérifier » des sous-étapes.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md`, la spec (`../document-scanning.md`, « Suivi des sous-étapes » et « Règles apprises en route » de la
   dernière « Reprise de l'orchestration »).
2. Ce fichier, puis pour chaque point de ton lot la ligne d'origine dans le fichier de sa sous-étape (« Choix à vérifier ») ou dans
   `feat/document-scanning/tests-manuels.md` (« Questions à trancher », Q1–Q17), et `../choix-a-valider.md`.
3. `docs/agent/documents-scan.md` et les pages de `docs/agent/` du sujet touché.

## Lot A · Android (`opus` / `high`)

- **A1 · Q3 (MA15)** : titre en **gras** dans l'éditeur des notes, des listes et des documents (Android) ; la puce « + Label » reste
  comme aujourd'hui. Le PC : seulement si son titre n'est pas déjà en gras (le dire).
- **A2 · Q7 (MA22)** : un **cadenas** (verrouiller tout de suite) dans la barre du haut de l'écran des notes masquées, comme la maquette
  M11.
- **A3 · Q8 (MA23)** : la pastille du nombre de pages des cartes d'Android passe **sombre, 64 %** (comme la maquette et le PC).
- **A4 · 10.2** : un **aperçu de la page traitée après la photo** (vignette agrandie brève, voir « Réponses de l'utilisateur »).
- **A5 · 10.3** : « Finish » **grisé tant qu'il n'y a pas de page** (la croix reste pour fermer).
- **A6 · 21b.5** : une note, une liste ou un document **vide** (ni titre ni contenu, ni page) laissé quand le système a tué l'app est
  **supprimé tout seul au démarrage suivant**, pour les trois types.

## Lot B · PC (`opus` / `high`)

- **B1 · 17.1** : sur l'écran **Notes**, glisser des images ou des PDF sur la colonne montre aussi la zone « Nouveau document », et le
  dépôt crée un document (sur une note ouverte, le dépôt en pièce jointe reste comme aujourd'hui).
- **B2 · 18.4** : dans un document, **Ctrl+E = chasse fixe**, comme dans les notes ; l'export en PDF passe à **Ctrl+Maj+E** (menus,
  bulles, aide des raccourcis, site).
- **B3 · 21c.1** : dans un éditeur étroit, « Ajouter des pages… » devient **l'icône seule** (avec sa bulle) quand la place manque.
- **B4 · 21c.8** : « Enregistrer l'image… » retire aussi les **métadonnées des WebP** (comme JPEG et PNG, demande P8).
- **B5 · Q14** : reporter les **séparateurs d'Ardoise** de Commons (`2be9c188d`, `c628f3c51`) sur les composants du PC, avec
  `ArdoiseButton.kt` et `ArdoiseFeedback.kt` de `d5c30fab8`, puis `:desktop:updateArdoiseSources` : `:desktop:checkArdoiseSources`
  vert.
- **B6 · Q1 et Q5** (rien à changer) : boutons secondaires pleins gris et piste pleine des segments restent ceux d'Ardoise.

## Lot C · Commun (`opus` / `high`, après A et B)

- **C1 · 06.1** : une page **retravaillée sur les deux appareils** avant la synchro : **seule la plus récente est gardée** (au lieu des
  deux images l'une après l'autre). Fusion de `:shared`, des deux côtés, tests de fusion compris.
- **C2 · 06.7** : un document **dans la corbeille qui est modifié** en sort (restauré) ; la lecture du texte en fond seule ne le sort
  pas (modification de l'utilisateur, voir « Réponses de l'utilisateur »).
- **C3 · 14.4** : un document qui n'est **qu'un seul PDF importé signé** est exporté **tel quel, à l'octet près** (signature valide,
  métadonnées d'origine gardées) ; tous les autres PDF restent nettoyés (P8). Détecter la signature (`/Sig`, `/ByteRange`) ; mêmes
  octets sur les deux apps.
- **C4 · Q9 (MA21, MP16)** : refus « mettez à jour » de la synchro : **bandeau `warning`** « Mettez à jour Notes sur … » avec « Rien
  n'est perdu… » sur les deux apps (comme M11 et P7), et l'état **« À mettre à jour »** dans le menu du PC.
- **C5 · 21d.4** : la barre de progression sans point ni écart est dans Commons : vérifier que **toutes les apps** qui l'utilisent
  compilent et que leurs images Roborazzi sont à jour (réenregistrer celles qui changent, dans Commons et dans chaque app).

## Hors périmètre (décidé, rien à faire)

Q2 (icône de la torche en contour), Q4, Q6, Q10 à Q13, Q16 : on garde l'app d'aujourd'hui. Q15 : fait par l'utilisateur
(`backup-e2e.sh --reset-phone`, vert après P18). Q17 : adresse du code source à remplir avant de publier (aucune adresse donnée).
10.13, 11.3, 16.3, 16.12, 21c.9 : on garde l'app d'aujourd'hui. Les 181 choix validés d'office et les 31 validés par l'utilisateur.

## Réponses de l'utilisateur

- 10.2 (2026-12-06) : « vignette agrandie brève » : après chaque photo, la page traitée (recadrée, redressée) s'affiche en grand
  environ 1 s par-dessus l'aperçu, puis file dans la bande ; on peut photographier aussitôt (l'aperçu ne bloque pas le déclencheur).
- 06.7 (2026-12-06) : « modification de l'utilisateur » : si l'utilisateur modifie le document (titre, texte, pages) sur l'autre
  appareil alors qu'il est dans la corbeille ici, la synchro le restaure ; le texte lu automatiquement (OCR) ne le restaure pas.

## Conditions de succès

- Chaque point fait ou expliqué ; tests rouges puis verts ; `ktfmtCheck`, suites des modules touchés vertes ; images regardées.
- `docs/agent/`, site (`documentation/`) et `tests-manuels.md` à jour (points de test au minimum de texte).
- Après les trois lots : « Tout vérifier » vert (commande de `CLAUDE.md`), `:desktop:checkArdoiseSources` compris.

## Fin de la sous-étape

Statut `done` dans le tableau de la spec quand les trois lots sont faits et que l'utilisateur a refait ses points de test. Puis 22.

## Notes du sous-agent

## Questions pour l'utilisateur

## Choix à vérifier avec l'utilisateur en fin d'étape
