# 20b Crédits et licences dans les apps

> Sous-étape de [Documents et scan](../document-scanning.md), ajoutée par l'orchestrateur le 2026-11-28 à la demande de l'utilisateur.
> Modèle : `opus` / `high` (choisi par l'utilisateur). Dépend de : 20. Statut : tableau de la spec.

## Objectif

Les deux apps (Android et PC) montrent un écran « Crédits et licences », ouvert depuis une ligne des réglages, qui suffit aux licences
le jour où l'utilisateur publiera l'app : avis de copyright, absence de garantie, licence GPL v3 et moyen d'en lire le texte, lien vers
les sources, et la liste des composants repris ou utilisés avec leur licence (et le texte des NOTICE Apache 2.0 qui en ont).

## Décision de l'utilisateur (2026-11-28)

L'utilisateur compte publier l'app un jour. Q1 de 20 : option **B**, une ligne « Crédits et licences » dans les réglages des deux apps,
qui ouvre un écran court ; pas de retour de l'écran « À propos » de Fossify (FAQ, dons, notation, « Plus d'apps » restent retirés,
commits `4c1a0f98` de Notes et `a0bc786f1` de Commons). D20 est corrigée dans la spec en ce sens.

Rappel donné à l'utilisateur (pas un avis juridique) : GPL v3 §5(d) (« Appropriate Legal Notices » dans l'interface d'une version
modifiée), §6 (sources disponibles), Apache 2.0 §4 (copie de la licence et des NOTICE).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (Ardoise, chaînes, règles du PC), `docs/agent/desktop-regles.md`, `docs/agent/desktop-reglages.md`.
2. La spec [`../document-scanning.md`](../document-scanning.md) : D19, D20, « Points relevés en route », « Reprise de l'orchestration ».
3. [`20-credits-documentation.md`](20-credits-documentation.md) en entier (Q1, notes, ce qu'elle a vérifié), `CONTRIBUTORS.md`,
   `README.md`, `LICENSE`, la section « Crédits et licences » de `docs/agent/documents-scan.md`.
4. Les réglages Android (`SettingsHolder*` de Commons, `SectionDocuments` de 15) et les réglages du PC (`SettingsSections`,
   `SettingsSlot`), l'historique de l'écran « À propos » retiré de Commons (`git -C ../commons show a0bc786f1 --stat`) pour ce qui peut
   resservir.

## Tâches

1. **Une seule source du contenu.** Le texte des crédits vient d'un fichier du dépôt (par exemple une ressource générée ou lue depuis
   `CONTRIBUTORS.md`, ou un fichier de données commun aux deux apps dans `:shared`) : pas deux listes à tenir à la main. Choisir la
   forme la plus simple qui garde les deux apps et `CONTRIBUTORS.md` d'accord, avec un test qui vérifie l'accord.
2. **Contenu de l'écran** :
   - nom de l'app, copyright de Notes, « fork de NotallyX », avis « sans aucune garantie », « sous licence GPL v3 », lien vers le texte
     de la licence (texte complet embarqué, lisible hors ligne) ;
   - lien vers les sources : l'URL du dépôt public n'existe pas encore → une constante à remplir, et l'écran ne montre pas de lien
     tant qu'elle est vide (note-le pour l'utilisateur) ;
   - les composants : NotallyX, Fossify Commons, FairScan (v2.4.0, `1f0fce5`), le modèle de segmentation, `tessdata_fast`, la police
     de Tesseract, OpenCV, LiteRT, Tesseract4Android (Leptonica, libpng, libjpeg), PdfBox-Android, Apache PDFBox, CameraX/Compose,
     Reorderable, Zoomable, et les bibliothèques d'avant le chantier qui ont une licence à citer (relever celles du build : Room,
     SQLCipher, Glide, Koin, etc.), chacun avec sa licence et le texte de son NOTICE s'il en a un (Apache 2.0).
3. **Android** : l'écran dans Commons (réutilisable par les autres apps Klaver, sans rien imposer à celles qui ne le veulent pas), en
   Ardoise ; une ligne « Crédits et licences » dans les réglages de Notes. Commits à part dans Commons ; les autres apps de
   `~/projects/android-apps` qui dépendent de Commons compilent toujours (vérifie-le). Chaînes en anglais et en français au moins.
4. **PC** : une ligne dans les paramètres et un écran (ou une section) dans l'app PC, en Ardoise du PC, chaînes dans
   `android/src/main/res/values*/strings.xml` (`desktop_*`), règles de `docs/agent/desktop-regles.md`.
5. **Tests** : l'accord du contenu avec `CONTRIBUTORS.md` ; images Roborazzi des deux écrans en clair et en sombre ; la ligne des
   réglages ouvre l'écran (Android et PC).
6. **Documentation** : `docs/agent/documents-scan.md` (section « Crédits et licences » : où est l'écran, comment ajouter un composant),
   `AGENTS.md` (règle : une nouvelle dépendance s'ajoute à la source des crédits), `CONTRIBUTORS.md` si sa forme change, D20 dans la spec
   si besoin de préciser.

## Hors périmètre

- Publier l'app, créer le dépôt public, l'URL réelle des sources (l'utilisateur, plus tard).
- Remettre l'écran « À propos » de Fossify.

## Conditions de succès

- Les deux écrans existent, ouverts depuis les réglages, avec tout le contenu de la tâche 2.
- Un test garantit que les deux apps et `CONTRIBUTORS.md` disent la même chose.
- Build et tests verts : `assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug :shared:allTests :desktop:test
  :desktop:verifyRoborazziJvm :desktop:check`, et les autres apps qui dépendent de Commons compilent.

## Actions de l'utilisateur

Aucune pendant la sous-étape. Plus tard, avant de publier : remplir l'URL du dépôt public.

## Fin de la sous-étape

- Statut à `done` dans le tableau de la spec ; commit (Notes et Commons à part).
- Rapport en trois points.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seuls -->
