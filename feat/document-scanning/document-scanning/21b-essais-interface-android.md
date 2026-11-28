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

Tour d'essai 1 (2026-11-28, Pixel 7, app en anglais, thème sombre puis clair pour 32). Les numéros sont ceux de la liste de 21.

- [x] 1 : carte « Bail essai 09 » : haut de la page 1, badge 7, « PDF ». Le texte gris (texte reconnu) est visible sur la carte du document manuscrit ; « Bail essai 09 » a un texte propre (« Signé le 3 octobre »), donc rien en gris.
- [x] 2 : bande, « 1 / 7 », ligne « import.pdf · pages 4 to 7 », « Add pages », « Recognized text of the pages » replié. Les pages du PDF de ce document (PDF factice du récepteur de debug) s'affichent en tuile « PDF » grise, pas dessinées (voir 35 avec un vrai PDF). La ligne « text to read again » n'a pas été vue (passagère).
- [x] 3 : « N / 7 » suit (le bloc PDF compte pour une tuile, son numéro est celui de sa première page) ; glisser une page après appui long la déplace, l'ordre reste après réouverture (remis ensuite).
- [x] 4 : « Page 1 of 7 », glisser vers la suivante, « Recognized text » (date ; langues quand elles sont connues), « Copy », Retour ferme. Le zoom à deux doigts ne peut pas se faire avec `input` : essayé au double toucher (zoom et retour). Voir A1.
- [x] 5 : « Delete this page? » puis page enlevée, la visionneuse reste sur la suivante (« Page 1 of 5 ») ; sur un PDF : « Delete the whole PDF “import.pdf”? », le PDF part ; Left, Right, Crop, Color grisés sur le PDF.
- [x] 6 : gras gardé après sortie et réouverture ; « Page 1 », « Page 2 » dans le texte déplié. La sélection du texte reconnu n'a pas été essayée.
- [x] 7 : label « Travail », couleur « Storm » (barres de haut en bas suivent), rappel à 15:15 : notification « Essai 21b A » / « Texte Ae2 » au bout de 4 minutes ; son toucher ouvre `EditDocumentActivity` sur le document.
- [x] 8 : Archive (carte disparue, présente dans Archived), Unarchive ; corbeille (sans confirmation), Restore : pages comprises.
- [x] 9 : recherche « location » : carte « Bail essai 09 » avec l'extrait ; ouvert, le texte reconnu est déplié. Voir A2.
- [x] 10 : « New document » › Scan : écran sombre, la caméra s'ouvre, Android demande l'accès (permission révoquée avec `pm revoke` pour l'essai). La caméra du Pixel 7 fonctionne en ce moment (témoin vert, `dumpsys media.camera` : client Notes), aperçu noir parce que le téléphone est posé.
- [x] 11 : « Don't allow » : « No access to the camera », « Allow access » (redemande), « Import images instead » ; deuxième refus : « Open the settings », qui ouvre la page de Notes (Permissions › Camera, accordée, retour : l'aperçu s'affiche). Sans remise à zéro des drapeaux (`pm clear-permission-flags`), le premier refus donne tout de suite « Open the settings » : c'est le comportement d'Android après `pm revoke`.
- [~] 12 : la torche bascule (libellé « Turn on / off the torch ») ; la lumière n'a pas pu être vérifiée.
- [c] 13 : cadre « Page detected », suivi de la feuille, carré de mise au point : caméra.
- [c] 14 : déclencheur, roue, « Finish · N », deuxième et troisième photos : caméra.
- [x] 15 : revue atteinte par l'import d'images (pas par la caméra) : « 1 / N », page en grand, Left / Right / Crop / Color / Delete, bande et « + », « Scan again », « Done » ; glisser la grande page change de page et entoure la vignette ; toucher une vignette l'affiche. Conforme à M4 A.
- [x] 16 : « Right » puis « Left » deux fois : la page tourne de chaque côté.
- [x] 17 : Auto | Color | Gray | B&W (Auto choisi), la page se refait à chaque choix ; la ligne disparaît au second toucher de « Color ». Sur du texte noir sur blanc les trois modes sont indiscernables.
- [x] 18 : « Crop page N » sombre, photo d'origine, cadre, ronds aux coins, carrés au milieu des bords ; loupe dans le coin opposé, disparaît après le lâcher ; le cadre ne se croise pas (le coin est limité). Voir A4 (croix de la loupe invisible sur du blanc).
- [x] 19 : « Rotate » (droite) : photo et cadre tournent ensemble ; « Whole image » : cadre sur toute la photo ; « Detect » : le cadre revient ; sur une photo sans feuille (une photo d'un écran projeté) : toast « No page found on the photo ».
- [x] 20 : « Cancel » : rien ne change ; « Whole image » puis « Apply » : la page refaite, conservant la rotation déjà choisie.
- [x] 21 : appui long puis glisser dans la bande de la revue : l'ordre change ; « Delete » : confirmation, la page part, le compteur suit (« 2 / 2 »).
- [~] 22 : « + » : feuille « Add pages » ; « Scan again » : caméra par-dessus la revue ; Retour : la revue ; « Done » : le document. La photo puis « Finish · 1 » demande une vraie page : caméra.
- [~] 23 : « Text: N pages of 60 », « Cancel » et une barre (« Reading the text of the pages ») vus sur un PDF de 60 pages sans texte, puis plus rien à la fin ; texte reconnu (« 60 pages · English · French »). Les lignes « N · processing… » / « N · reading the text » sous les vignettes n'ont pas été attrapées (lecture trop rapide sur ces images).
- [x] 24 : recherche d'un mot qui n'est que sur la page (« Pamplemousse ») : le document est trouvé, extrait surligné.
- [x] 25 : « Right » puis « Left » sur une page ouverte : le texte reconnu est relu aussitôt (illisible tourné d'un quart, retrouvé après « Left »).
- [x] 26 : page tournée puis sortie immédiate (4 × Retour) : la page est tournée à la réouverture.
- [c] 27 : prendre une photo et fermer aussitôt : caméra (le comportement « photo d'une surface sans feuille = la photo entière » est vu en 19 par l'import).
- [x] 28 : caméra ouverte, Accueil puis retour : le client caméra de Notes se reconnecte ; Retour : la caméra se ferme, l'éditeur reste.
- [x] 29 : « Cancel » pendant la lecture : la ligne disparaît, les 60 pages non lues ne sont plus lues ; après `am force-stop` et réouverture elles sont lues (« Text: 51 pages of 60 » puis « 120 pages · English · French »).
- [~] 30 : texte tapé pendant la lecture (« tapedpendantlalecture ») : gardé, le texte lu arrive. Supprimer une page pendant sa lecture : non essayé.
- [x] 31 : « New document » › Scan, fermer la caméra sans photo : « No pages », « Scan », « Import », sans clavier ; Retour : aucun document gardé (le compte ne change pas). Voir A5 pour un document vide qui reste après la mort du processus.
- [x] 32 : thème clair du téléphone : la revue suit le thème (claire) ; la caméra et le recadrage restent sombres dans les deux thèmes. Thème sombre rétabli ensuite.
- [~] 33 : « Images from the gallery » : sélecteur de photos du système (sans permission), la revue s'ouvre sur « 1 / 1 », la photo de loyer est droite. Sur cette image sans bords de feuille, la page détectée est un cadre autour du texte qui coupe les premières lettres (voir Q1) ; « Crop » : photo d'origine droite, « Whole image » puis « Apply » donne la page entière. Recherche « Quittance » non refaite (la page a été supprimée en 21). « processing… » non vu.
- [x] 34 : picker annulé : document vide « No pages » ; Retour : rien n'est gardé.
- [x] 35 : « PDF file » : sélecteur de documents filtré sur les PDF ; `essai13-texte.pdf` : bloc « essai13-texte.pdf · pages 1 to 2 », première page dessinée, badge « PDF », pas de revue ; le toucher : deux pages l'une sous l'autre, Left / Right / Crop / Color grisés, « Text of the PDF » ; recherche « Zanzibar » : trouvé.
- [x] 36 : `essai13-scan.pdf` : pages dessinées, texte lu (« Mandragore » sur la carte et dans la recherche) ; export de ce document seul en PDF : fichier identique octet pour octet à `essai13-scan.pdf` (SHA-256 égal).
- [x] 37 : deux PDF choisis d'un coup (l'ordre du choix est gardé, chaque PDF un bloc) ; appui long sur le premier PDF puis glisser avant la page : il se déplace en un bloc (« pages 1 to 2 »).
- [x] 38 : carte d'un document qui commence par un PDF : haut de la page 1, « PDF », nombre de pages.
- [~] 39 : une image partagée à `EditDocumentActivity` (intent `SEND`) : nouveau document, la revue s'ouvre ; la cible « Notes document » apparaît dans la feuille de partage (vue depuis l'écran Export). Le partage depuis l'app Fichiers ou Photos n'a pas été fait.
- [~] 40 : trois fichiers (PDF, image, texte) partagés par le récepteur de debug : un document, le PDF puis l'image dans l'ordre ; le message « 1 file left out… » n'a pas été attrapé (toast). Partage d'un PDF vers « Notes » (note) non essayé.
- [x] 41 : bouton d'import de la caméra : sélecteur de photos ; une image : la caméra se ferme sur la revue.
- [~] 42 : PDF de 60 pages sans texte : lu page à page (« Text: N pages of 60 »), reprise après arrêt forcé (voir 29) ; la recherche de « Hippocampe42 » n'a pas été faite.
- [x] 43 : écran Export : aperçu de la page 1, « 2 pages · recognized text included », « ≈ 94 kB » après un instant, nom, PDF choisi, qualité du réglage. Document sans titre : voir A6.
- [x] 44 : « Quality » : Low (≈ 62 kB · Light, for e-mail), Balanced en gras (≈ 94 kB), High (≈ 102 kB) ; le choix met à jour la ligne et l'aperçu.
- [~] 45 : « Share » : feuille de partage avec « Document.pdf » ; Gmail et Drive ne sont pas sur ce téléphone, rien n'a été envoyé.
- [~] 46 : « Open with another app » ouvre le lecteur PDF installé (GrapheneOS PDF Viewer) ; texte sélectionnable et cherchable non vérifié.
- [x] 47 : « Save » : le sélecteur propose « <nom>.pdf », enregistré dans le dossier choisi (identique à l'original en 36), le nom changé est repris. Voir A6.
- [x] 48 : « JPEG images » : « Open with another app » disparaît pour deux pages ; noms « Document - 01.jpg… » ; « Save » demande un dossier et écrit une image par page. Le cas d'une page en JPEG avec « Open with another app » n'a pas été essayé.
- [x] 49 : Settings › Documents › « Default export quality » : Low / Balanced / High avec usage et poids d'une page ; High : la ligne dit « High », l'écran Export suivant part de High. Remis sur Balanced ensuite.
- [x] 50 : Retour depuis Export : l'éditeur ; liste, appui long › ⋮ › Share : l'éditeur s'ouvre sur Export.
- [~] 51 : sélection (document sans titre, document titré, note) › Export › MD, dossier choisi : « Note.md » et « Note.pdf » (document sans titre), « Essai 21b B.md » (sans PDF : son PDF est factice, message en toast), « Déclaration d'impôts 2025.md ». Le second export (« (1) ») et ⋮ › Export › Markdown de l'éditeur n'ont pas été refaits. Voir A6, A8.
- [x] 52 : l'écran Export (« Save ») dit « A page could not be read: nothing was exported ». Mais ⋮ › Export… › PDF de l'éditeur et la sélection de la liste › Export › PDF disent « Something went wrong. Please try again. » et laissent un fichier vide : voir A7.
- [x] 53 : `cache/exported` vide après avoir quitté l'éditeur (pas de dossier `documents`).
- [x] 54 : « Text recognition languages » dit « French, English » (l'ordre des langues incluses est celui du code : français puis anglais, comme dans `docs/agent/documents-scan.md` ; la liste de 21 dit « English, French », c'est la liste qui est inexacte) ; l'écran : flèche de retour, pas de loupe, description, « In the app » : French et English, « Included », une coche.
- [x] 55 : « To download » par ordre alphabétique avec la taille et l'icône ; rien ne se télécharge sans toucher.
- [~] 56 : German : le téléchargement est fini en moins d'une seconde (1,5 Mo, Wi-Fi) : la barre n'a pas pu être vue ; German dans « Downloaded » avec ⋮, et la ligne des réglages dit « French, English, German ».
- [~] 57 : Sanskrit (12 Mo) fini en moins d'une seconde aussi : ni la croix ni le retour aux réglages pendant la barre n'ont pu être essayés à la main (le récepteur de debug `ocr-download` avec `cancel-after` le permet, non fait). Sanskrit supprimé ensuite par ⋮ › Delete.
- [x] 58 : mode avion, Spanish : icône rouge, « Download failed. Check the connection, then try again. », « Try again » ; en bas « Spanish could not be downloaded » et « Try again » ; Wi-Fi rétabli, « Try again » : Spanish se télécharge.
- [x] 59 : avec German installé, image allemande + « Crop › Whole image › Apply » : « Rechnung Nr. 2026-117 / Die Straßenbahn fährt um acht Uhr. / Größere Fußgänger grüßen höflich. … » avec ä, ö, ü, ß ; recherche « Straßenbahn » trouvée. Sans « Whole image », la page détectée est déformée et la lecture est mauvaise (voir Q1).
- [x] 60 : German › ⋮ › Delete : plus dans « Downloaded », la ligne des réglages ne le nomme plus (Spanish aussi supprimé).
- [x] 61 : l'écran des langues et la barre du bas lisibles en sombre ; message du bas (snackbar) lisible.
- [~] 104 (partie téléphone) : « Hide » sur « Bail essai 09 » : plus dans Documents ni dans la recherche ; dans Hidden notes › Documents (code de l'écran), avec « Carnet de santé de Moka » et « New document » ; l'éditeur du document masqué a le drapeau `SECURE` (pas d'aperçu des récents) ; « Unhide » : « 1 note visible again », de retour dans la liste. Scan dans un document masqué non essayé.
- [~] 105 (partie téléphone) : Settings › Export settings : le JSON contient `"documentExportQuality": "high"` ; réimporté (« Import settings ») : la qualité par défaut repasse à High. Partie PC non faite.
- [~] 106 (partie téléphone) : « Back up now… » vers un dossier de Download : un zip de 13 Mo (200 entrées dont 112 images et 85 fichiers). Restauration sur le PC non faite.
- [~] 107 (version téléphone seul) : « Essai13-mixte » supprimé pour de bon, puis « Restore a backup… » avec le zip du téléphone et « Check for duplicates » : « Essai13-mixte » revient (5 pages) et la recherche « Zanzibar » le trouve, aucun autre document n'est ajouté en double. Sauvegarde du PC non essayée.

**Tour d'essai 2** (2026-11-28, Pixel 7, app en anglais, thème sombre, commit `6951dec3`). Ce qui change par rapport au tour 1 (les lignes ci-dessus restent l'historique) :

- [x] 15 : la revue est aussi atteinte par la caméra (trois photos de l'obscurité, « Finish · 3 » : « 1 / 3 », page en grand, Left / Right / Crop / Color / Delete, bande, « Scan again », « Done »).
- [~] 12 : la torche : la requête de la caméra passe de `flash.mode OFF` à `TORCH` puis revient (`dumpsys media.camera`), le libellé suit (« Turn on / off the torch ») ; la lumière elle-même n'a pas été vue.
- [~] 14 : le déclencheur, la vignette dans la bande, « Finish · 1 », puis « Finish · 3 » : vus avec des photos de l'obscurité (téléphone posé). Le cadre « Page detected », la roue sur la vignette (traitement trop rapide pour la capture) et la page redressée d'une vraie feuille restent à la caméra.
- [x] 22 : « + » › « Scan again » : caméra par-dessus la revue, une photo, « Finish · 1 » : la revue revient sur la nouvelle page (« 4 / 4 ») ; « Scan again » puis Retour : la revue ; « Done » : le document, quatre pages.
- [~] 23 : « 2 · reading the text » vu sous une tuile, « Text: 0 pages of 2 », « Cancel » et la barre ; « N · processing… » toujours trop rapide pour être attrapé.
- [~] 27 : photo puis fermeture aussitôt (×) : la page est dans le document (« 1 / 5 »), « Text: 0 pages of 1 » puis lue ; une photo d'une surface sans feuille (obscurité) devient une page entière. « processing… » non attrapé.
- [x] 30 : suppression pendant la lecture : PDF de 60 pages importé, lecture à « 8 pages of 60 », « Delete » › « Delete the whole PDF » : l'éditeur passe à « No pages », la lecture s'arrête, aucun plantage (le texte tapé pendant la lecture est gardé : tour 1).
- [~] 33 : par la galerie, `essai13-quittance.jpg` : revue « 1 / 1 » droite ; la recherche « Quittance » trouve un document qui la contient (page 4) ; « processing… » non vu (voir A12 pour la carte).
- [x] 39 : app Fichiers, `Download/essai-notes-13/`, appui long sur `essai13-quittance.jpg`, Partager : la feuille propose « Notes » et « Notes document » ; ce dernier ouvre un nouveau document, la revue « 1 / 1 », titre « essai13-quittance.jpg » (voir A14).
- [~] 40 : trois fichiers (PDF, image, texte) envoyés par le récepteur de debug : toast « 1 file left out: a document takes images and PDFs », document « a.pdf · pages 1 to 2 » puis l'image, dans l'ordre (voir A13 pour la tuile du PDF dans la revue). Le partage d'un PDF vers « Notes » (note) n'a pas été essayé.
- [x] 42 : PDF de 60 pages sans texte, lu en une dizaine de secondes (« 60 pages · English · French ») ; « Hippocampe42 » trouve le document (voir A12 pour la carte).
- [x] 46 : « Open with another app » sur le PDF ouvre GrapheneOS PDF Viewer ; un appui long sur un mot du PDF le sélectionne (« Copy », « Share », « Select all »), donc le texte invisible est en place ; ce lecteur n'a pas de recherche. Une première ouverture a dit « Error encountered while opening file » (une fois, juste après un changement de format ; trois essais suivants sans erreur).
- [x] 48 : une page, « JPEG images » : « Open with another app » ouvre la galerie du système (`com.android.gallery3d`) sur l'image.
- [x] 51 : le second export du même nom donne `Document (1).md` / `Document (1).pdf` ; ⋮ › Export… › MD de l'éditeur : fait (A6) ; sélection d'un document au PDF factice : A8.
- [~] 56, 57 : inchangés : le téléchargement (1,5 Mo, 12 Mo) finit en moins d'une seconde sur ce Wi-Fi, ni la barre ni la croix ne peuvent se toucher à la main.
- [~] 104 (partie téléphone) : « Hide » d'un document puis Réglages › « Hidden notes » (déverrouillage de l'écran) : l'écran des notes masquées est `FLAG_SECURE` (capture noire, `uiautomator dump` refusé), un scan dans un document masqué ne peut donc pas être regardé par un agent ; document remis en ordre ensuite (supprimé).
- [~] 45, 105, 106, 107 : inchangés (pas de Gmail ni de Drive, pas de PC).

**Tour d'essai 3** (2026-11-28, Pixel 7, app en anglais, thème sombre, commit `1b817c41`, dernier commit de code `29703ca5`). Seuls les points touchés par les tours de correction 2 et 3 sont refaits ; les `[~]` impossibles pour un agent (torche, écran `FLAG_SECURE`, lecture trop rapide, Gmail, Drive, PC) ne sont pas refaits.

- [x] 39 : app Fichiers, `Download/essai-notes-13/`, appui long › Partager : une image vers « Notes document » (revue titrée sans extension, un document d'une page, texte vide) ; un PDF vers « Notes document » (bloc « essai13-texte.pdf · pages 1 to 2 », texte vide) ; voir A14, A15.
- [x] 40 : une image et un PDF envoyés ensemble par le récepteur de debug : la revue (pastille « PDF » d'une ligne, voir A13), « Done » : le bloc du PDF puis la page de l'image ; le partage d'un PDF (et d'une image, et d'un fichier texte) vers « Notes » (note) est fait aussi : fichier joint, corps vide pour l'image et le PDF, texte du fichier dans le corps pour le fichier texte (voir A15). Un partage de texte seul vers un document : voir A16.
- [x] 9, 24 : recherche de la liste « Montant » puis « Pamplemousse » sur un document sans titre : la carte montre l'extrait de la bonne page, mot surligné (A12) ; le document ouvert depuis la recherche montre « Page 4 » et le mot, clavier ouvert (A11) ; recherche de la barre dans l'éditeur (« Ligne12 ») : `1/1`, surligné et visible.
- [x] 45 (partie partage) : icône « partager » › « Share » : la feuille de partage propose « Essai.pdf » avec « Notes » et « Notes document » ; « Notes document » ouvre un document (bloc « Essai.pdf · pages 1 to 3 »). Gmail et Drive restent hors de ce téléphone.
- Non-régression : cartes de la liste Documents (page 1 d'un PDF, d'une image, document sans titre « Document » dessiné par le récepteur de debug, document avec texte seul : tous lisibles, badges de pages), titres d'un fichier partagé (A14), revue d'un PDF partagé (A13), écran Export (nom « essai13-quittance.pdf »), recherche de la liste et de l'éditeur : rien d'anormal sauf A16.

## Anomalies

<!-- rempli par les tours : « A1 · point 14 · importante · ouverte : titre » puis les détails ; statuts : ouverte, corrigée (commit),
vérifiée, pas un défaut (raison), question -->

**A1 · point 4 · mineure · vérifiée (tour d'essai 2, `6951dec3`) (`40adde62`) : la page zoomée de la visionneuse recouvre le titre de la barre du haut**
- Reproduire : ouvrir un document, toucher une page (« Page N of M »), double toucher sur la page (`adb -s $PIXEL7_SERIAL shell input tap 540 1000` deux fois).
- Attendu : la page zoomée reste dans sa zone, sous la barre (« Page 2 of 7 », flèche de retour, partage).
- Observé : la page agrandie dépasse vers le haut et cache la moitié basse du titre et de la flèche de retour (elle est coupée en bas par les outils, pas en haut). Captures : `s10.png`, `s10d.png` (scratchpad de l'agent).
- Correction (tour 1) : le `HorizontalPager` de la page ouverte et celui de la revue coupent ce qui dépasse (`clipToBounds`). Test `DocumentEditorScreenshotTest.aZoomedPageStaysUnderTheBar` (double toucher, pixels de la barre comparés) : rouge avant, vert après.
- Revérifié (tour d'essai 2) : « Bail essai 09 », une page, double toucher : la page zoomée reste sous « Page 1 of 7 », la flèche et le bouton partager restent visibles ; second double toucher : retour. Captures `a1_1.png`.

**A2 · point 9 · mineure · vérifiée (tour d'essai 2, `6951dec3`) (`983055d6`, Q3 répondue) : la recherche dans le document ne compte ni ne surligne le texte reconnu**
- Reproduire : liste Documents, rechercher « location », ouvrir « Bail essai 09 » (le texte reconnu est déplié et contient « Bail de location page 1 »).
- Attendu : la barre de recherche de l'éditeur compte et surligne les occurrences, ou, si le texte reconnu est volontairement hors de la recherche de l'éditeur, que le texte déplié ne laisse pas croire le contraire.
- Observé : compteur « 0 », flèches grisées, aucun surlignage ; même chose avec « Pamplemousse » (mot lu sur une page) et « bail » (présent dans le texte reconnu de « Bail de l'appartement »). Le titre n'est pas compté non plus (comme dans une note ?). La carte de résultat, elle, surligne l'extrait. Captures : `s26c.png`.
- Correction (tour 1, réponse Q3) : la recherche de la barre compte et surligne aussi le texte reconnu, après les résultats du texte du document ; la section se déplie dès qu'elle contient les mots, le résultat choisi y est surligné en plein et l'éditeur défile jusqu'à lui. Le titre reste hors de la recherche, comme dans une note. Test `DocumentEditorTest` « the search of a document finds the text read from its pages » : rouge avant (`1/1` au lieu de `1/3`), vert après ; images `10_search_in_pages_*`.
- Revérifié (tour d'essai 2) : « location » dans « Bail essai 09 » : `1/7`, la section se déplie, les sept occurrences sont surlignées, la flèche du bas passe de 1/7 à 7/7 et le surlignage plein suit ; « page 1 » donne `1/2`, « bail » `1/7` (le titre n'est pas compté) ; « Montant » (page 4 d'un document de quatre pages) : `1/1` et surligné. Une réserve, voir A11 (clavier ouvert qui cache le résultat). Captures `a2_0.png`, `a2_1.png`, `r2.png`.

**A3 · points 4 et 10 · mineure · vérifiée (tour d'essai 2, `6951dec3`) (`5d828f47`) : le clavier reste ouvert par-dessus la visionneuse d'une page et par-dessus la caméra**
- Reproduire : ouvrir un document, toucher « Text » (le clavier apparaît), puis toucher une page de la bande (`input tap 300 600`) : la visionneuse s'ouvre avec le clavier toujours là, la page réduite à une petite vignette. Même chose pour « Scan » depuis l'éditeur d'un document vide quand le clavier est ouvert (caméra sombre avec le clavier dessus).
- Attendu : le clavier se ferme quand l'écran plein de la visionneuse ou de la caméra s'ouvre.
- Observé : clavier présent. Captures : `s69c.png`, `s34.png`.
- Correction (tour 1) : le clavier se ferme à l'ouverture de la page, de la caméra, de la revue et du recadrage (`hideKeyboardUnder`). Test `DocumentReviewTest.theKeyboardClosesWhenAPageOrTheCameraOpens` : rouge avant (page, puis caméra avec la seule page corrigée), vert après.
- Revérifié (tour d'essai 2) : clavier ouvert dans le texte du document, toucher une page de la bande : visionneuse sans clavier (`mInputShown=false`) ; éditeur vide, clavier ouvert, « Scan » : caméra sans clavier. Captures `a3_2.png`, `n3.png`.

**A4 · point 18 · mineure · vérifiée (tour d'essai 2, `6951dec3`) (`fafdbd49`, images `3d52e2b4`) : la croix de la loupe du recadrage est invisible sur une page blanche**
- Reproduire : « Crop » sur une page claire (photo de loyer), tenir un coin du cadre (`input motionevent DOWN` sur un rond puis `MOVE`).
- Attendu (M3 B, point 18) : « la loupe dans le coin opposé avec la croix sur le coin tenu ».
- Observé : la loupe est au bon endroit et suit ; la croix est blanche, donc invisible sur du papier blanc (on ne voit que les traits verts du cadre). Capture : `s42c.png`.
- Correction (tour 1) : croix blanche de 1,5 dp sur un contour sombre de 3,5 dp (`drawReticle`). Test `LoupeReticleTest` (sur blanc : rouge avant, vert après ; sur noir : vert) ; images `CropScreenScreenshotTest/02_corner_held_*` refaites.
- Revérifié (tour d'essai 2) : « Crop » sur la quittance (page blanche), coin haut gauche tenu avec `input motionevent` : la loupe est dans le coin opposé et la croix noire cernée de blanc se voit sur le papier. Capture `l2.png`.

**A5 · point 31 · mineure · pas un défaut (comportement de l'éditeur des notes, voir plus bas) : un document vide reste dans la liste quand le processus est tué avec l'éditeur « No pages » ouvert**
- Reproduire : « New document » › Scan, refuser/fermer la caméra (éditeur « No pages »), puis `adb -s $PIXEL7_SERIAL shell am force-stop com.klaver.notes`, relancer.
- Attendu : aucun document gardé (comme avec Retour).
- Observé : une carte « Empty note » (0 page) reste dans la liste. Avec Retour, rien ne reste (vérifié deux fois).
- Classement (tour 1) : **pas un défaut** du chantier. L'éditeur des notes crée toute nouvelle note dans la base à son ouverture (`EditActivity.createsNoteInDatabase`, `setState(createInDb = true)`), pour la retrouver après la mort du processus ; seule la fermeture (`checkSave`) supprime une note restée vide. Essayé sur le Pixel 7 : une nouvelle **note** vide (`EditNoteActivity` sans extra) puis `am force-stop` laisse aussi une note vide (39 → 40 notes). Un document fait comme une note et une liste. Une amélioration commune (nettoyer au démarrage les notes vides créées par un éditeur tué) touche l'éditeur des trois types : proposée à la revue finale (22), voir « Choix à vérifier ».

**A6 · points 43 et 47 · mineure · vérifiée (tour d'essai 2, `6951dec3`) (`b1390010`) : le nom d'un document sans titre n'est pas le même dans l'écran Export, dans « Save » et dans l'export de la sélection**
- Reproduire : un document sans titre, icône « partager » : l'en-tête dit « New document », le champ « File name » montre « Document » en gris, « Share » envoie « Document.pdf », JPEG donne « Document - 01.jpg ». « Save » (PDF) propose « .pdf » (nom vide). La sélection de la liste › Export › MD écrit « Note.md » et « Note.pdf ».
- Attendu : un seul nom par défaut, et jamais « .pdf » seul.
- Observé : trois noms différents (« Document », « Note », rien). Captures : `s77.png`, sélecteur de fichiers (`dump` : champ `.pdf`).
- Correction (tour 1) : « Document » partout pour un document sans titre (`document_file_name`) : champ, partager, ouvrir, enregistrer, JPEG, exports de la liste et du menu ⋮ (`Document.md`, `Document.pdf`) ; une note reste « Note ». L'en-tête de l'écran garde « Nouveau document » (comme la caméra et la revue). Tests `DocumentExportScreenTest.aDocumentWithoutTitleHasOneNameEverywhere` (rouge avant : `.pdf`), `DocumentPdfExportTest.aDocumentWithoutTitleIsNamedDocument` et `theExportPdfOfADocumentWithoutTitleIsNamedDocument` (rouges avant : `Note.*`) ; verts après.
- Revérifié (tour d'essai 2) : écran « Export » d'un document sans titre : en-tête « New document », champ « Document », « Document.pdf » ; « Save » propose « Document.pdf » ; ⋮ › Export… › MD du même document : `Document (1).md` et `Document (1).pdf` (« (1) » parce que `Document.pdf` existait déjà). Captures `x1.png`, `x2.png`.

**A7 · point 52 · mineure · vérifiée (tour d'essai 2, `6951dec3`) (`b1390010`) : l'export PDF d'un document à page illisible dit « Something went wrong » et laisse un fichier vide, par deux chemins sur trois**
- Reproduire : un document dont une page est illisible (« Essai 21b B », fait avec le récepteur de debug : PDF factice). Chemin 1 (ok) : icône « partager » › Export › Save : toast « A page could not be read: nothing was exported », rien d'écrit. Chemin 2 : ⋮ › « Export… » › PDF › Save dans le sélecteur. Chemin 3 : liste, sélection › Export › PDF.
- Attendu : le message « A page could not be read: nothing was exported » et aucun fichier.
- Observé (chemins 2 et 3) : toast « Something went wrong. Please try again. » et un fichier « Essai 21b B.pdf » de 0 octet dans le dossier choisi. `logcat` : `UnreadablePageException` (« A page can't be read ») dans `ExportExtensions` : l'exception existe, seul `EditDocumentActivity.runExport` la traite.
- Correction (tour 1) : l'échec du PDF d'un document porte le message de l'écran « Exporter » (`DocumentPdfFailure`, `pdfExportFailureMessage` : page illisible, pages pas reçues, aucune page) et le fichier créé par le sélecteur est effacé (`deleteOnFailure`) ; plusieurs notes vers un dossier : les PDF laissés de côté sont comptés et dits (`document_pdfs_not_made`). Tests `DocumentPdfExportFailureTest` (menu ⋮, sélection, dossier) : rouges avant (message, puis fichier laissé avec le seul message corrigé), verts après.
- Revérifié (tour d'essai 2) sur « Export essai 15 » (PDF factice) : ⋮ › Export… › PDF › Save : toast « A page could not be read: nothing was exported », aucun fichier créé ; liste, sélection › Export › PDF : même message, aucun fichier. Captures `t2c.png` (menu), `z3.png` et `t2.png` (sélection).

**A8 · point 51 · mineure · vérifiée (tour d'essai 2, `6951dec3`) (`b1390010`) : le toast « The PDF of 1 document could not be made… » est tronqué et recouvre le message d'export**
- Reproduire : exporter en Markdown un document dont le PDF ne peut pas se faire (« Essai 21b B »).
- Observé : toast « The PDF of 1 document could not be made: some of its pages are not on thi… » coupé à deux lignes, posé par-dessus le snackbar « Exported 1 Note to… ». Capture : `s95c.png`.
- Correction (tour 1) : un seul snackbar dit l'export puis les PDF laissés de côté, jusqu'à 6 lignes (`showExportedSnackbar`), sans toast. Test `DocumentPdfExportFailureTest.theMarkdownOfADocumentWithoutItsPdfSaysBothInOneSnackbar` : rouge avant (toast), vert après.
- Revérifié (tour d'essai 2) : sélection › Export › MD vers `essai-notes-13` : un seul snackbar sur quatre lignes (« Exported 1 Note to … The PDF of 1 document could not be made: some of its pages are not on this phone yet, or cannot be read »), pas de toast ; `Export essai 15.md` écrit. Captures `t2.png`, `z3.png`.

**A9 · points 33 et 59 · mineure · vérifiée (tour d'essai 2, `6951dec3`) (`07895ce8`, Q1 répondue) : une image importée dont la page remplit toute la photo est traitée comme une photo de caméra, et la page détectée la déforme**
- Reproduire : « Images from the gallery » › `seite-deutsch.jpg` (page droite, texte noir sur blanc, aucune bordure) › « Done » sans toucher à « Crop ».
- Correction (tour 1, réponse Q1) : pour une image importée, le cadre n'est gardé que s'il est sûr : trouvé comme FairScan le fait pour un import (`Mode.IMPORT`), au plus 85 % de l'image, la segmentation sûre dedans (≥ 0,8) et dehors (≤ 0,2), et au moins 60 % de son contour sur des bords de l'image ; sinon l'image entière (`importedPageQuad`, `scan-core/…/ImportedPage.kt`). Mesuré sur le Pixel 7 avec le vrai modèle : `seite-deutsch.jpg` donnait un cadre « sûr » pour la segmentation (0,92 dedans, 0,004 dehors, 17 % de l'image) mais à 22 % sur des bords (quittance : 13 %), contre 84 et 91 % pour les photos d'une feuille sur une table (`scan-core/src/fixtures/scan/`, cadre gardé). La caméra garde son cadre comme avant. Tests `PageCaptureTest` (`anImportedPage…` : rouges avant, verts après ; le critère des bords retiré, le test de la page sans bordure repasse au rouge) et `DocumentImportTest.anImageImportedIsProcessedAsAnImportAndAPhotoOfTheCameraAsAPhoto` (rouge avant, vert après).
- Observé : le cadre détecté entoure les lignes de texte (premières lettres coupées, titre coupé), la page est redressée de travers (lignes inclinées) et la lecture est mauvaise (« Die Straßenbahn fahrt um zent UN », même avec German installé). Avec « Crop › Whole image › Apply » : lecture parfaite. C'est le comportement décrit en 13 (une image est traitée comme une photo de la caméra) et la liste de 21 le prévoit (« Whole image puis Apply »). Question : faut-il, pour un import, proposer l'image entière quand aucune feuille n'est détectée avec confiance ? Captures : `s91c.png`, `s92c.png`.
- Revérifié (tour d'essai 2) : `seite-deutsch.jpg` et `essai13-quittance.jpg` (galerie ou partage depuis l'app Fichiers) : la revue montre la page entière et droite, sans « Crop » ; `fairscan-img01.jpg` (photo d'une feuille sur un parquet, poussée dans `Download/`, retirée ensuite) : la feuille est trouvée, redressée et recadrée. Captures `i1.png`, `k1.png`, `k2.png`.

**A10 · points 9 et 22 · mineure · vérifiée (tour d'essai 2, `6951dec3`) (`5a4cb3dd`, Q2 répondue) : une page en paysage est rognée au centre dans la bande de l'éditeur**
- Reproduire : importer une image en paysage, « Done » : la tuile portrait de la bande montre le milieu de la page (« ricité » pour « Facture d'électricité »).
- Observé : l'image remplit la tuile (recadrée au centre), on ne voit jamais la page entière dans la bande (seulement en l'ouvrant). Les vignettes de la revue montrent la page entière. Question de design : remplir ou contenir. Capture : `s103c.png`.
- Correction (tour 1, réponse Q2) : une page en paysage est entière dans sa tuile, centrée avec des marges (`PageSheet` : bande de l'éditeur et bande de la revue) ; une page en portrait remplit toujours la tuile depuis son haut. Test `DocumentEditorScreenshotTest.aPageInLandscapeIsWholeInTheBand` (bords rouge et bleu de la page cherchés à l'écran) : rouge avant, vert après ; image `12_landscape_page_light`.
- Revérifié (tour d'essai 2) : `page-paysage.jpg` : la revue et la bande de l'éditeur montrent la page entière, centrée, avec des marges haut et bas ; la carte de la liste garde le haut de la page. Captures `h1.png`, `h2.png`, `m1.png`.

**A11 · points 9 et 24 (suite d'A2) · mineure · vérifiée (tour d'essai 3, `1b817c41`) (`c7751cd6`) : le résultat de la recherche, tout en bas d'un long texte reconnu, est caché par le clavier quand le document s'ouvre depuis une recherche de la liste**
- Reproduire : un document de quatre pages dont la page 3 est un long texte et la page 4 dit « Montant 640 euros » (importer par la galerie `page-paysage.jpg`, `seite-deutsch.jpg`, `fairscan-img01.jpg` — la photo d'une feuille de `scan-core/src/fixtures/scan/`, poussée dans `Download/` — puis `essai13-quittance.jpg`, dans cet ordre ; attendre la fin de la lecture). Liste : rechercher « Montant » (`input text Montant`, Entrée), toucher la carte du document.
- Attendu : le document s'ouvre avec la barre de recherche (« Montant », `1/1`), le texte reconnu déplié et le résultat visible (A2 : « l'éditeur défile jusqu'à lui »).
- Observé (deux essais sur deux) : barre « Montant » `1/1`, texte déplié, mais l'écran montre la fin de la page 3 et le clavier est ouvert : « Page 4 » et « Montant 640 euros » sont derrière le clavier ; il faut fermer le clavier pour voir le surlignage. Quand on ouvre la recherche de l'éditeur à la main (⋮ › Search, taper « Montant »), le résultat est bien visible avec le clavier ouvert. Captures `r1.png`, `r2.png`, `r6.png`, `r4.png` (cas qui marche).
- Piste : le défilement est calculé avant que le clavier réduise la zone visible, quand l'éditeur est ouvert avec le mot déjà saisi (`PageTextSearch` / défilement de `EditDocumentActivity`).
- Correction (tour de correction 2) : cause confirmée. Le résultat est à la fin du texte : l'éditeur défile aussi loin qu'il peut (le bas du document en bas de l'écran), puis le clavier de la recherche s'ouvre et réduit l'écran par le bas ; le défilement encore dû n'était refait que quand la section du texte changeait de taille. Il l'est maintenant aussi quand l'éditeur change de hauteur (`binding.ScrollView.addOnLayoutChangeListener`), et oublié dès que l'utilisateur touche l'écran (sinon un clavier ouvert ou fermé plus tard ramènerait au résultat). Test `DocumentEditorTest` « opened from a search, the result at the end of the pages stays in view when the keyboard opens » (clavier simulé par le rembourrage de la barre du bas, comme les insets le font) : rouge avant, vert après ; rouge de nouveau sans chacune des deux parties.
- Vérifié à l'écran (Pixel 7, `installDebug` du code de `4915207b`) : document de quatre pages fait par le récepteur de debug (page 3 : 60 lignes, page 4 : « Quittance Montant 640 euros »), recherche « Montant » de la liste, toucher la carte : clavier ouvert, « Page 4 » et « Montant » surligné visibles au-dessus de la barre d'outils (avant la correction, même geste : la fin de la page 3 et le clavier). Captures `a11_r1.png` (avant), `a11_after.png`.
- Revérifié (tour d'essai 3) : document de quatre pages sans titre fait par le récepteur de debug (page 3 : 60 « lignes » de texte long, page 4 : « Quittance Montant 640 euros »), liste Documents, recherche « Montant » (clavier ouvert), toucher la carte : barre « Montant » `1/1`, texte reconnu déplié, « Page 4 » et « Montant » surligné visibles au-dessus de la barre d'outils, clavier ouvert (`mInputShown=true`). Dans la barre de l'éditeur, « Ligne12 » (page 3) : `1/1`, résultat surligné et visible. Captures `l1.png`, `l2.png`.

**A12 · points 9, 24 et 42 · mineure · vérifiée (tour d'essai 3, `1b817c41`) (`f3b89af4`) : la carte d'un document sans titre ni texte, trouvé par un mot d'une page, montre le début de la page 1, sans l'extrait de la page trouvée ni surlignage**
- Reproduire : le même document de quatre pages, sans titre. Liste, rechercher « Montant » (mot seulement sur la page 4) ; puis « Pamplemousse » (mot de la page 1). Avec le PDF de 60 pages sans titre : « Hippocampe42 » (mot de la page 42 ; la page 1 dit « Hippocampe10 »).
- Attendu (`docs/agent/documents-scan.md`, carte : « une recherche trouvée dans une page montre l'extrait de cette page, mot surligné »), comme « location » sur « Bail essai 09 » (titre et texte : extrait surligné, vu) et « Quittance » sur « Export essai 15b » (extrait « Quittance Zanzibar page 1 » surligné).
- Observé : la carte du document sans titre montre toujours le même texte gris (début de la page 1 : « Facture d électricité … Pamplemousse », ou « Rapport annuel, page 10 … Hippocampel0 »), sans surlignage, même quand le mot est dans ce texte (« Pamplemousse »). Après `am force-stop` et relance : pareil. Captures `q1.png`, `q3.png`, `q5.png`, `q6.png`, `h42.png`.
- Piste : `BaseNoteVH.bindDocument` (retour anticipé quand le corps est vide ?) ou `DocumentCardTexts.read` (texte de la page qui contient le mot) pour une carte sans titre.
- Correction (tour de correction 2) : la carte n'était pas refaite. La recherche s'ouvre sur toutes les notes : la carte d'un document sans titre, en haut de la liste, est liée avec un mot vide (début de la page 1) ; le mot tapé ensuite ne refaisait que les cartes dont le titre, le texte, les étiquettes ou les éléments le contiennent (`BaseNoteAdapter.matchesKeyword`), jamais le texte des pages. « Bail essai 09 » marchait parce que sa carte, plus bas, n'avait pas encore été liée. Deux parties : (1) la carte d'un document qui a des pages est refaite à chaque mot ; (2) les cartes suivent le mot des résultats même quand il donne la même liste (`SearchResult.keyword`, suivi par `SearchFragment`), que le `StateFlow` des résultats ne redonne pas (« Montant » puis « Pamplemousse » sur le même document seul trouvé). Test `DocumentsTabTest` « the card of a document without title nor text found by a word of a page shows it highlighted » : rouge avant, vert après ; rouge de nouveau sans chacune des deux parties.
- Vérifié à l'écran : recherche « Montant » de la liste : la carte du document sans titre montre « Quittance Montant 640 euros », « Montant » surligné ; mot allongé en « Montant 640 euros » (mêmes résultats) : le surlignage suit. Captures `a12_after_crop.png`, `a12_same_crop.png`.
- Revérifié (tour d'essai 3) : même document sans titre, recherche de la liste « Montant » : la carte montre « Quittance **Montant** 640 euros » surligné ; puis, mot changé en « Pamplemousse » (même document seul trouvé) : « **Pamplemousse** page 1 » surligné ; retour à « Montant » : de nouveau l'extrait de la page 4. Un document titré (« Essai », trois pages) : titre et extrait « Montant 640 euros » surligné. Captures `k2.png`, `k3.png`, `m4.png`. Le cas du PDF de 60 pages (« Hippocampe42 ») n'a pas été refait : la carte suit la même règle.

**A13 · point 40 (revue d'un PDF partagé) · mineure · vérifiée (tour d'essai 3, `1b817c41`) (`da5a1531`) : la tuile d'un PDF dans la bande de la revue affiche « PD / F » en énorme sur deux lignes**
- Reproduire : une seule commande envoie un PDF et une image à `EditDocumentActivity` (récepteur de debug, `--es do share --es uris '$P/a.pdf,$P/b.jpg' --es type '*/*'`, avec les fichiers dans `cache/exported`, voir `docs/agent/documents-scan.md` § 13), la revue s'ouvre.
- Attendu : la pastille « PDF » petite, en haut à gauche de la tuile, comme dans la bande de l'éditeur (vue juste après « Done »).
- Observé : dans la bande de la revue, la tuile de la première page du PDF porte une pastille rouge « PD » / « F » qui couvre la moitié de la vignette (120 dp de large). Captures `s3.png`, `s3z.png`.
- Piste : `DocumentPagesUi.kt` (pastille « PDF », autour de la ligne 498) réutilisée avec la taille de la grande bande.
- Correction (tour de correction 2) : la tuile de la bande de la revue fait 46 dp ; la pastille de l'éditeur (marge 8 dp, 6 dp de chaque côté du texte) n'y tenait pas et passait sur deux lignes. Sous 72 dp, `PageSheet` prend une pastille plus petite (texte de 9 sp, marges de 3 dp), jamais coupée (`maxLines = 1`, `softWrap = false`). Test `PdfBadgeTest` (pastilles d'une tuile de 120 dp et d'une de 46 dp, bornes lues dans la sémantique) : rouge avant (83 px de haut contre 39, deux lignes), vert après ; images `ScanReviewScreenshotTest/04_review_pdf_*`.
- Vérifié à l'écran : PDF (`essai13-texte.pdf`) et image partagés ensemble par le récepteur de debug : dans la bande de la revue, la tuile du PDF porte une petite pastille « PDF » sur une ligne, en haut à gauche. Capture `a13_after.png`.
- Revérifié (tour d'essai 3) : `essai13-texte.pdf` et `essai13-quittance.jpg` envoyés ensemble par le récepteur de debug (`share`) : la revue montre la tuile du PDF avec une petite pastille « PDF » sur une ligne, en haut à gauche, la vignette de l'image à côté ; « Done » : l'éditeur, bloc « a.pdf · pages 1 to 2 » puis la page de l'image (« 1 / 3 »). Captures `m1.png`, `m2.png`.

**A14 · points 39 et 43 · mineure · vérifiée (tour d'essai 3, `1b817c41`) (`4915207b`, Q4 répondue) : un fichier partagé à l'app donne un document dont le titre garde l'extension (« essai13-quittance.jpg »), et l'export propose « essai13-quittance.jpg.pdf »**
- Reproduire : app Fichiers, `Download/essai-notes-13/`, appui long sur `essai13-quittance.jpg`, Partager › « Notes document », « Done », icône « partager ».
- Observé : titre du document « essai13-quittance.jpg » ; écran Export : champ « essai13-quittance.jpg », nom proposé « essai13-quittance.jpg.pdf ». Un PDF partagé donne sans doute « nom.pdf » puis « nom.pdf.pdf ». Captures `sh2.png`, `dd1.png`.
- Question de design (voir Q4) : retirer l'extension du titre (et du nom de fichier proposé) ?
- Correction (tour de correction 2, réponse Q4) : l'app Fichiers donne le fichier aussi en `data` de l'intent `SEND` (vu dans `dumpsys activity activities` : `dat=content://…`), dont le nom fait le titre (`generateBaseNote`). Une règle commune de `:shared`, `documentTitleOf` : le titre d'un document fait d'un fichier perd l'extension d'une image ou d'un PDF (pdf, jpg, jpeg, jpe, png, webp, gif, bmp, heic, heif, avif, tif, tiff) ; tout autre texte reste tel quel (« Contrat v2.0 », « notes.txt », « .pdf »). Android : `EditDocumentActivity.handleSharedNote` ; PC : `MainModel.importDocument`, qui ôtait déjà toute extension (`nameWithoutExtension`) et prend maintenant la même règle. Tests : `DocumentImportEditorTest.aFileSharedTitlesTheDocumentWithoutItsExtension` (image et PDF partagés, sujet qui n'est pas un nom de fichier) : rouge avant (« essai13-quittance.jpg »), vert après ; `DocumentTitleTest` (`:shared`) ; côté PC, `DocumentsModelTest.importMakesADocumentTitledAfterTheFirstFileAndOpensIt` (« facture-eau.png » donne « facture-eau ») reste vert (le PC n'avait pas le défaut, pas de rouge possible).
- Vérifié à l'écran : app Fichiers, `Download/essai-notes-13/`, appui long sur `essai13-quittance.jpg`, Partager › « Notes document » : revue titrée « essai13-quittance », éditeur « essai13-quittance », écran « Export » : champ « essai13-quittance », nom « essai13-quittance.pdf ». Captures `a14_review.png`, `a14_export_small.png`. Ce geste a montré A15.
- Revérifié (tour d'essai 3) : app Fichiers, `essai13-quittance.jpg` › Partager › « Notes document » : revue titrée « essai13-quittance » ; « Done » : éditeur titré « essai13-quittance » ; écran Export : champ « essai13-quittance », nom proposé « essai13-quittance.pdf ». `essai13-texte.pdf` › « Notes document » : éditeur titré « essai13-texte » (sans le « .pdf » ; le bloc garde « essai13-texte.pdf · pages 1 to 2 »). Un document fait par « Share » du menu de l'éditeur puis « Notes document » (`Essai.pdf`) : bloc « Essai.pdf · pages 1 to 3 », titre « Essai ». Captures `g2.png`, `g3.png`, `g4.png`, `h4.png`, `o2.png`.

**A15 · point 39 · importante · vérifiée (tour d'essai 3, `1b817c41`) (`29703ca5`) : un fichier partagé depuis l'app Fichiers met ses octets dans le texte du document**
- Reproduire : app Fichiers (`am start -a android.intent.action.VIEW -d content://com.android.externalstorage.documents/root/primary`), `Download/essai-notes-13/`, appui long sur `essai13-quittance.jpg`, icône Partager, « Notes document », « Done ».
- Attendu : un document d'une page, sans texte (le texte du document est celui du partage, `EXTRA_TEXT`, ici aucun).
- Observé (tour de correction 2, avec la correction d'A14 ; sans doute aussi avant) : le texte du document est rempli des octets du JPEG, lus comme du texte (« ����JFIF… », plusieurs écrans). Capture `a14_editor.png`.
- Cause trouvée : l'app Fichiers envoie `SEND` avec le fichier en `EXTRA_STREAM` **et** en `data` (`dat=content://…`). `Intent.generateBaseNote` (`ModelExtensions.kt`) lit `data` comme le fichier texte ouvert avec l'app (`readTextUpToNoteLimit`) et le met dans le corps ; il en tire aussi le titre. Pour une note (`EditNoteActivity`, cible « Notes »), même geste à vérifier : sans doute le même texte illisible. Pas corrigé dans ce tour (hors des anomalies confiées) : piste, ne lire `data` comme texte que pour `ACTION_VIEW` / `ACTION_EDIT` (fichier ouvert avec l'app), pas pour `SEND` / `SEND_MULTIPLE` dont les fichiers sont dans `EXTRA_STREAM` ; garder son nom pour le titre. Test : un `SEND` avec `data` et `EXTRA_STREAM` vers `EditDocumentActivity` (et vers `EditNoteActivity`), corps vide attendu.
- Cible « Notes » (note) : même défaut, vu avant la correction par le test (corps rempli des octets du JPEG et du PDF). Un fichier texte partagé depuis Fichiers vers « Notes » donne, avant comme après, une note titrée du nom du fichier, le fichier en pièce jointe et son texte dans le corps (vu sur le Pixel 7 avant la correction : `dat=content://…essai21b-texte.txt typ=text/plain`) : ce comportement est gardé.
- Correction (tour de correction 3) : `Intent.generateBaseNote` ne lit le `data` d'un `SEND` / `SEND_MULTIPLE` comme texte que si c'est un fichier texte (type du content resolver, sinon celui de l'intent : `text/…`, JSON, XML…, `isTextMimeType`, sorti de `PlainTextImporter`) ; un `VIEW` (fichier ouvert avec l'app) est lu comme avant ; le nom du `data` fait toujours le titre. Une image ou un PDF partagé n'affiche plus non plus « impossible de lire le fichier » s'il ne se lit pas comme texte. Faux fournisseur de l'app Fichiers pour les tests (`test/FilesAppShare.kt` : `FakeFilesAppProvider`, `filesAppShare`, l'intent tel que `dumpsys` le montre : `SEND`, `data` et `EXTRA_STREAM`, type, clip). Tests `DocumentImportEditorTest.aFileSharedFromTheAppFilesGivesAPageAndNoText` (image et PDF vers « Notes document ») et `SharedFileNoteTest` « a file shared from the app Files is attached, and only a text file gives its text » (image, PDF et texte vers « Notes ») : rouges avant (octets dans le texte), verts après ; la partie « fichier texte » du second test tombe si la règle ignore tout `data` d'un partage.
- Vérifié à l'écran (Pixel 7, `installDebug` de ce code) : app Fichiers, `essai13-quittance.jpg` › « Notes document » : revue « 1 / 1 », « Done », document « essai13-quittance » d'une page, texte vide (« Text » en gris) ; `essai13-texte.pdf` › « Notes document » : bloc « essai13-texte.pdf · pages 1 to 2 », texte vide ; `essai13-quittance.jpg` › « Notes » : image jointe, corps vide ; `essai13-texte.pdf` › « Notes » : fichier joint, corps vide ; `essai21b-texte.txt` (fichier d'essai poussé dans `Download/essai-notes-21b/`, retiré ensuite ; « Notes document » n'est pas proposé pour un texte) › « Notes » : fichier joint et texte dans le corps, comme avant ; partage d'un texte (`EXTRA_TEXT`, `EXTRA_SUBJECT`) vers « Notes » : titre et texte, comme avant. La base (`dump` du récepteur de debug) le confirme. Captures `a15_doc_image.png`, `a15_doc_pdf.png`, `a15_note_image.png`, `a15_note_pdf.png`, `a15_note_text.png`.
- Revérifié (tour d'essai 3) : fichiers de `Download/essai-notes-13/` (et un `essai21b-texte.txt` poussé puis retiré), app Fichiers, appui long › Partager. **Image** : « Notes document » : un document d'une page, texte « Text » vide (base : corps de 0 caractère, 1 page, aucune pièce jointe) ; « Notes » : une note titrée « essai13-quittance.jpg », image jointe, corps vide (« Note » en gris). **PDF** : « Notes document » : bloc « essai13-texte.pdf · pages 1 to 2 », texte vide, pas de revue ; « Notes » : note titrée « essai13-texte.pdf », fichier joint, corps vide. **Texte** : seul « Notes » est proposé (pas « Notes document »), note titrée « essai21b-texte.txt », fichier joint et texte du fichier dans le corps (comme avant). **Texte simple depuis une autre app** (`am start -a SEND -t text/plain --es EXTRA_TEXT … --es EXTRA_SUBJECT …` sur `EditNoteActivity`) : note « Sujet tour 3 » avec son texte ; même chose vers `EditDocumentActivity` : titre et texte gardés (voir A16 pour le toast). La base confirme : aucun corps rempli d'octets. Captures `g1.png` à `i2.png`, `j1.png`, `j2.png`.

**A16 · point 40 (partage vers « Notes document ») · mineure · corrigée (`c3daf865`) : un partage de texte seul vers un document dit « 1 file left out: a document takes images and PDFs »**
- Reproduire : `adb -s $PIXEL7_SERIAL shell "am start -n com.klaver.notes/.presentation.activity.note.EditDocumentActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Texte partage doc' --es android.intent.extra.SUBJECT 'Sujet doc'"` (ce que fait une autre app qui partage du texte à « Notes document »).
- Attendu : le document est créé avec le sujet pour titre et le texte pour corps, sans message (aucun fichier n'a été partagé), ou un message qui dit que le document ne prend que des images et des PDF.
- Observé : titre et texte sont bien gardés, mais un toast dit « 1 file left out: a document takes images and PDFs » alors qu'il n'y avait aucun fichier. Cause probable : `EditDocumentActivity.configureUI` montre le toast quand `shared.refused > 0 || shared.sources.isEmpty()` (`coerceAtLeast(1)`), donc aussi quand le partage n'a pas de fichier du tout. Comportement de la sous-étape 13 (`00ca2276`), pas une régression de ce chantier ; vu aussi quand le partage est un texte. Capture `j2.png`.
- Correction (tour de correction 4) : `EditDocumentActivity.configureUI` ne montre le toast que si un fichier a été laissé de côté (`shared.refused > 0`), avec le nombre exact ; un partage sans fichier (texte seul) ouvre le document sans message. Test `DocumentImportEditorTest.aTextSharedAloneSaysNoFileWasLeftOut` (titre, texte, aucune page, aucun toast) : rouge avant (un toast), vert après. Documentation : `docs/agent/documents-scan.md` (partage vers l'app).
- Vérifié à l'écran (Pixel 7, `installDebug` de ce code, capture dans le même `adb shell` que le lancement, 0,9 s après) : la commande de « Reproduire » (sujet « Sujet doc A16 ») ouvre le document titré, texte « Texte partage doc », aucun toast ; un partage refusé (`am start … -a SEND -t video/mp4 --eu android.intent.extra.STREAM file:///sdcard/Download/essai-a16.mp4`) montre toujours « 1 file left out: a document takes images and PDFs ». Les deux documents faits supprimés par le récepteur de debug. Captures `a16_text.png`, `a16_video.png`.


## Tours

<!-- « Tour d'essai 1, 2026-11-28, commit testé xxxx : points faits, anomalies ouvertes » ; « Tour de correction 1 : … » -->

- **Tour d'essai 1**, 2026-11-28, commit testé `04de9321` (dernier commit de code : `4f3106be`), Pixel 7, `installDebug` fait. Points téléphone 1 à 61 parcourus (hors caméra : 13, 14, 27) plus la partie téléphone de 104 à 107. Anomalies ouvertes : 10 (A1 à A8 mineures dont A2 et A5 à classer `question` si ce sont des choix ; A9 et A10 `question`).
- **Tour de correction 1**, 2026-11-28 (`opus` / `high`), sur `dc363587`, réponses de l'utilisateur à Q1, Q2, Q3 prises : 9 anomalies `corrigée` (A1 `40adde62`, A2 `983055d6`, A3 `5d828f47`, A4 `fafdbd49` et `3d52e2b4`, A6 A7 A8 `b1390010`, A9 `07895ce8`, A10 `5a4cb3dd`), A5 `pas un défaut`. Chaque correction a son test, rouge avant et vert après. Vérifié vert : `verifyRoborazziDebug` (1 316 tests JVM et images, après une première tentative coupée par un plantage du compilateur JIT du JBR, sans lien), `:scan-core:test`, `assembleDebugAndroidTest`, `:desktop:classes`, `ktfmtCheck`. `installDebug` sur le Pixel 7 et vérification à l'écran de chaque correction (voir « Notes du sous-agent »). Dernier commit de code : `5a4cb3dd`.
- **Tour d'essai 2**, 2026-11-28 (`sonnet` / `high`), commit testé `6951dec3` (dernier commit de code : `5a4cb3dd`), Pixel 7, `installDebug` fait. Les neuf anomalies `corrigée` (A1 à A4, A6 à A10) sont `vérifiée` à l'écran ; deux points `[~]` passent à `[x]` (22, 30) et sept autres avancent (voir « Points vérifiés »). Passage sur les écrans touchés (éditeur, bande, recherche du document et de la liste, revue, recadrage, export, imports galerie, Fichiers, partage) : quatre nouvelles anomalies, toutes mineures : A11, A12, A13 `ouverte`, A14 `question` (Q4).
- **Tour de correction 2**, 2026-11-28 (`opus` / `high`), sur `a24c1ada`, réponse de l'utilisateur à Q4 prise : 4 anomalies `corrigée` (A13 `da5a1531`, A12 `f3b89af4`, A11 `c7751cd6`, A14 `4915207b`), chacune avec son test, rouge avant et vert après (et rouge sans chacune de ses parties pour A11 et A12). Vérifié vert : `verifyRoborazziDebug` (tests JVM et images d'Android), `ktfmtCheck`, `:shared:allTests`, `:desktop:test` (pas d'écran du PC changé). `installDebug` sur le Pixel 7 et vérification à l'écran de chaque correction. Une nouvelle anomalie trouvée en vérifiant A14 : **A15** `ouverte`, importante (octets d'un fichier partagé depuis Fichiers dans le texte du document). Dernier commit de code : `4915207b`.
- **Tour de correction 3**, 2026-11-28 (`opus` / `high`), sur `952d53d9` : A15 `corrigée` (`29703ca5`), cible « Notes » corrigée dans le même commit (même défaut), test rouge avant et vert après des deux côtés. `verifyRoborazziDebug` (1 246 tests JVM et images d'Android) : tout vert sauf six tests de `EditorFileLifecycleFuzzTest`, qui tombent aussi sans ce tour (sur `952d53d9` et déjà sur `a24c1ada`, d'avant le tour 2) : voir « Choix à vérifier » ; `ktfmtCheck` vert. `installDebug` sur le Pixel 7 et vérification à l'écran (image, PDF, texte vers « Notes document » et « Notes »). Dernier commit de code : `29703ca5`.
- **Tour d'essai 3**, 2026-11-28 (`sonnet` / `high`), commit testé `1b817c41` (dernier commit de code : `29703ca5`), Pixel 7, `installDebug` fait. Les cinq anomalies `corrigée` (A11 à A15) sont `vérifiées` à l'écran ; points 39 et 40 passés à `[x]`, 9, 24 et 45 (partage) confirmés ; passage de non-régression sur la recherche (liste et éditeur), les cartes, la revue d'un PDF partagé, les titres d'un fichier partagé et le partage. Une nouvelle anomalie, mineure : A16 `ouverte` (toast « 1 file left out » pour un partage de texte seul vers un document, comportement de la sous-étape 13).
- **Tour de correction 4**, 2026-11-28 (`opus` / `high`), sur `cd02941d` : A16 `corrigée` (`c3daf865`), test rouge avant et vert après ; `installDebug` sur le Pixel 7 et vérification à l'écran (texte seul : pas de toast ; fichier refusé : le toast reste). Suite rouge de `EditorFileLifecycleFuzzTest` réparée (`d00c66fe`) : cause hors du chantier, dans la base de test partagée (`NotesDatabase.getTestDatabase`, depuis `f621f4ee` du 14/11, trouvé par essais dans un worktree : `f621f4ee~1` vert, `f621f4ee` et `ab3f90fe` rouges), test `NotesDatabaseTest` rouge avant et vert après, la classe 15 sur 15. Suite Android verte : `testDebugUnitTest verifyRoborazziDebug ktfmtCheck` (1 248 tests JVM et images, aucun échec), après `./gradlew --stop` ; `:shared` et `:desktop` non touchés. Dernier commit de code : `d00c66fe`.

## Notes du sous-agent

<!-- rempli par chaque tour : ce qui a été fait, fichiers, commandes, problèmes, écarts -->

**Tour d'essai 1**
- Outils utilisés (hors dépôt, dans le scratchpad) : `screencap` + lecture d'image, `uiautomator dump` filtré, `input tap/swipe/text/keyevent`, `input motionevent DOWN/MOVE/UP` pour les appuis longs et les glisser (`draganddrop` ne déclenche pas l'appui long), `cmd uimode night`, `cmd connectivity airplane-mode`, `cmd statusbar expand-notifications`, `pm revoke` et `pm clear-permission-flags` (jamais `pm clear`, jamais `am instrument`), récepteur de debug (`document`, `dump`, `delete`, `share`) pour fabriquer et enlever des documents.
- État du téléphone rétabli : thème sombre, mode avion coupé, qualité d'export par défaut Balanced, langues téléchargées supprimées (German, Sanskrit, Spanish), fichiers d'essai effacés de `Pictures/` et `Download/`, `cache/exported` vidé, documents d'essai supprimés avec le récepteur de debug (les 8 documents de 21 sont là, plus « Carnet de santé de Moka » masqué). Un mauvais clic de ma part a archivé un lot de documents d'essai (supprimés ensuite) ; l'app « Klaver Home » a reçu quelques touchers perdus quand Retour a quitté Notes (rien d'autre n'a été touché).
- Photos du téléphone : un essai de sélecteur de photos a importé par erreur une capture d'écran de calendrier du téléphone ; elle a été supprimée aussitôt de Notes (document supprimé pour de bon), le contenu n'est pas cité ici.
- Caméra : au tour 1, l'accès à l'appareil photo du Pixel 7 fonctionne (la liste de 21 le disait coupé) : l'aperçu s'ouvre, noir parce que le téléphone est posé. Les points 13, 14, 22 (photo), 27 restent à la caméra, sans feuille à viser.
- Restes de la liste de 21 constatés inexacts (pas des défauts de l'app) : 54 dit « English, French », l'app dit « French, English » (ordre du code et de `docs/agent/documents-scan.md`) ; la barre de progression des langues (56, 57) ne se voit pas à la main sur ce Wi-Fi.
- Autres observations sans anomalie : la ligne « Last backup: 10 February 2027 at 00:01 » des réglages vient d'une sauvegarde automatique datée de février 2027 (traces de `backup-e2e.sh`, horloge simulée), à ignorer ; le dialogue « Delete this page? » a un grand vide entre le titre et les boutons ; pendant l'écran de recadrage, l'arbre d'accessibilité contient encore les nœuds de la revue et de l'éditeur dessous (à regarder avec TalkBack si l'accessibilité compte).

**Tour de correction 1**
- Lu : `CLAUDE.md`, `AGENTS.md`, la spec (suivi, notes, points relevés), ce fichier, `docs/agent/documents-scan.md`, `android-tests-instrumentes.md`, le code des écrans en cause (09, 11, 13, 15). Aucun test instrumenté lancé (ils effacent les données de l'app) : tous les tests sont JVM, Robolectric ou Roborazzi.
- Fichiers : exports `utils/backup/ExportExtensions.kt` (`DocumentPdfFailure`, `pdfExportFailureMessage`, `showExportedSnackbar`, `untitledExportName`), `EditActivityViewModel`, `NotesFragmentViewModel`, `UiExtensions.showSnackbar(maxLines)`, `DocumentExportModel` (`defaultName`, `name`), `DocumentExportScreen`, `EditDocumentActivity` (nom par défaut, `hideKeyboardUnder`, recherche dans le texte reconnu), `DocumentPageViewer` et `ScanReview` (`clipToBounds`), `crop/MagnifyingGlass.kt` (`drawReticle`), `DocumentPagesUi.kt` (`RecognizedTextSection` avec la recherche, `FoundText`, `PageSheet` en paysage), `DocumentEditorTexts.kt` (`PageTextSearch`, `occurrencesOf`), `scan-core` (`ImportedPage.kt`, `processCapture(mode)`, `edgeSupportOnPhoto` tiré de `PageDetection.kt`), `ScanEngine.kt` (`CaptureProcessor.process(…, imported)`), `ImageSegmentation.kt` (`ProbabilityMask`), `DocumentScanner` (nom d'une image importée). Chaînes `document_file_name` (anglais, français). Documentation : `docs/agent/documents-scan.md` (export, éditeur, imports).
- A9 réglée sur le Pixel 7 avec le vrai modèle : un journal provisoire (retiré avant le commit) a donné la confiance du cadre de cinq images (voir A9). Les documents d'essai faits par ces imports et par la vérification ont été supprimés par le récepteur de debug, les fichiers d'essai effacés de `cache/exported` et `/data/local/tmp`, le `.md` d'essai effacé de `Download/essai-notes-13/`.
- A5 essayée sur le Pixel 7 : nouvelle note vide puis `am force-stop` : la note vide reste (supprimée ensuite).
- Vérification à l'écran après `installDebug` (Pixel 7, thème sombre, anglais) : A9 `seite-deutsch.jpg` partagée : revue sur la page entière et droite ; A4 la croix se voit sur le papier blanc ; A3 « Text » puis une page : clavier fermé (`mInputShown=false`) ; A1 double toucher : la page zoomée reste sous « Page 1 of 1 » ; A2 « Betrag » (seulement dans le texte lu) : `1/1`, texte reconnu déplié et surligné ; A6 écran « Export » : « Document », « Document.pdf », sélecteur « Document.pdf » ; A7 ⋮ › Export… › PDF › Save d'un document au PDF factice : « A page could not be read: nothing was exported », aucun fichier ; A8 › MD : un seul snackbar sur quatre lignes, sans toast ; A10 `page-paysage.jpg` : page entière dans la bande, avec des marges.
- Pour l'essai suivant : un tour d'essai revérifie A1 à A4, A6 à A10 (`corrigée`) et peut reprendre les points `[~]`.

**Tour d'essai 2**
- Outils : ceux du tour 1, plus `dumpsys media.camera` (requête de la torche), `dumpsys input_method` (`mInputShown`), des `screencap` pris dans le même `adb shell` que le toucher (`input tap …; sleep 0.8; screencap`) pour attraper les toasts, et l'app Fichiers (`am start -a android.intent.action.VIEW -d content://com.android.externalstorage.documents/root/primary`) pour le partage.
- Sélecteur de photos : album « Downloads » seulement (`essai-notes-21` et `essai-notes-13` y sont) ; une photo de référence de `:scan-core` (`fairscan-img01.jpg`) a été poussée dans `Download/essai-notes-21b/` pour voir une feuille sur une table, puis retirée.
- La caméra du Pixel 7 sert : posé sur la table, l'aperçu est noir, les photos sont noires (rien de personnel). Pas de feuille donc pas de cadre.
- `uiautomator dump` plante (« no element found ») sur l'écran des notes masquées et sur quelques écrans en transition : c'est `uiautomator` qui s'arrête (journal `crash`), pas Notes (aucune ligne `FATAL` de `com.klaver.notes`).
- État du téléphone rétabli : thème sombre, mode avion coupé, documents d'essai du tour 2 supprimés par le récepteur de debug (huit documents de 21 + « Carnet de santé de Moka » + les quatre documents sans titre laissés par le tour de correction 1, qui y étaient déjà), `Download/essai-notes-21b/`, `cache/exported/`, `/data/local/tmp/` et les exports d'essai de `essai-notes-13/` nettoyés. Accès SAF accordé de nouveau au dossier `essai-notes-13`. Un toucher de trop m'a fait quitter Notes une fois : quelques touchers perdus dans l'app Météo (rien changé).
- Les quatre documents sans titre (une page chacun) trouvés au départ ne sont pas de moi : ils datent du tour de correction 1 (vérifications de A9 et A10) ; laissés tels quels.

**Tour de correction 2**
- Lu : `CLAUDE.md`, `AGENTS.md`, la spec (suivi, notes, points relevés), ce fichier, les passages de `docs/agent/documents-scan.md` (carte, recherche de la barre, partage, bande des PDF, import du PC). Aucun test instrumenté lancé : tests JVM, Robolectric et Roborazzi.
- Fichiers : A11 `EditDocumentActivity` (`recognizedTextScroll`, `dispatchTouchEvent`, écouteur de taille du `ScrollView`) ; A12 `BaseNoteAdapter.matchesKeyword`, `SearchResult.keyword`, `SearchFragment` ; A13 `DocumentPagesUi.PageSheet` (`BoxWithConstraints`, `NARROW_SHEET`) ; A14 `shared/…/model/DocumentTitle.kt` (`documentTitleOf`), `EditDocumentActivity.handleSharedNote`, `desktop/…/main/MainModel.importDocument`. Tests : `DocumentEditorTest`, `DocumentsTabTest`, `PdfBadgeTest` (nouveau), `ScanReviewScreenshotTest` (deux images), `DocumentImportEditorTest`, `DocumentTitleTest` (nouveau). Documentation : `docs/agent/documents-scan.md` (carte, recherche de la barre, partage, bande, import du PC), chaque passage dans le commit de sa correction.
- Le premier test d'A12 (un seul document en base) restait rouge avec la seule première partie : la liste ne changeait pas, d'où la seconde partie trouvée (mots qui donnent la même liste) ; le test a une note de plus pour que la liste change comme sur le téléphone.
- Le clavier ne se simule pas par les insets sous Robolectric (`dispatchApplyWindowInsets` sans effet sur la barre du bas) : le test d'A11 donne à la barre du bas le rembourrage que les insets du clavier lui donnent.
- Essais sur le Pixel 7 : documents faits par le récepteur de debug (`document`, `page-read`) puis supprimés (`delete`) ; fichiers d'essai copiés dans `cache/exported` et `/data/local/tmp`, effacés ensuite ; le document fait par le partage depuis Fichiers supprimé. Thème sombre, anglais, rien d'autre changé.
- Ligne « Revérifié (tour d'essai 2) » d'A10, restée en fin de fichier, remise sous A10.

**Tour de correction 3**
- Lu : `CLAUDE.md`, `AGENTS.md`, la spec (suivi, notes, points relevés, reprise), ce fichier, le passage « Partage vers l'app » de `docs/agent/documents-scan.md`. Aucun test instrumenté lancé.
- Fichiers : `data/model/ModelExtensions.kt` (`generateBaseNote`, `SHARE_ACTIONS`), `data/imports/txt/PlainTextImporter.kt` (`isTextMimeType` rendu public, en propriété) ; tests `DocumentImportEditorTest`, `SharedFileNoteTest` (nouveau, en `GraphicsMode.NATIVE` pour lire l'image jointe), `test/FilesAppShare.kt` (nouveau). Le test d'une note était d'abord une méthode de `EditorFileLifecycleFuzzTest` avec `@GraphicsMode(NATIVE)` : dans la suite complète, six autres tests de cette classe tombaient (notes absentes de la base) ; d'où sa classe à part. Documentation : `docs/agent/documents-scan.md` (partage vers l'app).
- Essais sur le Pixel 7 : un fichier texte d'essai poussé dans `Download/essai-notes-21b/` (supprimé ensuite) ; les sept notes et documents faits par les partages (dont une note vide laissée par le premier essai du texte, avant la correction, l'app ayant été tuée par `installDebug`) supprimés par le récepteur de debug (`delete`) ; 33 notes comme au départ. Thème sombre, anglais, écran d'accueil ; rien d'autre changé.

**Tour d'essai 3**
- Outils : ceux des tours 1 et 2 ; app Fichiers pour les partages, `am start -a SEND -t text/plain` pour un texte (`EditNoteActivity` et `EditDocumentActivity`), récepteur de debug (`document`, `page-read`, `search`, `share`, `delete`, `dump`) ; `dump` lu seulement pour compter les notes et repérer les nouvelles (titres et tailles) avant de les supprimer.
- Pour A11/A12 : un document de quatre pages sans titre fait par le récepteur de debug (`document --es paper true --es pages 4 --es text Pamplemousse`, puis `page-read` pour la page 3 (long texte) et la page 4 (« Quittance Montant 640 euros »)) à la place des quatre images de galerie de l'anomalie : même forme (page 3 longue, mot sur la page 4, titre et corps vides). Le texte de la page 3 contient des guillemets en trop (mon échappement du shell), sans effet sur l'essai.
- Un fichier texte `essai21b-texte.txt` poussé dans `Download/essai-notes-13/` pour le partage depuis Fichiers, retiré ensuite.
- Observé et non noté comme anomalie : l'éditeur ouvert directement par le récepteur de debug (`share`) a un fond plus clair (34,34,36 contre 17,17,19) que le même écran ouvert par un geste (partage depuis Fichiers, carte de la liste) : propre au lancement par le récepteur, qui démarre l'activité depuis le contexte de l'app, pas atteignable par l'utilisateur ; réouvert depuis la liste, le fond est normal.
- État du téléphone rétabli : thème sombre inchangé, `Download/essai-notes-13/` à ses trois fichiers, `cache/exported/` vidé, les dix notes et documents faits pendant le tour supprimés par le récepteur de debug (33 notes comme au départ). L'app Fichiers reste ouverte en arrière-plan (dernier dossier : `essai-notes-13`). Le Back de trop m'a fait quitter Notes une fois vers « Klaver Home » (rien touché).

**Tour de correction 4**
- Lu : `CLAUDE.md`, `AGENTS.md`, la spec (suivi, notes, points relevés), ce fichier, la sous-étape 13 (choix 8 : un partage sans rien d'utilisable ouvre quand même le document, gardé). Aucun test instrumenté lancé.
- A16 : `EditDocumentActivity.configureUI` ; test `DocumentImportEditorTest` ; `docs/agent/documents-scan.md`.
- `EditorFileLifecycleFuzzTest` : l'app et le test lisaient deux bases en mémoire différentes (vu en écrivant l'identité de `NotesDatabase.instance.value` et de `database` dans le test : deux objets, tous deux ouverts, les notes dans celle de l'app). `getTestDatabase` refait la base partagée quand `isOpen` est faux (ajouté par `f621f4ee` pour une base fermée par un test) ; or une base Room n'est ouverte qu'à sa première requête. Le premier test de la classe (« the plain text editor shows what was typed after the process is killed ») fait prendre la base par l'app sans s'en servir, le `tearDown` du test (`database.clearAllTables()`) en fait alors une seconde, et les tests suivants lisent celle-ci pendant que l'app écrit dans la première. Une classe seule dans sa JVM tombe donc ; dans la suite complète, cela dépendait des classes passées avant dans la même JVM, d'où les tours 1 et 2 verts. Correction : la base de test est ouverte dès sa création (`openHelper.writableDatabase`), et revérifiée sous le verrou. Fichiers : `data/NotesDatabase.kt` (branche des tests seulement), `NotesDatabaseTest`.
- Recherche du commit : worktree `../Notes-bisect` (retiré ensuite), tâche `:android:installLocalGitHooks` exclue (le `.git` d'un worktree est un fichier) ; `ab3f90fe` (avant le chantier) : 6 rouges ; `f621f4ee~1` : 15 verts ; `f621f4ee` : 6 rouges. Commons et le catalogue de versions n'y sont pour rien (pas de changement du catalogue depuis le 20/11).
- Téléphone : deux documents faits par la vérification d'A16, supprimés par le récepteur de debug (33 notes comme au départ), écran d'accueil. Pendant le tour, un autre agent a redémarré `adbd` (`adb root`) : mes essais sur le téléphone étaient finis ; Pixel 7 revu visible ensuite, app et notes intactes ; rien fait en root.

## Questions pour l'utilisateur

<!-- rempli par les tours ; l'orchestrateur les pose -->

- **Q1 (A9, non bloquante)** : pour une image importée (galerie, partage), faut-il garder le traitement « comme une photo de la caméra » (détection de la feuille, redressement), ou proposer la photo entière quand la détection n'est pas sûre ? Sur une page qui remplit toute l'image, la détection la déforme et l'OCR devient mauvais tant qu'on n'a pas fait « Crop › Whole image › Apply ».
- **Q2 (A10, non bloquante)** : dans la bande de l'éditeur, une page en paysage doit-elle être montrée entière (barres sur les côtés) ou rognée au centre comme aujourd'hui ?
- **Q3 (A2, non bloquante)** : la recherche de la barre d'un document (compteur, surlignage) doit-elle porter sur le texte reconnu des pages ?
- **Q4 (A14, non bloquante)** : quand une image ou un PDF est partagé à l'app, le titre du document est le nom du fichier avec son extension (« essai13-quittance.jpg ») et l'export propose « essai13-quittance.jpg.pdf ». Faut-il retirer l'extension du titre ?

**Réponses de l'utilisateur (2026-11-28, données au tour de correction 1)** :
- Q1 / A9 : pour une image importée, garder la détection de la feuille seulement quand elle est sûre (cadre net, nettement plus petit que l'image) ; sinon prendre l'image entière.
- Q2 / A10 : dans la bande de l'éditeur, une page en paysage est montrée entière, avec des marges, comme dans la revue.
- Q3 / A2 : la recherche de la barre d'un document (compteur, surlignage) porte aussi sur le texte reconnu des pages, déplié automatiquement, comme la recherche de la liste.

**Réponse de l'utilisateur (2026-11-28, donnée au tour de correction 2)** :
- Q4 / A14 : retirer l'extension du titre d'un document créé depuis un fichier partagé ou importé (« essai13-quittance », export « essai13-quittance.pdf »), sur Android **et** sur le PC (import du PC, sous-étape 17) ; le code commun s'il y en a un, testé des deux côtés.

## Choix à vérifier avec l'utilisateur en fin d'étape

<!-- rempli par les tours : choix mineurs tranchés seuls -->

- Gravités : toutes les anomalies trouvées sont notées `mineure` (aucune ne bloque un point de la liste) ; A7 pourrait être `importante` (fichier vide laissé dans un dossier de l'utilisateur). Les A2, A5, A9, A10 sont notées comme des questions possibles.
- Un point dont la mesure ne peut pas se faire à la main (barre de téléchargement, torche, lecture rapide) est `[~]` plutôt que `[x]`.

Tour de correction 1 :
- A2 : le titre reste hors de la recherche de la barre (comme dans une note) ; les résultats du texte reconnu viennent après ceux du texte ; surlignage aux couleurs de celui du texte (`highlightColor` du champ), l'éditeur défile pour mettre le résultat au tiers de l'écran.
- A4 : la croix est passée de 1,5 pixel à 1,5 dp, sur un contour noir à 70 % de 3,5 dp.
- A5 : classée `pas un défaut` (comportement commun aux trois types, antérieur au chantier). Amélioration possible pour la revue finale (22) : au démarrage, supprimer une note vide (sans titre, texte, pages, étiquettes, rappels ni pièces jointes) créée par un éditeur tué avant sa fermeture, en notant les identifiants créés par l'éditeur.
- A6 : nom par défaut « Document » (`document_file_name`, anglais et français ; les autres langues prennent l'anglais) ; l'en-tête de l'écran « Exporter » garde « Nouveau document ».
- A7 : le fichier créé par le sélecteur pour un export PDF qui échoue est effacé aussi pour une note (pas seulement pour un document) ; plusieurs notes vers un dossier : si tous les échecs sont des PDF de documents, un snackbar le dit (sinon « Something went wrong » comme avant).
- A9 : seuils (85 % de l'image, 0,8 dedans, 0,2 dehors, 60 % du contour sur des bords) réglés sur cinq images sur le Pixel 7 ; une image importée se reconnaît à son nom de fichier (jamais vide : « image.jpg » quand le système ne le donne pas) ; « Détecter » du recadrage garde la détection de la caméra.
- A10 : aussi dans la bande de la revue (même `PageSheet`) ; la carte de la liste garde le haut de la page 1, recadré.
- Relevé sans lien : `EditorExportFormatTest` « a note exported from its editor is written in the format chosen » échoue lancé seul (`--tests '*EditorExportFormatTest*'`), déjà sur le code d'avant ce tour (JSON au titre vide au lieu de « Courses »), mais passe dans la suite complète : dépend de l'ordre des tests ; non touché, à regarder en 22.

Tour de correction 2 :
- A11 : le défilement encore dû vers un résultat du texte reconnu est oublié au premier toucher de l'écran (sinon un clavier qui s'ouvre ou se ferme plus tard ramènerait au résultat).
- A13 : petite pastille sous 72 dp de large (texte 9 sp, marges 3 dp) ; la pastille de l'éditeur et des autres écrans ne change pas.
- A14 : la règle ôte seulement l'extension d'une image ou d'un PDF (liste fixe), pour ne pas couper un sujet de partage qui n'est pas un nom de fichier (« Contrat v2.0 ») ; sur le PC, un premier fichier refusé (« notes.txt ») garde donc son extension dans le titre, alors que `nameWithoutExtension` l'ôtait (cas rare : le titre vient du premier fichier même s'il est laissé de côté, comme avant).
- A15 classée `importante` (le texte du document est rempli d'octets illisibles, mais rien ne se perd).

Tour de correction 3 :
- A15 : le `data` d'un partage est lu comme texte quand c'est un fichier texte (comportement d'avant gardé pour « Notes » : texte dans le corps **et** fichier joint, donc le texte en double) ; ne plus jamais le lire pour un partage aurait changé ce partage de fichiers texte qui marche aujourd'hui. Pour une note, le titre garde l'extension (« essai13-quittance.jpg ») : la réponse à Q4 ne vise que les documents.
- Tour d'essai 3 : A16 est notée `mineure` (le titre et le texte sont gardés, seul le toast est faux) ; elle compte parmi les choix possibles (supprimer le toast, ou dire « text only »).

- Relevé sans lien, **à reprendre avant la fin de la boucle ou en 22** : six tests de `EditorFileLifecycleFuzzTest` (« the note of the plain text editor saved twice is one note », « converting a file into a note once… », « …twice in a row… », « random lives of a new note… », « files empty, binary or opened twice… », « the labels sheet recreated with the editor… ») échouent (aucune note en base après l'enregistrement) dans la suite complète comme lancés seuls par classe, sur `29703ca5`, sur `952d53d9` et sur `a24c1ada` (worktree d'essai, retiré) : ce n'est donc pas ce tour, alors que les tours 1 et 2 ont noté la suite verte. Chacun passe seul. Cause : ordre des tests de la classe ; le premier lancé, « the plain text editor shows what was typed after the process is killed » (éditeur de texte brut « tué » puis restauré), laisse un état qui empêche les suivants d'écrire leur note (lancé avec « converting a file into a note once », le second tombe). `koinOnThisApplication()` dans un `@Before` n'y change rien ; piste : l'état statique de `EditTextPlainActivity` (`draftScope`, `draftsInUse`). Non corrigé (hors d'A15). **Corrigé au tour de correction 4** (`d00c66fe`, voir ses notes) : ce n'était pas l'état de `EditTextPlainActivity` mais la base de test partagée, refaite à tort quand l'app l'avait prise sans s'en servir encore.

Tour de correction 4 :
- A16 : pas de message quand rien n'est laissé de côté (plutôt qu'un message « texte seulement ») ; le toast d'un fichier refusé dit maintenant le nombre exact (avant, `coerceAtLeast(1)` disait « 1 » même pour un partage vide).
- La correction de la suite rouge touche du code de `src/main` (`NotesDatabase.getTestDatabase`), mais seulement la branche prise sous les tests (`isTestRunner()`) ; rien ne change pour l'app.
- `SharedFileNoteTest` reste une classe à part (le tour 3 l'avait sortie de `EditorFileLifecycleFuzzTest` à cause de ce défaut) : la remettre n'apporte rien.

## Ce qui reste à l'utilisateur

<!-- rempli à la fin de la boucle : points caméra, scan réel, jugement du design, points [~] -->
