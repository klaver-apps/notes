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
commits `158e5b9f` de Notes et `a0bc786f1` de Commons). D20 est corrigée dans la spec en ce sens.

Rappel donné à l'utilisateur (pas un avis juridique) : GPL v3 §5(d) (« Appropriate Legal Notices » dans l'interface d'une version
modifiée), §6 (sources disponibles), Apache 2.0 §4 (copie de la licence et des NOTICE).

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (design commun, chaînes, règles du PC), `docs/agent/desktop-regles.md`, `docs/agent/desktop-reglages.md`.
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
   design commun ; une ligne « Crédits et licences » dans les réglages de Notes. Commits à part dans Commons ; les autres apps de
   `~/projects/android-apps` qui dépendent de Commons compilent toujours (vérifie-le). Chaînes en anglais et en français au moins.
4. **PC** : une ligne dans les paramètres et un écran (ou une section) dans l'app PC, avec le design du PC, chaînes dans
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

**État** : fait. Les deux apps ont l'écran « Crédits et licences », ouvert par une ligne à la fin des réglages, avec tout le
contenu de la tâche 2, tiré d'une seule source.

**Source unique (tâche 1)** :

- `shared/src/commonMain/kotlin/com/klaver/notes/shared/credits/Credits.kt` : 59 composants (`CreditedComponent` : nom,
  auteur, adresse, licences `CreditLicense`, apps `CreditApp`, modules Maven couverts, avis), la licence de Notes et
  `SOURCE_URL` (vide).
- Textes : `shared/credits/licenses/` (Apache-2.0, MIT, BSD-2-Clause, BSD-3-Clause, OFL-1.1, GPL-2.0 avec exception
  Classpath, libpng-2.0, IJG, CC0-1.0) et `shared/credits/notices/` (23 fichiers : NOTICE des artefacts, fichiers de licence
  des projets avec leurs lignes de copyright). La GPL v3 est `LICENSE.md`, copiée par les builds (tâches `creditTexts`
  d'Android, assets, et du PC, ressources, sous `credits/`).
- Provenance des textes : `/usr/share/common-licenses` (Apache-2.0, CC0-1.0, OFL-1.1), JBR d'Android Studio
  (`legal/java.base/LICENSE`), artefacts du cache Gradle (`unzip -p`, NOTICE de PDFBox, Commons Logging, Joda-Time, Jackson,
  Jakarta Inject, LICENSE.zentus de sqlite-jdbc, texte MIT de jsoup, BSD-2 de commonmark, LICENSE de LiteRT pour la partie
  Caffe, LICENSES de vinnie), `curl` des fichiers officiels (SPDX pour BSD-3, IJG, libpng-2.0 ; NOTICE de PdfBox-Android ;
  COPYRIGHT d'OpenCV ; LICENSE de Glide, zstd-jni et Zstandard, ez-vcard, SQLite3MultipleCiphers, Leptonica, Skia, OFL de
  Figtree, licence de SQLCipher). Trois avis courts écrits à la main : Tesseract4Android (une ligne de son README), libjpeg
  (la phrase exigée par l'IJG et la ligne de copyright de la 9f), JBR (où sont les licences du runtime dans le paquet).
- `CONTRIBUTORS.md` : les deux tableaux de « Documents and scan » sont remplacés par la section « Components », dont le
  tableau est écrit depuis `Credits` par `CreditsTest` (`NOTES_RECORD_FIXTURES=1`) entre `<!-- credits:start -->` et
  `<!-- credits:end -->`.
- Relevé des composants : arbres `debugRuntimeClasspath` (Android) et `runtimeClasspath` (PC), licences lues dans les POM
  du cache, fichiers NOTICE et LICENSE cherchés dans chaque jar et aar. Garde-fou : `CreditsModulesTest` des deux apps
  (chaque module Maven du build, passé par `-Dnotes.runtimeModules`, est couvert par un composant de son app ; aucun préfixe
  en trop).

**Android (tâche 3)** : Commons (commit à part, `klaver`) : `credits/CreditsInfo.kt` (modèle, `CreditsProvider`),
`compose/screens/CreditsScreen.kt` (`CreditsScreen`, `CreditsTextScreen`), `activities/CreditsActivity.kt` (navigation
liste ↔ page gardée à la recréation, textes lus des assets hors du fil de l'interface), entrée du manifeste,
`BaseSimpleActivity.startCreditsActivity()`, 8 chaînes `credits_*` en anglais et en français, sample (bouton et contenu
d'exemple). Une app dont l'`Application` n'est pas un `CreditsProvider` n'a pas l'écran (l'activité se ferme). Notes :
ligne `CreditsHolder` à la fin de `fragment_settings.xml`, `NotesApplication : CreditsProvider`, `NotesCredits.kt`, chaînes
`credits_copyright` et `credits_origin` (en, fr).

**PC (tâche 4)** : `CreditsSettingsSection` (emplacement `SettingsSlot.CREDITS`, dernier), pages `credits`,
`credits/license`, `credits/<composant>` ; la ligne « Code source » passe par `LocalLinkOpener` (testée avec une adresse
d'essai et le faux). Aucune chaîne propre au PC : celles de Commons (`credits_*`, `website`, `loading_progress`) et de Notes
(`app_name`, `credits_copyright`, `credits_origin`), tirées par `generateArdoise`.

**Tests (tâche 5)** :

- `:shared` : `CreditsTest` (accord avec `CONTRIBUTORS.md`, identités, fichiers présents et tous nommés, licences toutes
  servies, règles de `uncovered` et `unused`).
- Android : `CreditsScreenTest` (contenu = composants Android de `Credits`, textes des assets identiques aux fichiers du
  dépôt, la ligne des réglages lance `CreditsActivity`, l'activité de Commons s'ouvre avec le contenu de Notes ; 7 images :
  liste claire, sombre, en français, composant clair et sombre, licence, activité) ; `CreditsModulesTest`.
- PC : `CreditsScreenTest` (la ligne ouvre la page, seuls les composants du PC, pas de ligne des sources, licence lue en
  entier et « Retour », page d'un composant avec avis et licence, textes des ressources identiques au dépôt, ligne des
  sources ouverte par le faux ; 4 images `Credits_*` claires et sombres) ; `CreditsModulesTest`.
- La vérification à la main par le Pixel 7 n'a pas été faite (réservé à l'utilisateur) : Roborazzi et Robolectric seulement.

**Documentation (tâche 6)** : `docs/agent/documents-scan.md` (ligne 20b du tableau, section « Crédits et licences » réécrite :
source, écrans, ajouter un composant, tests, commandes), `AGENTS.md` (section « Credits and licenses », règle « NO Dependency
Without Its Credits », ligne de `:scan-core`), `docs/agent/desktop-reglages.md`, `docs/agent/documentation-site.md`,
`CONTRIBUTORS.md`, site (`settings.mdx` : section « Credits and Licenses » ; `features/documents.mdx`), build du site vert.
D20 de la spec est déjà juste (mise à jour du 2026-11-28).

**Vérifications** (2026-11-28/29) :

- `:shared:jvmTest --tests '*CreditsTest*'`, `:android:testDebugUnitTest --tests '*Credits*'`, `:desktop:test --tests
  '*Credits*'` : verts ; images enregistrées (`recordRoborazziDebug`, `:desktop:recordRoborazziJvm`) puis vérifiées.
- `assembleDebug` des 8 autres apps de `~/projects/android-apps` qui incluent Commons (Calendar, Clock, Contacts, Files,
  Launcher, Messages, Phone, Voice-Recorder) avec Commons `98c060e79` : toutes vertes, rien committé chez elles.
- Site : `NO_UPDATE_NOTIFIER=1 npm run build` vert.
- « Tout vérifier » : `assembleDebug`, `ktfmtCheck`, `:shared:allTests`, `:desktop:test`, `:desktop:verifyRoborazziJvm`
  verts. Trois rouges : (1) `ScreenshotTests > settings`, `settings/01_page_02.png` : la nouvelle ligne en bas des réglages,
  image réenregistrée (la seule ; les autres réécrites par l'enregistrement, sans écart, remises) ; (2)
  `NoteModelLifecycleFuzzTest` (graine 29, « auto-save B ») : passe seul, sans lien avec cette sous-étape (aucun code de
  l'éditeur touché), relevé ; (3) `:desktop:checkArdoiseSources` (dans `:desktop:check`) : rouge **avant** cette sous-étape,
  par les commits de Commons d'une autre session `2be9c188d` (24/11) et `c628f3c51` (28/11, séparateurs) qui
  changent `ArdoiseList.kt`, `ArdoiseBars.kt`, `ArdoiseChoices.kt`, `ArdoiseTheme.kt`, `ardoise_components.xml`,
  `ardoise_themes.xml` ; mon commit de Commons ne touche à aucun de ces fichiers. Le report sur les composants du PC n'est pas
  de cette sous-étape : relevé pour l'orchestrateur.
- Après la nouvelle image des réglages : `:android:verifyRoborazziDebug` (toute la suite Android, en vérification) vert,
  `NoteModelLifecycleFuzzTest` compris.

**Pour la suite** : remplir `Credits.SOURCE_URL` avant de publier (la ligne « Code source » apparaît alors sur les deux
écrans) ; toute nouvelle dépendance fait échouer `CreditsModulesTest` tant qu'elle n'est pas dans `Credits.kt`.

## Questions pour l'utilisateur

Aucune bloquante.

1. **Titulaire du copyright** : l'écran dit « Copyright © 2020–2026 les auteurs de Notes, NotallyX et Notally », sans nom.
   Voulez-vous votre nom (ou un pseudonyme) à la place de « les auteurs de Notes » ? Où changer : `credits_copyright` dans
   `android/src/main/res/values*/strings.xml`.
   **Réponse (30/11/2026)** : le pseudonyme « Klaver » pour Notes, en gardant NotallyX et Notally. Fait : deux lignes,
   « Copyright © 2026 Klaver » puis « Copyright © 2020–2026 les auteurs de NotallyX et Notally » (anglais : « the authors of
   NotallyX and Notally »), `credits_copyright` (`\n`) lu par les deux apps ; images Roborazzi des crédits réenregistrées
   (Android `CreditsScreenTest`, PC `Credits_*`). `CONTRIBUTORS.md` et `README.md` ne donnaient pas de ligne de copyright.

## Choix à vérifier avec l'utilisateur en fin d'étape

1. **Place de la ligne** : à la fin des réglages, dans un groupe sans en-tête (Android et PC), plutôt que sous un en-tête
   « À propos » (pour ne pas rappeler l'écran retiré). Où changer : `fragment_settings.xml`, `CreditsSettingsSection`.
2. **Écran Android dans une activité de Commons** (`CreditsActivity`, comme `AppearanceActivity`), avec sa propre barre, et
   non un fragment sous la barre de Notes : réutilisable par les autres apps. Elle n'est pas verrouillée par le verrou de
   l'app (rien de privé), comme l'écran Apparence.
3. **Adresses des composants en texte**, pas en liens (règle « pas de liens externes » des apps Klaver) ; seule la ligne
   « Code source » ouvrira un lien, quand `SOURCE_URL` sera rempli.
4. **Avis = fichier du projet** : pour les composants sous BSD, MIT, OFL, l'avis montré est le fichier de licence du projet
   (avec ses lignes de copyright), suivi du texte de référence de la licence : le texte paraît deux fois, mais rien n'est
   recopié à la main.
5. **Textes de référence et années** : BSD-3-Clause, IJG et libpng-2.0 sont les textes SPDX (le texte libpng porte les
   années de 2018, celui de l'IJG la ligne de la 6b) ; libjpeg 9f, Leptonica 1.85 et libpng 1.6.48 sont les versions que
   cite le README de Tesseract4Android, sans lien explicite avec sa 4.9.0. L'avis libjpeg (phrase exigée et ligne de la 9f) et
   celui de Tesseract4Android sont écrits à la main. À relire avant de publier (pas un avis juridique).
6. **Regroupements** : AndroidX (toutes les bibliothèques `androidx.*`), Kotlin et kotlinx, Compose Multiplatform et Skiko,
   les bibliothèques Java de Google (Guava, Dagger, Tink, Gson…) ont chacun une ligne. Les composants de Commons (Joda-Time,
   Gson, ez-vcard, RxJava…) sont dans la liste de Notes, puisqu'ils sont dans l'APK.
7. **Copyright de l'app** : « 2020–2026 les auteurs de Notes, NotallyX et Notally » (voir la question 1).
8. **SQLite** (domaine public) et **CC0** (Reactive Streams) sont listés, sans texte de licence pour SQLite.
9. **JetBrains Runtime** : listé sur le PC avec la GPL v2 et l'exception Classpath ; son avis renvoie au dossier `legal/` du
   runtime du paquet (`/usr/lib/notes-desktop/lib/runtime/legal/`), que jlink garde.
