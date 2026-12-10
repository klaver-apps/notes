# 16 Android : langues OCR

> Sous-étape de [Documents et scan](../document-scanning.md). Modèle : `opus` / `high` (choisi par l'utilisateur à la place de `fable`
> malgré la partie réseau). Dépend de : 12. Statut : tableau de la spec.

## Objectif

Un réglage Android des langues OCR, selon le design :

- les langues embarquées (`fra`, `eng`), qu'on ne peut pas supprimer ;
- la liste des langues téléchargeables (nom, taille) ;
- le téléchargement avec progression et annulation, et la suppression ;
- le choix des langues utilisées par l'OCR.

Le téléchargement est sûr et se fait seulement à la demande de l'utilisateur. La politique de confidentialité et le site disent ce qui
part sur le réseau.

## À lire avant de commencer

1. `CLAUDE.md`, `AGENTS.md` (la phrase « only reaches paired devices of the local network » sera à compléter).
2. La spec [`../document-scanning.md`](../document-scanning.md) : D12, D18, « Règles du chantier » (**Réseau**), D17 (langues hors des
   sauvegardes, voir 07).
3. Ce fichier, puis `archive/document-scanning/design/design.md` et `maquette.html` (réglage des langues, erreurs), `docs/agent/documents-scan.md` (interface
   des langues de 12).
4. FairScan :
   - `app/…/data/OcrLanguageRepository.kt` (téléchargement depuis `raw.githubusercontent.com/tesseract-ocr/tessdata_fast`),
     `data/OcrLanguage.kt` et son test ;
   - `ui/screens/settings/OcrLanguagesScreen.kt`, `SettingsScreen.kt`, `SettingsViewModel.kt`.
5. `Privacy-Policy.md`, `docs/agent/documentation-site.md`, les pages de confidentialité et de sécurité du site
   (`documentation/docs/`), les réglages Android et `NotesPreferences`.

## Contexte utile

- **Règle réseau du chantier** :
  - le seul accès hors du réseau local de l'app est ce téléchargement ;
  - **à la demande** de l'utilisateur, jamais automatique, ni en fond, ni au démarrage ;
  - en HTTPS, vers des URL fixées (commit de `tessdata_fast` épinglé, le même que pour `fra` et `eng` en 02) ;
  - SHA-256 vérifié : un fichier faux est jeté et jamais utilisé.
- **Empreintes** : il faut une table des SHA-256 de chaque langue proposée, au commit épinglé. Le sous-agent choisit comment la faire :
  par exemple, télécharger une fois chaque fichier pendant le développement et committer la table (jamais de binaire dans le dépôt). Il
  choisit aussi quelles langues proposer (toutes celles de `tessdata_fast`, ou une liste). Les deux choix sont à noter.
- **Tests** : avec un faux serveur local, **jamais le vrai réseau dans les tests**. Cas à couvrir : téléchargement réussi, empreinte
  fausse, coupure, annulation, reprise ou non selon le choix fait.
- **Stockage** : les langues téléchargées sont dans les fichiers de l'app, à côté des langues embarquées (12), hors des sauvegardes.
  Préférences par `NotesPreferences`, pas de DataStore.
- **Interface** : l'écran des langues est un écran des documents (Compose, D18). Son entrée se trouve dans les réglages de l'app (Views).
- **Confidentialité** : `Privacy-Policy.md` et le site disent ce qui part sur le réseau (une requête à GitHub, donc l'adresse IP), quand
  (seulement à la demande), et que rien d'autre ne sort. La phrase d'`AGENTS.md` sur le réseau est complétée. Le site se vérifie avec
  `npm run build` dans `documentation/`.

## Tâches

1. Reprendre et adapter le dépôt des langues de FairScan, avec les empreintes et les URL épinglées.
2. Faire l'écran des langues selon le design : embarquées, téléchargeables avec leur taille, progression, annulation, suppression, choix
   des langues utilisées, erreurs (réseau, empreinte).
3. Brancher le choix des langues sur l'OCR (12).
4. Écrire les tests : faux serveur, empreintes, annulation, langues embarquées non supprimables, choix des langues, Roborazzi de l'écran
   (clair et sombre, états du design).
5. Mettre à jour `Privacy-Policy.md`, les pages du site concernées et `AGENTS.md`.
6. Mettre à jour `docs/agent/documents-scan.md`.
7. Préparer l'essai sur le Pixel 7 (voir « Actions de l'utilisateur »).

## Hors périmètre

L'OCR lui-même (12) ; les crédits (20).

## Conditions de succès

Avec `export JAVA_HOME=~/android-studio/jbr` :

- `./gradlew assembleDebug testDebugUnitTest ktfmtCheck verifyRoborazziDebug` : vert, aucun test qui sort sur le réseau.
- `npm run build` dans `documentation/` : vert.
- Le code relu ne lance aucun téléchargement sans geste de l'utilisateur.
- App installée sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`).

## Actions de l'utilisateur

Le sous-agent installe l'app, puis s'arrête avec une liste numérotée de vérifications sur le Pixel 7 : pour chaque point, l'action à faire
et le résultat attendu.

Exemples de points :

- ouvrir le réglage des langues : `fra` et `eng` embarquées, sans bouton de suppression ;
- télécharger une langue (par exemple l'allemand), avec sa progression ;
- annuler un téléchargement ;
- supprimer une langue téléchargée ;
- choisir les langues utilisées ;
- scanner une page en allemand et chercher un de ses mots ;
- en mode avion, tenter un téléchargement : le message d'erreur s'affiche.

L'orchestrateur la présente et reprend ce sous-agent avec les résultats.

## Fin de la sous-étape

- Mettre à jour : sa ligne du tableau de la spec (statut, commentaire bref), les sections ci-dessous, et `docs/agent/documents-scan.md`
  pour ce qui a changé (une page fausse se corrige dans le même commit).
- `./gradlew ktfmtFormat`, puis committer seulement ses fichiers : message en français au format du dépôt (`feat: …`, `fix: …`,
  `refactor: …`, `test: …`, `docs: …`), lignes d'attribution demandées par l'environnement ; un changement de Commons se committe à part
  dans `../commons` (branche `klaver`). Ne jamais pousser.
- Rapport final en trois points : 1. mission terminée (oui / non / en partie, vérifications lancées et résultats) ; 2. documentation
  faite ; 3. on peut passer à la suite (oui / non, et pourquoi). Le rapport donne aussi les commandes prêtes à copier pour installer sur
  le Pixel 7 et relancer les tests touchés (`CLAUDE.md`, « Après une modification »).
- Ne jamais poser de question directement à l'utilisateur : l'écrire ci-dessous ; si elle bloque, s'arrêter et le dire dans le rapport.

## Notes du sous-agent

<!-- rempli par le sous-agent : ce qui a été fait, fichiers, commandes, problèmes, écarts, ce que la suite doit savoir -->

**Fait** (détail : `docs/agent/documents-scan.md`, « Langues téléchargées sur Android (sous-étape 16) ») :

- **Table des langues** : `data/document/ocr/OcrLanguageCatalog.kt` (repris d'`OcrLanguage.kt` de FairScan, en-tête gardé) :
  les 120 langues de FairScan moins `fra` et `eng`, soit 118, chacune avec sa taille et son SHA-256 au commit épinglé
  `87416418…` (le même que 02). Faite par `scripts/ocr-languages-table.sh` (nouveau, ajouté avec `git add -f`) : chaque
  fichier téléchargé une fois (325 Mo, 70 s), tailles et hachage Git de chaque fichier comparés à l'arbre du commit sur
  GitHub (`gh api …/git/trees/<commit>`) : tout concorde. Aucun binaire dans le dépôt.
- **Téléchargement** : `OcrLanguageDownloader` (repris de `downloadLanguage`) : HTTPS seulement (`http` refusé avant toute
  connexion, sauf `127.0.0.1` pour les tests), URL fixe, pas de redirection, `Accept-Encoding: identity`, taille et SHA-256
  vérifiés au fil de l'eau, fichier mis en place en un renommage (`OcrLanguages.install`), partie effacée quoi qu'il arrive ;
  échecs `NETWORK`, `WRONG_FILE`, `STORAGE` ; pas de reprise ; annulation qui ferme la connexion.
- **Langues** : `OcrLanguages` gagne `install`, `delete` (jamais une embarquée), `downloaded`, `downloadsDir` ; `installed`
  ne garde que les codes connus (un fichier inconnu n'est jamais lu). `TesseractTextRecognizer.api` laisse de côté une
  langue supprimée entre la liste et le lancement de Tesseract.
- **Écran** (M7 A, M11) : `OcrLanguagesFragment` (destination `R.id.OcrLanguages` du graphe, sous la barre de `MainActivity`,
  sans recherche) en Compose : `OcrLanguagesScreen` + `OcrLanguagesViewModel` (Koin) ; ligne « Langues de reconnaissance du
  texte » dans `SectionDocuments` des réglages (M8 A), valeur « Français, anglais, allemand ». Chaînes en anglais et en
  français. Icônes `download`, `translate` (alias).
- **Commons** (commit à part sur `klaver`) : `ArdoiseRowTrailing.Content` (un élément de fin à soi : bouton d'icône, petit
  bouton), `ArdoiseListRow(error, below)` (ligne en échec : icône et sous-titre en `danger` ; contenu sous le texte : la
  barre), icône `ardoise_ic_download`. Ajouts seulement (paramètres par défaut) ; aucun `when` exhaustif sur
  `ArdoiseRowTrailing` ailleurs (le PC a le sien). Commit `23665064f` (seulement ses deux fichiers ; deux
  autres changements en cours dans Commons, `MyViewPager.kt` et `attrs.xml`, n'étaient pas les miens et ont été committés
  à part entre-temps).
- **PC** : `:desktop:checkArdoiseSources` était rouge (`ArdoiseBars.kt` changé par 15, `ArdoiseList.kt` par moi) : les deux
  changements reportés dans les composants du PC (`ArdoiseMenuItem.supportingText`, `selected` ; `ArdoiseRowTrailing.Content`,
  `ArdoiseListRow(error, below)`), `:desktop:updateArdoiseSources` lancé, galerie des icônes du PC réenregistrée (l'icône
  `download` et d'autres icônes ajoutées à Commons plus tôt dans le chantier, qui n'y étaient pas encore) ; les autres
  images de la galerie inchangées.
- **Récepteur de debug** : `ocr-languages`, `ocr-download` (`language`, `cancel-after`), `ocr-delete` ; `paper-text` (lignes de
  mots écrites sur la page `paper`, séparées par `|`) pour une page dans une langue téléchargée.
- **Documentation** : `Privacy-Policy.md` (l'exception du téléchargement, ce que GitHub voit, date), site
  (`security-privacy.mdx` : section « Text Recognition Languages », permissions ; `settings.mdx` : section « Documents
  Settings » ; `faq.md`), `AGENTS.md` (la phrase du réseau et le paragraphe « Documents »), `docs/agent/documents-scan.md`.

**Tests** :

- JVM : `OcrLanguageDownloaderTest` (8, faux serveur `FakeLanguageServer` sur `127.0.0.1`, jamais le réseau),
  `OcrLanguagesTest` (+3), `OcrLanguageCatalogTest` (3), `OcrLanguagesViewModelTest` (6, Robolectric),
  `OcrLanguagesScreenTest` (6 : 5 images de l'écran, clair, sombre, échec avec le message en bas, en français ; la ligne des
  réglages qui ouvre l'écran, et son image dans l'app). Images des réglages de `ScreenshotTests` refaites (ligne ajoutée).
- **Le test d'annulation a mordu** : la première version attendait une fin « tout de suite » ; sur la JVM, `disconnect()`
  de `HttpURLConnection` attend la fin de la lecture en cours (méthodes `synchronized` de son flux) : 30 s, le délai de
  lecture. Sur Android (OkHttp), la lecture s'arrête à l'annulation : vérifié sur le Pixel 7. Le test de la JVM vérifie
  donc que rien de ce qui arrive après l'annulation n'est gardé, et qu'un nouveau téléchargement juste après marche
  (d'où un nom de fichier partiel à chaque téléchargement).
- Site : `NO_UPDATE_NOTIFIER=1 npm run build` dans `documentation/` : **vert** (node de nvm ; `node_modules` déjà là, pas de
  `npm ci`). La consigne disait le build invérifiable sans `yarn` : il l'est par npm, comme le dit
  `docs/agent/documentation-site.md`.

**Pixel 7** (`adb devices -l`, série passée ; récepteur de debug, `logcat` filtré `NotesOcr`, `NotesSyncDebug`, `WM-`) :

- Page allemande dessinée (`paper-text`) lue sans `deu` (`eng+fra`) : « GrôkRere FuRgänger grükRen » ; recherche de
  « Größere », « Grüße », « Brücke » : rien.
- Vrai téléchargement de `deu` (1,5 Mo) : 0,8 s, SHA-256 du fichier sur le téléphone = table, `active` = `eng+deu+fra`.
- Même page avec `deu` : « Größere Fußgänger grüßen höflich », « Schöne Grüße aus München » ; recherche : « Größere »,
  « Grüße » trouvés. La 1re ligne reste lue par l'anglais (« StraRenbahn ») : langue du téléphone d'abord (choix 4 de 12).
- Annulation réelle de `san` (12 Mo) : à 400 ms (pendant la connexion) finie en 17 ms ; à 900 ms (6,8 Mo reçus) finie en
  8 ms ; rien laissé dans `downloads/`. À 1 500 ms le fichier était déjà là (12 Mo en 1,5 s) : supprimé ensuite.
- Suppression : `san` supprimée, `fra` refusée (`ok: false`), `deu` supprimée.
- Wi-Fi coupé (`svc wifi disable`, `ping` : « Network is unreachable ») : `NETWORK` en 34 ms, rien laissé ; **Wi-Fi
  rallumé** (`ping` 18 ms).
- Écran ouvert par `am start … --ei notallyx.intent.extra.FRAGMENT_TO_OPEN <R.id.OcrLanguages>` : pas de plantage (`logcat -b
  crash` vide), aucune requête à l'ouverture. Pas de capture ni de dump : l'interface elle-même est vue par Roborazzi.
- Documents d'essai supprimés ; `deu` et `san` supprimées (le téléphone n'a plus que `fra`, `eng`).
- Pas de test instrumenté de l'écran : `HttpURLConnection` d'Android refuse le HTTP en clair vers `127.0.0.1` (configuration
  de sécurité réseau par défaut), un faux serveur sur le téléphone demanderait d'ouvrir le clair dans les builds de debug ;
  le récepteur de debug essaie le vrai chemin (HTTPS, GitHub), et la bibliothèque Compose de test n'est pas dans le projet.

**Relevé, non corrigé (pas à moi)** : sur le PC, 8 images des réglages (`Settings_*`, `Settings_backups_*`,
`Labels_hidden_light`) et `SettingsScreenTest.theLanguageChangesTheTextsAtOnce` sont rouges : le titre « Paramètres » est
devenu « Réglages » par le commit de Commons `b6341b443` (« fix(l10n): correct French … settings strings », hors du
chantier). À réenregistrer et à corriger dans le test (attend « Paramètres ») ; laissé à l'orchestrateur.

**Écarts** :

- **Pas de « choix des langues utilisées »** (tâche 2 du fichier, exemple « choisir les langues utilisées ») : le design
  validé (M7 A) dit « toutes les langues présentes servent à la reconnaissance » et a écarté B (langues à cocher). Le choix
  = télécharger ou supprimer. Donc rien dans `NotesPreferences` (la consigne « préférences par `NotesPreferences` » est
  sans objet).
- Progression écrite « 0,9 Mo sur 2,0 Mo » (deux tailles du système) au lieu de « 0,9 sur 2,0 Mo » de la maquette.

**Ce que la suite doit savoir** :

- **17–19 (PC)** : rien. Le PC ne lit pas de texte et ne télécharge rien ; le site le dit.
- **20 (crédits)** : `OcrLanguageCatalog.kt` et `OcrLanguageDownloader.kt` sont repris de FairScan (en-têtes gardés) ; les
  langues téléchargées sont `tessdata_fast` (Apache-2.0), comme les embarquées. La page Documents du site peut renvoyer à
  `security-privacy.mdx#text-recognition-languages` et à `settings.mdx` (« Documents Settings »).
- **21 (essai final)** : la liste ci-dessous.
- **22 (revue)** : relire `OcrLanguageDownloader` (seule sortie hors du réseau local) et le récepteur de debug
  (`ocr-download` appelle le vrai réseau, builds de debug seulement).

### Points pour l'essai final (21)

1. Réglages › Documents : la ligne « Langues de reconnaissance du texte » dit « Français, anglais » ; la toucher ouvre
   « Langues de reconnaissance » (flèche de retour, pas de loupe).
2. En haut : « Le texte est reconnu sur le téléphone, hors ligne… » ; « Dans l'app » : Français, Anglais, « Incluse », une
   coche, ni menu ni bouton.
3. « À télécharger » : les langues par ordre alphabétique, chacune avec sa taille (Allemand ≈ 1,5 Mo) et une icône de
   téléchargement. Rien ne se télécharge tant qu'on ne touche rien.
4. Toucher Allemand : barre et « 0,3 Mo sur 1,5 Mo » qui avance, une croix ; à la fin, Allemand passe dans
   « Téléchargées » (1,5 Mo, ⋮). Retour : la ligne des réglages dit « Français, anglais, allemand ».
5. Toucher Sanskrit (12 Mo) puis la croix pendant la barre : la ligne redevient « 12 Mo » et une icône ; rien dans
   « Téléchargées ».
6. Toucher Sanskrit puis revenir aux réglages pendant le téléchargement : en revenant sur l'écran, Sanskrit est toujours
   à télécharger (le téléchargement a été annulé en quittant l'écran).
7. Mode avion, toucher Espagnol : sur sa ligne, icône rouge, « Échec du téléchargement. Vérifiez la connexion, puis
   réessayez. » et « Réessayer » ; en bas, « Espagnol n'a pas pu être téléchargé · Réessayer ». Quitter le mode avion,
   « Réessayer » : Espagnol se télécharge.
8. Allemand › ⋮ › Supprimer : Allemand revient dans « À télécharger » ; la ligne des réglages ne le nomme plus.
9. Allemand téléchargé, scanner une page imprimée en allemand (avec ä, ö, ü, ß) : dans « Texte reconnu des pages », les
   lettres allemandes sont là, la langue indique `deu` ; la recherche de l'app trouve le document par un mot avec ß.
10. En thème sombre : l'écran suit le thème (fond, groupes, barre, message en bas lisibles).

## Questions pour l'utilisateur

<!-- rempli par le sous-agent ; l'orchestrateur les pose -->

Aucune.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par le sous-agent : choix mineurs tranchés seul, avec leur raison et où les changer -->

1. **Langues proposées : celles de FairScan (118 sans `fra`/`eng`)**, pas toutes celles de `tessdata_fast` (`osd`, `equ`,
   `deu_latf`, `frk`, `ita_old`, `spa_old` en plus) : FairScan a choisi celles qui ont un nom de langue. Où :
   `OcrLanguageCatalog.DOWNLOADABLE`, `scripts/ocr-languages-table.sh`.
2. **Table des empreintes committée** (taille + SHA-256 par langue, Kotlin), faite une fois par le script ; aucun binaire.
   Où : idem.
3. **Pas de choix des langues** : toutes les langues présentes servent (M7 A), donc pas de préférence. Où : `OcrLanguages.active`.
4. **Pas de reprise** d'un téléchargement coupé ou annulé : il repart du début (fichiers de 0,9 à 12 Mo). Où :
   `OcrLanguageDownloader`.
5. **Un téléchargement appartient à l'écran** : quitter l'écran l'annule ; plusieurs peuvent tourner ensemble, chacun avec sa
   croix. Où : `OcrLanguagesViewModel`. **Mise à jour du 2026-12-10 (revue 22, 16.5 → A, décision de l'utilisateur)** : le
   téléchargement continue tant que l'écran des langues est ouvert, **même si l'app passe en fond** (rien n'annule à `onStop`) ;
   il s'arrête en quittant l'écran. « Jamais en fond » veut dire : jamais lancé sans toucher de l'utilisateur, ni au démarrage ni
   par un travail de fond. La politique de confidentialité, le site (`security-privacy.mdx`) et `documents-scan.md` le disent.
6. **Redirection jamais suivie** (URL fixe) : si GitHub redirigeait un jour, le téléchargement échouerait (`NETWORK`). Où :
   `OcrLanguageDownloader.fetch` (`instanceFollowRedirects = false`).
7. **Suppression sans confirmation** (⋮ › Supprimer) : la langue se retélécharge en un toucher. Où : `DownloadedRow`.
8. **Trois messages d'échec** : réseau (texte du design), fichier faux (« Le fichier reçu n'était pas le bon : il a été
   jeté. Réessayez plus tard. »), place (« Pas assez de place sur le téléphone. ») ; le message en bas est le même pour les
   trois. Où : `OcrDownloadFailure.messageResId`, chaînes `ocr_download_failed_*`.
9. **Toute la ligne d'une langue à télécharger la télécharge** (pas seulement l'icône) ; « Réessayer » en bouton secondaire.
   Où : `AvailableRow`.
10. **Ordre** : « Dans l'app » en français puis anglais (comme le design), les autres groupes par nom (`Collator`) ; la ligne
    des réglages : embarquées d'abord, puis par nom. Où : `OcrLanguagesScreen`, `ocrLanguagesSummary`.
11. **Délais** : connexion 15 s, lecture 30 s (ceux de FairScan). Où : `OcrLanguageDownloader`.
12. **Description de l'écran** : celle du design, sans nommer GitHub (dit par la politique de confidentialité et le site).
    Où : `ocr_languages_intro`.
