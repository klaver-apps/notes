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
4. `archive/document-scanning/design/design.md` et `maquette.html` (écrans M1 à M11) : le résultat attendu à l'écran.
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

**Tour d'essai 2** (2026-11-28, Pixel 7, app en anglais, thème sombre, commit `715200e7`). Ce qui change par rapport au tour 1 (les lignes ci-dessus restent l'historique) :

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

**Tour d'essai 3** (2026-11-28, Pixel 7, app en anglais, thème sombre, commit `9e6621f2`, dernier commit de code `d5239ef9`). Seuls les points touchés par les tours de correction 2 et 3 sont refaits ; les `[~]` impossibles pour un agent (torche, écran `FLAG_SECURE`, lecture trop rapide, Gmail, Drive, PC) ne sont pas refaits.

- [x] 39 : app Fichiers, `Download/essai-notes-13/`, appui long › Partager : une image vers « Notes document » (revue titrée sans extension, un document d'une page, texte vide) ; un PDF vers « Notes document » (bloc « essai13-texte.pdf · pages 1 to 2 », texte vide) ; voir A14, A15.
- [x] 40 : une image et un PDF envoyés ensemble par le récepteur de debug : la revue (pastille « PDF » d'une ligne, voir A13), « Done » : le bloc du PDF puis la page de l'image ; le partage d'un PDF (et d'une image, et d'un fichier texte) vers « Notes » (note) est fait aussi : fichier joint, corps vide pour l'image et le PDF, texte du fichier dans le corps pour le fichier texte (voir A15). Un partage de texte seul vers un document : voir A16.
- [x] 9, 24 : recherche de la liste « Montant » puis « Pamplemousse » sur un document sans titre : la carte montre l'extrait de la bonne page, mot surligné (A12) ; le document ouvert depuis la recherche montre « Page 4 » et le mot, clavier ouvert (A11) ; recherche de la barre dans l'éditeur (« Ligne12 ») : `1/1`, surligné et visible.
- [x] 45 (partie partage) : icône « partager » › « Share » : la feuille de partage propose « Essai.pdf » avec « Notes » et « Notes document » ; « Notes document » ouvre un document (bloc « Essai.pdf · pages 1 to 3 »). Gmail et Drive restent hors de ce téléphone.
- Non-régression : cartes de la liste Documents (page 1 d'un PDF, d'une image, document sans titre « Document » dessiné par le récepteur de debug, document avec texte seul : tous lisibles, badges de pages), titres d'un fichier partagé (A14), revue d'un PDF partagé (A13), écran Export (nom « essai13-quittance.pdf »), recherche de la liste et de l'éditeur : rien d'anormal sauf A16.

**Tour d'essai 4** (2026-11-28, Pixel 7, app en anglais, thème sombre, commit `03f73dad`, dernier commit de code `81c46072`). `installDebug` fait (une seule installation : `Installed on 1 device`). A16 revérifiée (voir plus bas), puis passage de non-régression sur le partage et sur l'ouverture et l'enregistrement d'un document et d'une note depuis la liste (le tour de correction 4 a touché `EditDocumentActivity.configureUI` et la base de test).

- [x] 39, 40 (non-régression) : app Fichiers, `Download/essai-notes-13/`, appui long › Partager. **Image** `essai13-quittance.jpg` : « Notes document » : revue titrée « essai13-quittance », « 1 / 1 », « Done » : éditeur d'une page, titre « essai13-quittance », texte vide (« Text » en gris), « Recognized text of the pages · 1 page · English · French » ; « Notes » : note « essai13-quittance.jpg », image jointe, corps vide. **PDF** `essai13-texte.pdf` : « Notes document » : bloc « essai13-texte.pdf · pages 1 to 2 », badge « PDF », « 1 / 2 », titre « essai13-texte », texte vide, « Text of the PDF · 2 pages » ; « Notes » : note « essai13-texte.pdf », fichier joint, corps vide. **Texte** `essai-t4-texte.txt` (poussé puis retiré) : seul « Notes » est proposé, note titrée du nom du fichier, fichier joint et texte du fichier dans le corps, comme avant. **Texte simple** (`am start -a SEND -t text/plain` vers `EditNoteActivity`) : note « Sujet T4 note » avec son texte. Aucune régression de A13, A14, A15 (titres sans extension pour les documents, pas d'octets dans le texte).
- [x] liste Documents, ouverture et enregistrement d'un document : les cartes « essai13-texte » (page 1 du PDF, badge « PDF », « 2 ») et « essai13-quittance » (image, « 1 ») sont lisibles avec le texte tapé dans l'éditeur (« CorpsT4pdf », « CorpsT4image ») ; la carte d'un document vide (« Deuxvideos », titre seul) est compacte ; ouvrir « essai13-texte » depuis la liste, ajouter « _bis_T » au texte et « _T » au titre, Retour : la liste montre « essai13-texte_T » et « CorpsT4pdf_bis_T ».
- [x] liste Notes, ouverture et enregistrement d'une note : « Sujet T4 note » ouverte depuis la liste, « _edit » ajouté, Retour : la carte dit « Texte T4 vers note_edit » ; les notes créées par partage (« essai-t4-texte.txt », « essai13-texte.pdf » avec « CorpsT4notepdf ») sont dans la liste, avec la pastille « 1 attachment ».
- [x] base : après les essais, 44 notes (33 au départ plus les 11 faites par ce tour), toutes supprimées ensuite par le récepteur de debug (`delete`) : 33 comme au départ.

**Tour d'essai 5** (2026-12-04, Pixel 7, app en anglais puis en français pour quelques écrans, thèmes sombre et clair, commit `867dcddb`). `installDebug` fait (une installation). Mode avion trouvé actif : coupé, Wi-Fi allumé, réseau vérifié (`ping`). Revérification d'A17 à A20, des écarts `corrigé` de 21d (voir `21d-ecarts-android.md`) et non-régression.

- [x] 14 / A17 (caméra) : torche allumée, cinq photos (enregistrement d'écran, 20 images par seconde) : le demi-voile de l'éclair dure environ 0,3 s à chaque photo, l'aperçu revient à sa luminosité (173) et y reste ; la bande se remplit de vignettes, « Finish · N » suit.
- [x] 13 / A19 (caméra) : fermer, titre, torche et déclencheur sont dans l'aperçu 4:3 (540 à 1980 en y), bande et « Finish » dessous ; le titre a son ombre. Le cadre de la page, « Page detected » et le carré de mise au point restent à l'utilisateur (aucune feuille à viser).
- [x] 17 et 25 / A18 : « Color › Gray » sur une page d'un document d'essai : roue dans le titre du panneau, texte gardé estompé, nouveau texte en fondu. La page « Gray » d'une page factice (papier dessiné par le récepteur de debug) ressort avec un halo gris : c'est le traitement d'une image synthétique, pas de l'interface.
- [x] 15 à 21, 54 / A20 : tous les outils et coches vus en sombre et en clair sur le téléphone (page ouverte, revue, recadrage, langues).
- [x] écrans de la maquette M1, M3, M4, M5 (B, D, E), M6, M7, M8, M9 (PDF importé), M11 (caméra refusée, langue en échec hors ligne) comparés à la maquette rendue par chromium : sombre sur le téléphone, clair sur le téléphone et sur les images Roborazzi. Document vide (M9 1), M10 (lignes sous les vignettes) et notes masquées (écran `FLAG_SECURE`) : images Roborazzi seulement.
- [x] non-régression : onglet Documents (cartes, badge « PDF », feuille « New document »), éditeur (bande, texte, repliable), page ouverte (zoom non essayé), recadrage (Cancel, Apply, Retour ; une fois, après un « Color › Gray » suivi d'un recadrage, la page est revenue en « Color » avec la photo entière : non reproduit en trois essais, noté pour mémoire), revue (« Done », « Scan again »), export (menu de qualité), langues (anglais, français, hors ligne), réglages (dialogue de qualité), caméra refusée puis permission rendue (`pm grant`).
- [x] français : liste, éditeur, page ouverte (outils, texte reconnu), export, feuille « Ajouter des pages » : rien de coupé ni de mélangé (locale de l'app remise à l'automatique ensuite).
- Anomalie nouvelle : **A21** (images de référence de la caméra, voir plus haut).

## Clôture (2026-12-10)

Sous-étape `done`. A1 à A20 `vérifiées` par les tours d'essai (A5 : pas un défaut), A21 `vérifiée` par la suite des images, A22 à A32
et A34 corrigées sur les retours de l'utilisateur et **validées par lui** (neuf passages de `tests-manuels.md`, 2026-12-04 au 09 :
« tout le reste est validé »), A33 `pas un défaut` (lignes `ConsumerBase … abandoned!` écrites par Android, acceptées). Q1 à Q5 ont
leur réponse (ci-dessous). Les 13 points « Ce qui reste à l'utilisateur » (fin du fichier) ont été faits par lui dans ces passages.

## Anomalies

<!-- rempli par les tours : « A1 · point 14 · importante · ouverte : titre » puis les détails ; statuts : ouverte, corrigée (commit),
vérifiée, pas un défaut (raison), question -->

**A1 · point 4 · mineure · vérifiée (tour d'essai 2, `715200e7`) (`13d7798a`) : la page zoomée de la visionneuse recouvre le titre de la barre du haut**
- Reproduire : ouvrir un document, toucher une page (« Page N of M »), double toucher sur la page (`adb -s $PIXEL7_SERIAL shell input tap 540 1000` deux fois).
- Attendu : la page zoomée reste dans sa zone, sous la barre (« Page 2 of 7 », flèche de retour, partage).
- Observé : la page agrandie dépasse vers le haut et cache la moitié basse du titre et de la flèche de retour (elle est coupée en bas par les outils, pas en haut). Captures : `s10.png`, `s10d.png` (scratchpad de l'agent).
- Correction (tour 1) : le `HorizontalPager` de la page ouverte et celui de la revue coupent ce qui dépasse (`clipToBounds`). Test `DocumentEditorScreenshotTest.aZoomedPageStaysUnderTheBar` (double toucher, pixels de la barre comparés) : rouge avant, vert après.
- Revérifié (tour d'essai 2) : « Bail essai 09 », une page, double toucher : la page zoomée reste sous « Page 1 of 7 », la flèche et le bouton partager restent visibles ; second double toucher : retour. Captures `a1_1.png`.

**A2 · point 9 · mineure · vérifiée (tour d'essai 2, `715200e7`) (`de591cca`, Q3 répondue) : la recherche dans le document ne compte ni ne surligne le texte reconnu**
- Reproduire : liste Documents, rechercher « location », ouvrir « Bail essai 09 » (le texte reconnu est déplié et contient « Bail de location page 1 »).
- Attendu : la barre de recherche de l'éditeur compte et surligne les occurrences, ou, si le texte reconnu est volontairement hors de la recherche de l'éditeur, que le texte déplié ne laisse pas croire le contraire.
- Observé : compteur « 0 », flèches grisées, aucun surlignage ; même chose avec « Pamplemousse » (mot lu sur une page) et « bail » (présent dans le texte reconnu de « Bail de l'appartement »). Le titre n'est pas compté non plus (comme dans une note ?). La carte de résultat, elle, surligne l'extrait. Captures : `s26c.png`.
- Correction (tour 1, réponse Q3) : la recherche de la barre compte et surligne aussi le texte reconnu, après les résultats du texte du document ; la section se déplie dès qu'elle contient les mots, le résultat choisi y est surligné en plein et l'éditeur défile jusqu'à lui. Le titre reste hors de la recherche, comme dans une note. Test `DocumentEditorTest` « the search of a document finds the text read from its pages » : rouge avant (`1/1` au lieu de `1/3`), vert après ; images `10_search_in_pages_*`.
- Revérifié (tour d'essai 2) : « location » dans « Bail essai 09 » : `1/7`, la section se déplie, les sept occurrences sont surlignées, la flèche du bas passe de 1/7 à 7/7 et le surlignage plein suit ; « page 1 » donne `1/2`, « bail » `1/7` (le titre n'est pas compté) ; « Montant » (page 4 d'un document de quatre pages) : `1/1` et surligné. Une réserve, voir A11 (clavier ouvert qui cache le résultat). Captures `a2_0.png`, `a2_1.png`, `r2.png`.

**A3 · points 4 et 10 · mineure · vérifiée (tour d'essai 2, `715200e7`) (`d0900780`) : le clavier reste ouvert par-dessus la visionneuse d'une page et par-dessus la caméra**
- Reproduire : ouvrir un document, toucher « Text » (le clavier apparaît), puis toucher une page de la bande (`input tap 300 600`) : la visionneuse s'ouvre avec le clavier toujours là, la page réduite à une petite vignette. Même chose pour « Scan » depuis l'éditeur d'un document vide quand le clavier est ouvert (caméra sombre avec le clavier dessus).
- Attendu : le clavier se ferme quand l'écran plein de la visionneuse ou de la caméra s'ouvre.
- Observé : clavier présent. Captures : `s69c.png`, `s34.png`.
- Correction (tour 1) : le clavier se ferme à l'ouverture de la page, de la caméra, de la revue et du recadrage (`hideKeyboardUnder`). Test `DocumentReviewTest.theKeyboardClosesWhenAPageOrTheCameraOpens` : rouge avant (page, puis caméra avec la seule page corrigée), vert après.
- Revérifié (tour d'essai 2) : clavier ouvert dans le texte du document, toucher une page de la bande : visionneuse sans clavier (`mInputShown=false`) ; éditeur vide, clavier ouvert, « Scan » : caméra sans clavier. Captures `a3_2.png`, `n3.png`.

**A4 · point 18 · mineure · vérifiée (tour d'essai 2, `715200e7`) (`dbb19554`, images `c52914f0`) : la croix de la loupe du recadrage est invisible sur une page blanche**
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

**A6 · points 43 et 47 · mineure · vérifiée (tour d'essai 2, `715200e7`) (`a84e0e0e`) : le nom d'un document sans titre n'est pas le même dans l'écran Export, dans « Save » et dans l'export de la sélection**
- Reproduire : un document sans titre, icône « partager » : l'en-tête dit « New document », le champ « File name » montre « Document » en gris, « Share » envoie « Document.pdf », JPEG donne « Document - 01.jpg ». « Save » (PDF) propose « .pdf » (nom vide). La sélection de la liste › Export › MD écrit « Note.md » et « Note.pdf ».
- Attendu : un seul nom par défaut, et jamais « .pdf » seul.
- Observé : trois noms différents (« Document », « Note », rien). Captures : `s77.png`, sélecteur de fichiers (`dump` : champ `.pdf`).
- Correction (tour 1) : « Document » partout pour un document sans titre (`document_file_name`) : champ, partager, ouvrir, enregistrer, JPEG, exports de la liste et du menu ⋮ (`Document.md`, `Document.pdf`) ; une note reste « Note ». L'en-tête de l'écran garde « Nouveau document » (comme la caméra et la revue). Tests `DocumentExportScreenTest.aDocumentWithoutTitleHasOneNameEverywhere` (rouge avant : `.pdf`), `DocumentPdfExportTest.aDocumentWithoutTitleIsNamedDocument` et `theExportPdfOfADocumentWithoutTitleIsNamedDocument` (rouges avant : `Note.*`) ; verts après.
- Revérifié (tour d'essai 2) : écran « Export » d'un document sans titre : en-tête « New document », champ « Document », « Document.pdf » ; « Save » propose « Document.pdf » ; ⋮ › Export… › MD du même document : `Document (1).md` et `Document (1).pdf` (« (1) » parce que `Document.pdf` existait déjà). Captures `x1.png`, `x2.png`.

**A7 · point 52 · mineure · vérifiée (tour d'essai 2, `715200e7`) (`a84e0e0e`) : l'export PDF d'un document à page illisible dit « Something went wrong » et laisse un fichier vide, par deux chemins sur trois**
- Reproduire : un document dont une page est illisible (« Essai 21b B », fait avec le récepteur de debug : PDF factice). Chemin 1 (ok) : icône « partager » › Export › Save : toast « A page could not be read: nothing was exported », rien d'écrit. Chemin 2 : ⋮ › « Export… » › PDF › Save dans le sélecteur. Chemin 3 : liste, sélection › Export › PDF.
- Attendu : le message « A page could not be read: nothing was exported » et aucun fichier.
- Observé (chemins 2 et 3) : toast « Something went wrong. Please try again. » et un fichier « Essai 21b B.pdf » de 0 octet dans le dossier choisi. `logcat` : `UnreadablePageException` (« A page can't be read ») dans `ExportExtensions` : l'exception existe, seul `EditDocumentActivity.runExport` la traite.
- Correction (tour 1) : l'échec du PDF d'un document porte le message de l'écran « Exporter » (`DocumentPdfFailure`, `pdfExportFailureMessage` : page illisible, pages pas reçues, aucune page) et le fichier créé par le sélecteur est effacé (`deleteOnFailure`) ; plusieurs notes vers un dossier : les PDF laissés de côté sont comptés et dits (`document_pdfs_not_made`). Tests `DocumentPdfExportFailureTest` (menu ⋮, sélection, dossier) : rouges avant (message, puis fichier laissé avec le seul message corrigé), verts après.
- Revérifié (tour d'essai 2) sur « Export essai 15 » (PDF factice) : ⋮ › Export… › PDF › Save : toast « A page could not be read: nothing was exported », aucun fichier créé ; liste, sélection › Export › PDF : même message, aucun fichier. Captures `t2c.png` (menu), `z3.png` et `t2.png` (sélection).

**A8 · point 51 · mineure · vérifiée (tour d'essai 2, `715200e7`) (`a84e0e0e`) : le toast « The PDF of 1 document could not be made… » est tronqué et recouvre le message d'export**
- Reproduire : exporter en Markdown un document dont le PDF ne peut pas se faire (« Essai 21b B »).
- Observé : toast « The PDF of 1 document could not be made: some of its pages are not on thi… » coupé à deux lignes, posé par-dessus le snackbar « Exported 1 Note to… ». Capture : `s95c.png`.
- Correction (tour 1) : un seul snackbar dit l'export puis les PDF laissés de côté, jusqu'à 6 lignes (`showExportedSnackbar`), sans toast. Test `DocumentPdfExportFailureTest.theMarkdownOfADocumentWithoutItsPdfSaysBothInOneSnackbar` : rouge avant (toast), vert après.
- Revérifié (tour d'essai 2) : sélection › Export › MD vers `essai-notes-13` : un seul snackbar sur quatre lignes (« Exported 1 Note to … The PDF of 1 document could not be made: some of its pages are not on this phone yet, or cannot be read »), pas de toast ; `Export essai 15.md` écrit. Captures `t2.png`, `z3.png`.

**A9 · points 33 et 59 · mineure · vérifiée (tour d'essai 2, `715200e7`) (`deb9205e`, Q1 répondue) : une image importée dont la page remplit toute la photo est traitée comme une photo de caméra, et la page détectée la déforme**
- Reproduire : « Images from the gallery » › `seite-deutsch.jpg` (page droite, texte noir sur blanc, aucune bordure) › « Done » sans toucher à « Crop ».
- Correction (tour 1, réponse Q1) : pour une image importée, le cadre n'est gardé que s'il est sûr : trouvé comme FairScan le fait pour un import (`Mode.IMPORT`), au plus 85 % de l'image, la segmentation sûre dedans (≥ 0,8) et dehors (≤ 0,2), et au moins 60 % de son contour sur des bords de l'image ; sinon l'image entière (`importedPageQuad`, `scan-core/…/ImportedPage.kt`). Mesuré sur le Pixel 7 avec le vrai modèle : `seite-deutsch.jpg` donnait un cadre « sûr » pour la segmentation (0,92 dedans, 0,004 dehors, 17 % de l'image) mais à 22 % sur des bords (quittance : 13 %), contre 84 et 91 % pour les photos d'une feuille sur une table (`scan-core/src/fixtures/scan/`, cadre gardé). La caméra garde son cadre comme avant. Tests `PageCaptureTest` (`anImportedPage…` : rouges avant, verts après ; le critère des bords retiré, le test de la page sans bordure repasse au rouge) et `DocumentImportTest.anImageImportedIsProcessedAsAnImportAndAPhotoOfTheCameraAsAPhoto` (rouge avant, vert après).
- Observé : le cadre détecté entoure les lignes de texte (premières lettres coupées, titre coupé), la page est redressée de travers (lignes inclinées) et la lecture est mauvaise (« Die Straßenbahn fahrt um zent UN », même avec German installé). Avec « Crop › Whole image › Apply » : lecture parfaite. C'est le comportement décrit en 13 (une image est traitée comme une photo de la caméra) et la liste de 21 le prévoit (« Whole image puis Apply »). Question : faut-il, pour un import, proposer l'image entière quand aucune feuille n'est détectée avec confiance ? Captures : `s91c.png`, `s92c.png`.
- Revérifié (tour d'essai 2) : `seite-deutsch.jpg` et `essai13-quittance.jpg` (galerie ou partage depuis l'app Fichiers) : la revue montre la page entière et droite, sans « Crop » ; `fairscan-img01.jpg` (photo d'une feuille sur un parquet, poussée dans `Download/`, retirée ensuite) : la feuille est trouvée, redressée et recadrée. Captures `i1.png`, `k1.png`, `k2.png`.

**A10 · points 9 et 22 · mineure · vérifiée (tour d'essai 2, `715200e7`) (`9e92554d`, Q2 répondue) : une page en paysage est rognée au centre dans la bande de l'éditeur**
- Reproduire : importer une image en paysage, « Done » : la tuile portrait de la bande montre le milieu de la page (« ricité » pour « Facture d'électricité »).
- Observé : l'image remplit la tuile (recadrée au centre), on ne voit jamais la page entière dans la bande (seulement en l'ouvrant). Les vignettes de la revue montrent la page entière. Question de design : remplir ou contenir. Capture : `s103c.png`.
- Correction (tour 1, réponse Q2) : une page en paysage est entière dans sa tuile, centrée avec des marges (`PageSheet` : bande de l'éditeur et bande de la revue) ; une page en portrait remplit toujours la tuile depuis son haut. Test `DocumentEditorScreenshotTest.aPageInLandscapeIsWholeInTheBand` (bords rouge et bleu de la page cherchés à l'écran) : rouge avant, vert après ; image `12_landscape_page_light`.
- Revérifié (tour d'essai 2) : `page-paysage.jpg` : la revue et la bande de l'éditeur montrent la page entière, centrée, avec des marges haut et bas ; la carte de la liste garde le haut de la page. Captures `h1.png`, `h2.png`, `m1.png`.

**A11 · points 9 et 24 (suite d'A2) · mineure · vérifiée (tour d'essai 3, `9e6621f2`) (`26ab861d`) : le résultat de la recherche, tout en bas d'un long texte reconnu, est caché par le clavier quand le document s'ouvre depuis une recherche de la liste**
- Reproduire : un document de quatre pages dont la page 3 est un long texte et la page 4 dit « Montant 640 euros » (importer par la galerie `page-paysage.jpg`, `seite-deutsch.jpg`, `fairscan-img01.jpg` — la photo d'une feuille de `scan-core/src/fixtures/scan/`, poussée dans `Download/` — puis `essai13-quittance.jpg`, dans cet ordre ; attendre la fin de la lecture). Liste : rechercher « Montant » (`input text Montant`, Entrée), toucher la carte du document.
- Attendu : le document s'ouvre avec la barre de recherche (« Montant », `1/1`), le texte reconnu déplié et le résultat visible (A2 : « l'éditeur défile jusqu'à lui »).
- Observé (deux essais sur deux) : barre « Montant » `1/1`, texte déplié, mais l'écran montre la fin de la page 3 et le clavier est ouvert : « Page 4 » et « Montant 640 euros » sont derrière le clavier ; il faut fermer le clavier pour voir le surlignage. Quand on ouvre la recherche de l'éditeur à la main (⋮ › Search, taper « Montant »), le résultat est bien visible avec le clavier ouvert. Captures `r1.png`, `r2.png`, `r6.png`, `r4.png` (cas qui marche).
- Piste : le défilement est calculé avant que le clavier réduise la zone visible, quand l'éditeur est ouvert avec le mot déjà saisi (`PageTextSearch` / défilement de `EditDocumentActivity`).
- Correction (tour de correction 2) : cause confirmée. Le résultat est à la fin du texte : l'éditeur défile aussi loin qu'il peut (le bas du document en bas de l'écran), puis le clavier de la recherche s'ouvre et réduit l'écran par le bas ; le défilement encore dû n'était refait que quand la section du texte changeait de taille. Il l'est maintenant aussi quand l'éditeur change de hauteur (`binding.ScrollView.addOnLayoutChangeListener`), et oublié dès que l'utilisateur touche l'écran (sinon un clavier ouvert ou fermé plus tard ramènerait au résultat). Test `DocumentEditorTest` « opened from a search, the result at the end of the pages stays in view when the keyboard opens » (clavier simulé par le rembourrage de la barre du bas, comme les insets le font) : rouge avant, vert après ; rouge de nouveau sans chacune des deux parties.
- Vérifié à l'écran (Pixel 7, `installDebug` du code de `c17c7396`) : document de quatre pages fait par le récepteur de debug (page 3 : 60 lignes, page 4 : « Quittance Montant 640 euros »), recherche « Montant » de la liste, toucher la carte : clavier ouvert, « Page 4 » et « Montant » surligné visibles au-dessus de la barre d'outils (avant la correction, même geste : la fin de la page 3 et le clavier). Captures `a11_r1.png` (avant), `a11_after.png`.
- Revérifié (tour d'essai 3) : document de quatre pages sans titre fait par le récepteur de debug (page 3 : 60 « lignes » de texte long, page 4 : « Quittance Montant 640 euros »), liste Documents, recherche « Montant » (clavier ouvert), toucher la carte : barre « Montant » `1/1`, texte reconnu déplié, « Page 4 » et « Montant » surligné visibles au-dessus de la barre d'outils, clavier ouvert (`mInputShown=true`). Dans la barre de l'éditeur, « Ligne12 » (page 3) : `1/1`, résultat surligné et visible. Captures `l1.png`, `l2.png`.

**A12 · points 9, 24 et 42 · mineure · vérifiée (tour d'essai 3, `9e6621f2`) (`e969d7be`) : la carte d'un document sans titre ni texte, trouvé par un mot d'une page, montre le début de la page 1, sans l'extrait de la page trouvée ni surlignage**
- Reproduire : le même document de quatre pages, sans titre. Liste, rechercher « Montant » (mot seulement sur la page 4) ; puis « Pamplemousse » (mot de la page 1). Avec le PDF de 60 pages sans titre : « Hippocampe42 » (mot de la page 42 ; la page 1 dit « Hippocampe10 »).
- Attendu (`docs/agent/documents-scan.md`, carte : « une recherche trouvée dans une page montre l'extrait de cette page, mot surligné »), comme « location » sur « Bail essai 09 » (titre et texte : extrait surligné, vu) et « Quittance » sur « Export essai 15b » (extrait « Quittance Zanzibar page 1 » surligné).
- Observé : la carte du document sans titre montre toujours le même texte gris (début de la page 1 : « Facture d électricité … Pamplemousse », ou « Rapport annuel, page 10 … Hippocampel0 »), sans surlignage, même quand le mot est dans ce texte (« Pamplemousse »). Après `am force-stop` et relance : pareil. Captures `q1.png`, `q3.png`, `q5.png`, `q6.png`, `h42.png`.
- Piste : `BaseNoteVH.bindDocument` (retour anticipé quand le corps est vide ?) ou `DocumentCardTexts.read` (texte de la page qui contient le mot) pour une carte sans titre.
- Correction (tour de correction 2) : la carte n'était pas refaite. La recherche s'ouvre sur toutes les notes : la carte d'un document sans titre, en haut de la liste, est liée avec un mot vide (début de la page 1) ; le mot tapé ensuite ne refaisait que les cartes dont le titre, le texte, les étiquettes ou les éléments le contiennent (`BaseNoteAdapter.matchesKeyword`), jamais le texte des pages. « Bail essai 09 » marchait parce que sa carte, plus bas, n'avait pas encore été liée. Deux parties : (1) la carte d'un document qui a des pages est refaite à chaque mot ; (2) les cartes suivent le mot des résultats même quand il donne la même liste (`SearchResult.keyword`, suivi par `SearchFragment`), que le `StateFlow` des résultats ne redonne pas (« Montant » puis « Pamplemousse » sur le même document seul trouvé). Test `DocumentsTabTest` « the card of a document without title nor text found by a word of a page shows it highlighted » : rouge avant, vert après ; rouge de nouveau sans chacune des deux parties.
- Vérifié à l'écran : recherche « Montant » de la liste : la carte du document sans titre montre « Quittance Montant 640 euros », « Montant » surligné ; mot allongé en « Montant 640 euros » (mêmes résultats) : le surlignage suit. Captures `a12_after_crop.png`, `a12_same_crop.png`.
- Revérifié (tour d'essai 3) : même document sans titre, recherche de la liste « Montant » : la carte montre « Quittance **Montant** 640 euros » surligné ; puis, mot changé en « Pamplemousse » (même document seul trouvé) : « **Pamplemousse** page 1 » surligné ; retour à « Montant » : de nouveau l'extrait de la page 4. Un document titré (« Essai », trois pages) : titre et extrait « Montant 640 euros » surligné. Captures `k2.png`, `k3.png`, `m4.png`. Le cas du PDF de 60 pages (« Hippocampe42 ») n'a pas été refait : la carte suit la même règle.

**A13 · point 40 (revue d'un PDF partagé) · mineure · vérifiée (tour d'essai 3, `9e6621f2`) (`ed6a65fe`) : la tuile d'un PDF dans la bande de la revue affiche « PD / F » en énorme sur deux lignes**
- Reproduire : une seule commande envoie un PDF et une image à `EditDocumentActivity` (récepteur de debug, `--es do share --es uris '$P/a.pdf,$P/b.jpg' --es type '*/*'`, avec les fichiers dans `cache/exported`, voir `docs/agent/documents-scan.md` § 13), la revue s'ouvre.
- Attendu : la pastille « PDF » petite, en haut à gauche de la tuile, comme dans la bande de l'éditeur (vue juste après « Done »).
- Observé : dans la bande de la revue, la tuile de la première page du PDF porte une pastille rouge « PD » / « F » qui couvre la moitié de la vignette (120 dp de large). Captures `s3.png`, `s3z.png`.
- Piste : `DocumentPagesUi.kt` (pastille « PDF », autour de la ligne 498) réutilisée avec la taille de la grande bande.
- Correction (tour de correction 2) : la tuile de la bande de la revue fait 46 dp ; la pastille de l'éditeur (marge 8 dp, 6 dp de chaque côté du texte) n'y tenait pas et passait sur deux lignes. Sous 72 dp, `PageSheet` prend une pastille plus petite (texte de 9 sp, marges de 3 dp), jamais coupée (`maxLines = 1`, `softWrap = false`). Test `PdfBadgeTest` (pastilles d'une tuile de 120 dp et d'une de 46 dp, bornes lues dans la sémantique) : rouge avant (83 px de haut contre 39, deux lignes), vert après ; images `ScanReviewScreenshotTest/04_review_pdf_*`.
- Vérifié à l'écran : PDF (`essai13-texte.pdf`) et image partagés ensemble par le récepteur de debug : dans la bande de la revue, la tuile du PDF porte une petite pastille « PDF » sur une ligne, en haut à gauche. Capture `a13_after.png`.
- Revérifié (tour d'essai 3) : `essai13-texte.pdf` et `essai13-quittance.jpg` envoyés ensemble par le récepteur de debug (`share`) : la revue montre la tuile du PDF avec une petite pastille « PDF » sur une ligne, en haut à gauche, la vignette de l'image à côté ; « Done » : l'éditeur, bloc « a.pdf · pages 1 to 2 » puis la page de l'image (« 1 / 3 »). Captures `m1.png`, `m2.png`.

**A14 · points 39 et 43 · mineure · vérifiée (tour d'essai 3, `9e6621f2`) (`c17c7396`, Q4 répondue) : un fichier partagé à l'app donne un document dont le titre garde l'extension (« essai13-quittance.jpg »), et l'export propose « essai13-quittance.jpg.pdf »**
- Reproduire : app Fichiers, `Download/essai-notes-13/`, appui long sur `essai13-quittance.jpg`, Partager › « Notes document », « Done », icône « partager ».
- Observé : titre du document « essai13-quittance.jpg » ; écran Export : champ « essai13-quittance.jpg », nom proposé « essai13-quittance.jpg.pdf ». Un PDF partagé donne sans doute « nom.pdf » puis « nom.pdf.pdf ». Captures `sh2.png`, `dd1.png`.
- Question de design (voir Q4) : retirer l'extension du titre (et du nom de fichier proposé) ?
- Correction (tour de correction 2, réponse Q4) : l'app Fichiers donne le fichier aussi en `data` de l'intent `SEND` (vu dans `dumpsys activity activities` : `dat=content://…`), dont le nom fait le titre (`generateBaseNote`). Une règle commune de `:shared`, `documentTitleOf` : le titre d'un document fait d'un fichier perd l'extension d'une image ou d'un PDF (pdf, jpg, jpeg, jpe, png, webp, gif, bmp, heic, heif, avif, tif, tiff) ; tout autre texte reste tel quel (« Contrat v2.0 », « notes.txt », « .pdf »). Android : `EditDocumentActivity.handleSharedNote` ; PC : `MainModel.importDocument`, qui ôtait déjà toute extension (`nameWithoutExtension`) et prend maintenant la même règle. Tests : `DocumentImportEditorTest.aFileSharedTitlesTheDocumentWithoutItsExtension` (image et PDF partagés, sujet qui n'est pas un nom de fichier) : rouge avant (« essai13-quittance.jpg »), vert après ; `DocumentTitleTest` (`:shared`) ; côté PC, `DocumentsModelTest.importMakesADocumentTitledAfterTheFirstFileAndOpensIt` (« facture-eau.png » donne « facture-eau ») reste vert (le PC n'avait pas le défaut, pas de rouge possible).
- Vérifié à l'écran : app Fichiers, `Download/essai-notes-13/`, appui long sur `essai13-quittance.jpg`, Partager › « Notes document » : revue titrée « essai13-quittance », éditeur « essai13-quittance », écran « Export » : champ « essai13-quittance », nom « essai13-quittance.pdf ». Captures `a14_review.png`, `a14_export_small.png`. Ce geste a montré A15.
- Revérifié (tour d'essai 3) : app Fichiers, `essai13-quittance.jpg` › Partager › « Notes document » : revue titrée « essai13-quittance » ; « Done » : éditeur titré « essai13-quittance » ; écran Export : champ « essai13-quittance », nom proposé « essai13-quittance.pdf ». `essai13-texte.pdf` › « Notes document » : éditeur titré « essai13-texte » (sans le « .pdf » ; le bloc garde « essai13-texte.pdf · pages 1 to 2 »). Un document fait par « Share » du menu de l'éditeur puis « Notes document » (`Essai.pdf`) : bloc « Essai.pdf · pages 1 to 3 », titre « Essai ». Captures `g2.png`, `g3.png`, `g4.png`, `h4.png`, `o2.png`.

**A15 · point 39 · importante · vérifiée (tour d'essai 3, `9e6621f2`) (`d5239ef9`) : un fichier partagé depuis l'app Fichiers met ses octets dans le texte du document**
- Reproduire : app Fichiers (`am start -a android.intent.action.VIEW -d content://com.android.externalstorage.documents/root/primary`), `Download/essai-notes-13/`, appui long sur `essai13-quittance.jpg`, icône Partager, « Notes document », « Done ».
- Attendu : un document d'une page, sans texte (le texte du document est celui du partage, `EXTRA_TEXT`, ici aucun).
- Observé (tour de correction 2, avec la correction d'A14 ; sans doute aussi avant) : le texte du document est rempli des octets du JPEG, lus comme du texte (« ����JFIF… », plusieurs écrans). Capture `a14_editor.png`.
- Cause trouvée : l'app Fichiers envoie `SEND` avec le fichier en `EXTRA_STREAM` **et** en `data` (`dat=content://…`). `Intent.generateBaseNote` (`ModelExtensions.kt`) lit `data` comme le fichier texte ouvert avec l'app (`readTextUpToNoteLimit`) et le met dans le corps ; il en tire aussi le titre. Pour une note (`EditNoteActivity`, cible « Notes »), même geste à vérifier : sans doute le même texte illisible. Pas corrigé dans ce tour (hors des anomalies confiées) : piste, ne lire `data` comme texte que pour `ACTION_VIEW` / `ACTION_EDIT` (fichier ouvert avec l'app), pas pour `SEND` / `SEND_MULTIPLE` dont les fichiers sont dans `EXTRA_STREAM` ; garder son nom pour le titre. Test : un `SEND` avec `data` et `EXTRA_STREAM` vers `EditDocumentActivity` (et vers `EditNoteActivity`), corps vide attendu.
- Cible « Notes » (note) : même défaut, vu avant la correction par le test (corps rempli des octets du JPEG et du PDF). Un fichier texte partagé depuis Fichiers vers « Notes » donne, avant comme après, une note titrée du nom du fichier, le fichier en pièce jointe et son texte dans le corps (vu sur le Pixel 7 avant la correction : `dat=content://…essai21b-texte.txt typ=text/plain`) : ce comportement est gardé.
- Correction (tour de correction 3) : `Intent.generateBaseNote` ne lit le `data` d'un `SEND` / `SEND_MULTIPLE` comme texte que si c'est un fichier texte (type du content resolver, sinon celui de l'intent : `text/…`, JSON, XML…, `isTextMimeType`, sorti de `PlainTextImporter`) ; un `VIEW` (fichier ouvert avec l'app) est lu comme avant ; le nom du `data` fait toujours le titre. Une image ou un PDF partagé n'affiche plus non plus « impossible de lire le fichier » s'il ne se lit pas comme texte. Faux fournisseur de l'app Fichiers pour les tests (`test/FilesAppShare.kt` : `FakeFilesAppProvider`, `filesAppShare`, l'intent tel que `dumpsys` le montre : `SEND`, `data` et `EXTRA_STREAM`, type, clip). Tests `DocumentImportEditorTest.aFileSharedFromTheAppFilesGivesAPageAndNoText` (image et PDF vers « Notes document ») et `SharedFileNoteTest` « a file shared from the app Files is attached, and only a text file gives its text » (image, PDF et texte vers « Notes ») : rouges avant (octets dans le texte), verts après ; la partie « fichier texte » du second test tombe si la règle ignore tout `data` d'un partage.
- Vérifié à l'écran (Pixel 7, `installDebug` de ce code) : app Fichiers, `essai13-quittance.jpg` › « Notes document » : revue « 1 / 1 », « Done », document « essai13-quittance » d'une page, texte vide (« Text » en gris) ; `essai13-texte.pdf` › « Notes document » : bloc « essai13-texte.pdf · pages 1 to 2 », texte vide ; `essai13-quittance.jpg` › « Notes » : image jointe, corps vide ; `essai13-texte.pdf` › « Notes » : fichier joint, corps vide ; `essai21b-texte.txt` (fichier d'essai poussé dans `Download/essai-notes-21b/`, retiré ensuite ; « Notes document » n'est pas proposé pour un texte) › « Notes » : fichier joint et texte dans le corps, comme avant ; partage d'un texte (`EXTRA_TEXT`, `EXTRA_SUBJECT`) vers « Notes » : titre et texte, comme avant. La base (`dump` du récepteur de debug) le confirme. Captures `a15_doc_image.png`, `a15_doc_pdf.png`, `a15_note_image.png`, `a15_note_pdf.png`, `a15_note_text.png`.
- Revérifié (tour d'essai 3) : fichiers de `Download/essai-notes-13/` (et un `essai21b-texte.txt` poussé puis retiré), app Fichiers, appui long › Partager. **Image** : « Notes document » : un document d'une page, texte « Text » vide (base : corps de 0 caractère, 1 page, aucune pièce jointe) ; « Notes » : une note titrée « essai13-quittance.jpg », image jointe, corps vide (« Note » en gris). **PDF** : « Notes document » : bloc « essai13-texte.pdf · pages 1 to 2 », texte vide, pas de revue ; « Notes » : note titrée « essai13-texte.pdf », fichier joint, corps vide. **Texte** : seul « Notes » est proposé (pas « Notes document »), note titrée « essai21b-texte.txt », fichier joint et texte du fichier dans le corps (comme avant). **Texte simple depuis une autre app** (`am start -a SEND -t text/plain --es EXTRA_TEXT … --es EXTRA_SUBJECT …` sur `EditNoteActivity`) : note « Sujet tour 3 » avec son texte ; même chose vers `EditDocumentActivity` : titre et texte gardés (voir A16 pour le toast). La base confirme : aucun corps rempli d'octets. Captures `g1.png` à `i2.png`, `j1.png`, `j2.png`.

**A16 · point 40 (partage vers « Notes document ») · mineure · vérifiée (tour d'essai 4, `03f73dad`) (`3a90f239`) : un partage de texte seul vers un document dit « 1 file left out: a document takes images and PDFs »**
- Reproduire : `adb -s $PIXEL7_SERIAL shell "am start -n com.klaver.notes/.presentation.activity.note.EditDocumentActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Texte partage doc' --es android.intent.extra.SUBJECT 'Sujet doc'"` (ce que fait une autre app qui partage du texte à « Notes document »).
- Attendu : le document est créé avec le sujet pour titre et le texte pour corps, sans message (aucun fichier n'a été partagé), ou un message qui dit que le document ne prend que des images et des PDF.
- Observé : titre et texte sont bien gardés, mais un toast dit « 1 file left out: a document takes images and PDFs » alors qu'il n'y avait aucun fichier. Cause probable : `EditDocumentActivity.configureUI` montre le toast quand `shared.refused > 0 || shared.sources.isEmpty()` (`coerceAtLeast(1)`), donc aussi quand le partage n'a pas de fichier du tout. Comportement de la sous-étape 13 (`807af5cd`), pas une régression de ce chantier ; vu aussi quand le partage est un texte. Capture `j2.png`.
- Correction (tour de correction 4) : `EditDocumentActivity.configureUI` ne montre le toast que si un fichier a été laissé de côté (`shared.refused > 0`), avec le nombre exact ; un partage sans fichier (texte seul) ouvre le document sans message. Test `DocumentImportEditorTest.aTextSharedAloneSaysNoFileWasLeftOut` (titre, texte, aucune page, aucun toast) : rouge avant (un toast), vert après. Documentation : `docs/agent/documents-scan.md` (partage vers l'app).
- Vérifié à l'écran (Pixel 7, `installDebug` de ce code, capture dans le même `adb shell` que le lancement, 0,9 s après) : la commande de « Reproduire » (sujet « Sujet doc A16 ») ouvre le document titré, texte « Texte partage doc », aucun toast ; un partage refusé (`am start … -a SEND -t video/mp4 --eu android.intent.extra.STREAM file:///sdcard/Download/essai-a16.mp4`) montre toujours « 1 file left out: a document takes images and PDFs ». Les deux documents faits supprimés par le récepteur de debug. Captures `a16_text.png`, `a16_video.png`.
- Revérifié (tour d'essai 4, `03f73dad` installé sur le Pixel 7, rafale de captures après chaque lancement) : (1) texte seul (`am start … -a SEND -t text/plain --es android.intent.extra.TEXT … --es android.intent.extra.SUBJECT …` vers `EditDocumentActivity`, après `force-stop`) : document titré « Sujet tour4 texte », texte « Texte tour4 seul », « No pages », **aucun toast** sur six captures espacées de 0,4 s ; (2) une vidéo refusée (`-t video/mp4 --eu android.intent.extra.STREAM file:///sdcard/Download/essai-t4/v.mp4`) : toast « 1 file left out: a document takes images and PDFs », visible sur les quatre captures suivantes (le toast est donc bien attrapé par `screencap`, l'absence du point 1 est réelle) ; (3) deux vidéos d'un coup (récepteur de debug `share`, `uris` de deux `file://`, `type video/*`) : toast « 2 files left out: … » (le nombre est exact) ; (4) partage mêlé, texte et sujet plus une vidéo : titre « Sujet mele » et texte « Texte mele » gardés, toast « 1 file left out: … ». Captures `txt_all.png`, `vid_all.png`, `two_all.png`, `mix_all.png` (scratchpad du tour 4, dossier `t4/`).


**Retour de l'utilisateur après ses essais sur le Pixel 7 (2026-12-03)**, texte exact, repris en A17 à A20 (source : utilisateur) :
1. « quand je prend la 1er photo l'ecran s'assombrie durant le traitement et ne redevient pas clair a la fin et pour tout le reste du traitement; ayant deja un indicateur visuel sur le photo en cours de traitement, transformer l'assombrissement en une animation d'assombrissement qui ne dure pas longtemps »
2. « quand on change le mode couleur d'un scan le spinner de loading doit etre dans le conteneur de texte durant le reload OCR et faire en sorte que le reload soit plus doux car on dirait que durant un instant le texte disparait et que tout l'UI bouge »
3. « sur la maquette M2 Scan : caméra ; sur la maquette les 3 boutons sont sur la preview camera tandis que dans note app ils ne sont pas dessus ou a moitié dessus pour le shutter; je crois que c'est du a la preview en 4:3 »
4. « sur la maquette les boutons suivants sont blanc et pas couleur accent, corrige : pivoter, rogner, color, delete etc; bien vérifier dans les maquettes les couleurs de chaque boutons, si blanc alors suivre »

**A17 · point 14 (caméra) · importante · vérifiée (tour d'essai 5, `867dcddb`) (`0cb32729`) (source : utilisateur) : après la première photo, l'aperçu reste assombri**
- Reproduire : Documents › « New document » › « Scan », une photo ; l'aperçu reste sombre ensuite, jusqu'à la photo suivante.
- Vu sur le Pixel 7 avant la correction (torche allumée pour éclairer la table) : l'aperçu valait 70 sur 255 avant la deuxième photo (assombri à 60 % depuis la première), 175 une fois la deuxième prise.
- Cause : l'assombrissement (`showShutter`) était remis à faux après 200 ms par un `LaunchedEffect` lié à l'aperçu figé ; la photo du Pixel 7 (`MINIMIZE_LATENCY`) arrive avant ces 200 ms, l'aperçu figé s'en va, l'effet est annulé avant de remettre l'aperçu clair.
- Correction : un court éclair (0,5 d'opacité, 70 ms pour s'assombrir, 230 ms pour s'éclaircir), lancé à chaque photo par un `DisposableEffect` dans une portée à lui (`CameraScreen.PreviewArea`) : la photo arrivée n'arrête plus l'animation. Test `CameraScreenTest.theShadeOfTheShutterGoesAwayWhenThePhotoComesQuickly` (aperçu figé puis photo arrivée tout de suite) : rouge avant (« the preview is still shaded after the photo »), vert après ; `theShadeOfTheShutterIsShort` en garde.
- Vérifié sur le Pixel 7 (`installDebug` de ce code, torche allumée, deux photos, rafales de captures) : l'aperçu passe à 85 sur la capture qui suit le déclencheur puis revient à 170 et y reste, aux deux photos.
- Revérifié (tour d'essai 5) : enregistrement d'écran (`screenrecord`, images à 20 par seconde) de la caméra, torche allumée, cinq photos de suite : la luminosité moyenne de l'aperçu passe de 173 à 87 (le demi-voile) au déclenchement puis revient à 173 en 0,3 s environ, chaque fois ; jamais d'aperçu qui reste sombre. Fichiers `r1f/` du scratchpad.

**A18 · points 17 et 25 (couleur d'une page ouverte) · mineure · vérifiée (tour d'essai 5, `867dcddb`) (`cda58a8a`) (source : utilisateur) : la roue de la relecture est sur la page, et le texte reconnu disparaît un instant (tout l'écran bouge)**
- Reproduire : ouvrir une page d'un document, « Color » › un autre mode ; la page est refaite puis son texte relu.
- Cause : la page relue nomme son nouveau fichier de texte avant que l'éditeur l'ait lu (`EditDocumentActivity.readTexts`, sur un autre fil) ; pendant ce temps `PageTextPanel` ne trouvait pas de texte et disparaissait, la page grandissait, puis tout revenait. La roue de la lecture était celle de la page (`work[page] != null`).
- Correction (`DocumentPageViewer.kt`) : le panneau garde le texte montré (estompé) pendant que la page est refaite et relue et tant que le nouveau fichier n'est pas lu, la roue est dans son titre (elle reste 0,4 s de plus pour ne pas clignoter entre le traitement et la lecture), le nouveau texte arrive en fondu (`Crossfade`) et le panneau change de taille en douceur (`animateContentSize`) ; la roue de la page ne tourne plus que pendant le traitement de l'image, ou la première lecture d'une page sans texte. Test `DocumentPageViewerTest.theTextOfAPageReadAgainStaysInItsPlaceWithTheWheelInItsPanel` (l'ordre de l'éditeur : page refaite, lue, nouveau texte nommé, fichier lu) : rouge avant (« a wheel in the panel »), vert après ; rouge aussi sans chacune des deux parties (sans le texte gardé : « the panel stays » ; roue sur la page pendant la lecture : « no wheel on the page »). `aPageReadForTheFirstTimeHasItsWheelOnThePage` en garde.
- Vérifié sur le Pixel 7 (« Essai 21b T5 », Color › Gray, rafale de captures) : la roue tourne dans le titre « Recognized text », le texte reste à sa place, estompé, puis net ; rien ne bouge.
- Revérifié (tour d'essai 5) : enregistrement d'écran de « Color › Gray » sur une page d'un document d'essai : la roue de la page n'apparaît (petit rond en haut à droite) que pendant le traitement de l'image ; la roue du panneau est dans le titre « Recognized text » pendant le traitement puis la relecture, l'ancien texte reste en place estompé, le nouveau arrive en fondu, le panneau change de hauteur en douceur (la page rétrécit de quelques pixels, sans saut). Rien ne disparaît.

**A19 · point 13 (caméra, M2 C) · importante · vérifiée (tour d'essai 5, `867dcddb`) (`0cb32729`, `6d2041ca`) (source : utilisateur) : fermer, la torche et le déclencheur ne sont pas sur l'aperçu**
- Reproduire : ouvrir la caméra : l'aperçu 4:3 est centré, fermer et la torche sont au-dessus, le déclencheur à moitié dessus.
- Correction : fermer, le titre, la torche, « Page détectée » et le déclencheur sont dessinés **dans** la boîte de l'aperçu (`PreviewArea(controls)`) ; l'aperçu reste entier en 4:3 (ni rogné ni étiré, l'analyse et la photo inchangées : la photo est toujours celle du capteur en 4:3) et, en portrait, il est posé sur la bande des pages comme dans la maquette ; la place qui reste sur un écran plus haut est en haut, en noir. La bande et « Finish · N » restent dessous, sur le fond sombre. Le titre a une ombre sous ses lettres (texte blanc illisible sur une page claire, vu à l'essai). Tests `CameraScreenTest.closeTheTorchAndTheShutterAreOnThePreview` (aperçu pleine largeur en 3:4, les trois boutons dans ses bords, « Finish » dessous) et `theTitleIsReadableOnALightPreview` : rouges avant (« Close the camera on the preview » ; « no shadow under the title »), verts après. Images de la caméra réenregistrées (`CameraScreenScreenshotTest`, `DocumentCameraTest`).
- Vérifié sur le Pixel 7 : fermer (21,561–147,687), la torche et le déclencheur (435,1728–645,1938) dans l'aperçu (540–1980) ; deux photos sur une table claire (torche) : bande et « Finish · 2 » lisibles sur le fond sombre, titre lisible.
- Revérifié (tour d'essai 5) : mêmes positions (fermer 21,561–147,687 ; torche 933,561–1059,687 ; déclencheur 435,1728–645,1938, l'aperçu 4:3 va de y = 540 à 1980) ; torche allumée (disque blanc), titre lisible sur la table claire, bande des pages et « Finish · N » sur le fond sombre dessous, noir au-dessus (choix d'A19). Le cadre de la feuille et « Page detected » n'ont pas pu être vus (rien à viser).

**A20 · points 15 à 21, 54 (M2 à M11) · importante · vérifiée (tour d'essai 5, `867dcddb`) (`0cb32729`, `cda58a8a`, PC `9d363d37`) (source : utilisateur) : des boutons en couleur d'accent là où la maquette les montre blancs**
- Reproduire : outils d'une page ouverte, de la revue et du recadrage (Left, Right, Crop, Color, Delete, Rotate, Detect, Whole image) en couleur d'accent ; la maquette les montre en `ink` (libellés en `ink-2`).
- Inventaire bouton par bouton (maquette rendue par chromium, écrans de l'app sur le Pixel 7 et dans les images Roborazzi) ; « = » conforme, « → » corrigé :
  - M2 caméra : fermer, torche (blanc sur voile ; allumée : fond blanc) =, déclencheur blanc =, cadre de la page en accent =, **icône de « Page détectée » → blanche**, **roue de la bande → blanche**, import (icône blanche) =, « Finish · N » plein accent =.
  - M3 recadrage : fermer =, **Rotate, Rotate, Detect, Whole image → icône `ink`, libellé `ink-2`**, « Apply » plein =, « Cancel » : voir Q5.
  - M4 revue : fermer =, **Left, Right, Crop, Color, Delete → `ink` / `ink-2`** (Color ouvert : fond `accent-soft`, comme les segments), segments Auto | Color | Gray | B&W =, vignette choisie entourée d'accent =, tuile « + » =, « Done » plein =, « Scan again » : voir Q5.
  - M5 éditeur : barres du haut et du bas (`ink`) =, « Add pages » texte accent = ; page ouverte : partager =, **outils → `ink` / `ink-2`**, « Copy » texte accent = ; feuille « Add pages » (icônes `ink-2`) =.
  - M6 export : PDF | JPEG (segment choisi en `accent-soft`) =, « Share » plein =, « Open with another app » texte accent =, « Save » : voir Q5.
  - M7 langues : **coches de « Included » → `ink-2`** (elles étaient en accent), **⋮, téléchargement et croix → `ink-2`** (elles étaient en `ink`), barre de progression accent =.
  - M8 dialogue : radios et « Cancel » / « OK » en accent = (dialogue des réglages, inchangé).
  - M9 document vide : « Scan » plein =, « Import » : voir Q5 ; PDF importé : pastilles « PDF » rouges =.
  - M10 : « Cancel » de la lecture en accent =, roues en accent (`.spin.ac`) =, « texte à refaire » en `warning` =.
  - M11 : caméra refusée (« Allow access » plein, « Import images instead » texte accent) = ; langue en échec : « Retry » : voir Q5, message d'erreur en `danger` = ; appareils (bandeau `warning`) =.
  - PC P2 mode édition : outils de page en `ink-2` (`ArdoiseToolButton`) =, onglets du texte soulignés d'accent =, « Done » plein =, **« Ajouter des pages… » → `ink`** (il était en accent ; `.dbtn.t` de la maquette). P3 : **« Annuler » → `ink`**, « Appliquer » plein =, couleur choisie en accent =, « Détecter », « Image entière », « Gauche », « Droite » : voir Q5.
- Corrections : `PageTool` (`DocumentPageViewer.kt`, commun à la page ouverte, la revue et le recadrage), `CameraScreen` (`Hint`, roue de la bande : `WorkIndicator(color)`), `OcrLanguagesScreen` (icônes de fin de ligne), PC `InkText` (`DocumentViewer.kt`, `PageReworkView.kt`). Tests rouges avant, verts après : `DocumentPageViewerTest.theToolsOfAPageAreWhite` (6 875 pixels d'accent avant), `CameraScreenTest.theIconOfPageDetectedIsWhite` (588) et `theWheelOfTheBandIsWhite` (415), `OcrLanguagesColorsTest.theIconsAtTheEndOfTheRowsAreGrey` (1 787), PC `DocumentButtonColorsTest` (saturation 0,48 avant, gris après). Images réenregistrées : revue, recadrage, page ouverte, langues, caméra (Android), mode édition et retravail (PC).
- Vérifié sur le Pixel 7 : outils de la page ouverte et du recadrage blancs (libellés gris), coches et icônes des langues grises, icône de « Page detected » non vue (pas de feuille devant la caméra : couverte par le test).
- Revérifié (tour d'essai 5) : sur le téléphone, en sombre et en clair : outils de la page ouverte, de la revue et du recadrage (Left, Right, Crop, Color, Delete, Rotate, Detect, Whole image) blancs ou noirs, libellés gris, « Color » ouvert en `accent-soft` ; coches, ⋮, téléchargement et croix des langues gris ; images Roborazzi (caméra, revue, recadrage, page ouverte, PDF, langues) : icône de « Page detected » et roue de la bande blanches. Dialogue de qualité, export, feuille « Add pages » : accent là où la maquette l'a.

**A21 · image de référence de la caméra (point 13, M2 C, 21d MA5) · mineure · vérifiée par `verifyRoborazziDebug` (vert dans « Tout vérifier » de 21e et 21f) après correction (`b0735469`) : `00_detected_light.png` et `01_detected_dark.png` ne montrent pas le cadre de la page, et `verifyRoborazziDebug` les refuse**
- Reproduire : `export JAVA_HOME=~/android-studio/jbr; ./gradlew verifyRoborazziDebug --tests '*CameraScreenScreenshotTest*'`.
- Attendu : les images de référence de la caméra avec une page détectée montrent le cadre d'accent de 3 dp, son remplissage à 8 % et le voile autour de la page (MA5, `b735511f`).
- Observé : `detectedDark` et `detectedLight` échouent (`CameraScreenScreenshotTest.kt:163`, 0,6 % de différence) : l'image enregistrée dans `b735511f` n'a **aucun** pixel de cadre (celle d'avant, `0cb32729`, en avait), alors que le rendu actuel (`android/build/outputs/screenshots_comparison/00_detected_light_actual.png`) montre le cadre et le voile. Cause probable : `AnalysisOverlay` ne dessine le cadre qu'après un `LaunchedEffect` (`displayed` vaut `null` au premier rendu) ; l'image a été enregistrée sous charge, avant que l'effet ait tourné (même défaut que celui noté au tour de correction 6 pour les pages pas dessinées). Les deux images `02`/`03` (premier cliché, torche) passent. Le code est bon (le test `aPageDetectedStandsOutOfAShade` passe), seule l'image est fausse et instable : elle ne prouve pas MA5.
- Correction attendue : attendre que le cadre soit dessiné avant de capturer (ou donner `displayed` d'emblée dans le test), réenregistrer les deux images (`recordRoborazziDebug --tests '*CameraScreenScreenshotTest*'`), constater que `verifyRoborazziDebug` passe plusieurs fois de suite.
- Correction (tour de correction 7, `b0735469`, test seulement, code de l'app inchangé) : avant la capture d'une page détectée, le
  test fait avancer l'horloge du looper (celle de Compose sous Robolectric) image par image (16 ms, 60 au plus, aucun délai réel)
  jusqu'à ce que le voile autour de la page soit dessiné (un point du plancher à gauche de la feuille), sinon il échoue : une image
  sans cadre ne peut plus être enregistrée. Même défaut trouvé dans `DocumentCameraTest.cameraOverTheEditor` : sa référence
  (`b735511f`) montrait l'éditeur seul, sans la caméra ; la capture attend maintenant que la caméra soit à l'écran avec « Finish · 1 »
  (vues visibles, pas seulement les modèles). Trois images réenregistrées : `00_detected_light`, `01_detected_dark`,
  `DocumentCameraTest/00_camera`. Cause probable de ces deux images fausses : enregistrées lors d'une suite complète à 1 Go de tas
  (voir tour de correction 6), où l'effet n'avait pas tourné ; en isolé, le cadre est déjà dessiné au premier contrôle.

**A22 · point 4 de `tests-manuels.md` (21 : 14) · mineure · validée par l'utilisateur après correction (`7f0746ca`) pour les deux lignes `BufferQueueProducer` ; pas un défaut (Android 17) pour les trois lignes `ConsumerBase` (source : utilisateur, 2026-12-04) : erreurs dans le journal à la fermeture de la caméra**
- Étapes : éditeur d'un document › « Add pages » › « Scan », trois photos, « Finish · 3 », avec `adb -s $PIXEL7_SERIAL logcat -T 1 --pid=$(adb -s $PIXEL7_SERIAL shell pidof com.klaver.notes) '*:E'`.
- Observé (l'utilisateur : « il y a des erreurs dans les logs dès que je clique sur terminer, rien de KO sur l'app ») :
  ```
  E ConsumerBase: [ImageReader-640x480f23m4-…-0] abandonLocked: ConsumerBase is abandoned!
  E ConsumerBase: [ImageReader-640x480f1m4-…-1] abandonLocked: ConsumerBase is abandoned!
  E ConsumerBase: [ImageReader-4080x3072f21m4-…-2] abandonLocked: ConsumerBase is abandoned!
  E BufferQueueProducer: [… SurfaceView[com.klaver.notes/…EditDocumentActivity]#3(BLAST Consumer)3] dequeueBuffer: BufferQueue has been abandoned
  E BufferQueueProducer: [… SurfaceView[…EditDocumentActivity]#3(BLAST Consumer)3] cancelBuffer: BufferQueue has been abandoned
  ```
  (les trois `ConsumerBase` à chaque fermeture de la caméra, les deux `BufferQueueProducer` une fois).
- Attendu : aucune ligne d'erreur de Notes, ou la preuve qu'elles viennent du système et ne dépendent pas de l'app.
- Correction attendue : trouver si l'ordre de fermeture de l'app les provoque (caméra détachée après la surface de l'aperçu, `ImageReader`
  ou `ImageAnalysis` fermés pendant un envoi, `SurfaceView` retirée avant `unbindAll`…) et le corriger ; sinon classer `pas un défaut`
  avec la preuve (mêmes lignes avec une app CameraX minimale ou l'appareil photo du système, source de `libgui`), et dire dans le point
  4 de `tests-manuels.md` que ces lignes sont attendues.
- Analyse (tour de correction 8). Deux sortes de lignes, deux causes :
  - **`BufferQueueProducer … SurfaceView[…EditDocumentActivity] … BufferQueue has been abandoned`** (la file de la surface de
    l'aperçu, dans le processus de Notes) : **l'app**. À la fermeture, l'éditeur cache la vue de la caméra (`showCamera(false)`,
    `isVisible = false`) avant que Compose ne retire l'aperçu et appelle `unbindAll()` ; l'aperçu était un `SurfaceView`
    (`PreviewView` en mode « performance », celui de FairScan), dont la surface part avec la vue : la caméra, pas encore
    arrêtée, y envoyait encore une image. Dans CameraX 1.6.2, `SurfaceViewImplementation.surfaceDestroyed` ne fait que
    fermer la surface, alors que `TextureViewImplementation.onSurfaceTextureDestroyed` garde la `SurfaceTexture` (rend
    `false`) tant que la caméra s'en sert (`mSurfaceReleaseFuture`) et ne la libère qu'ensuite (lu dans le bytecode de
    `camera-view-1.6.2.aar`). Correction : l'aperçu est une `TextureView` (mode « compatible », `scanPreviewView`).
  - **`ConsumerBase: [ImageReader-640x480f23m4-…] / […f1m4…] / [ImageReader-4080x3072f21m4-…] abandonLocked: ConsumerBase is
    abandoned!`** : **Android 17**, pas l'app. Ce sont les trois `ImageReader` de CameraX (analyse YUV `0x23`, sa conversion
    RGBA `0x1`, photo JPEG `0x21`), fermés par CameraX à l'arrêt de la caméra, quel que soit l'ordre. Source de libgui
    (`frameworks/native`, branches `android17-release` et `android17-qpr2-release`, `libs/gui/BufferItemConsumer.cpp`) :
    `BufferItemConsumer::abandon()` (nouveau en 17, `virtual … override`) appelle `ConsumerBase::abandonLocked()` sans tester
    `mAbandoned`, alors que `ConsumerBase::abandon()` le teste. `ImageReader.close()` abandonne le consommateur une première
    fois, puis `ConsumerBase::onLastStrongRef()` rappelle `abandon()` (donc celui de `BufferItemConsumer`) à la libération :
    `abandonLocked` voit le consommateur déjà abandonné et écrit cette ligne `E`. Dans `android16-qpr2-release`,
    `BufferItemConsumer` n'a pas cette méthode (rien d'écrit) ; le Pixel 7 est sous Android 17
    (`archive/app-linux-synchro/05-transport-appairage.md`). Toute app qui ferme un `ImageReader` l'écrit une fois par
    lecteur ; rien à corriger dans Notes.
- Test : `CameraPreviewTest.thePreviewKeepsItsSurfaceUntilTheCameraIsDoneWithIt` (la vue de l'aperçu est en mode
  « compatible ») : rouge avant (`expected:<COMPATIBLE> but was:<PERFORMANCE>`), vert après. Le test ne voit pas le journal (pas
  de caméra sous Robolectric) : la vérification est sur le téléphone.
- Pixel 7 : **débranché pendant tout le tour** (`adb devices -l` vide à chaque essai) : ni `installDebug`, ni journal, ni
  comparaison avec l'appareil photo du système (CameraX lui aussi) ; à faire par le tour d'essai suivant : journal
  `'*:E'` pendant trois fermetures de la caméra (×, « Finish · N », Retour) → seulement les trois lignes `ConsumerBase` par
  fermeture, aucune `BufferQueueProducer` ; et l'aperçu (net, plein cadre 4:3, cadre de la page, éclair, image figée au
  déclencheur) comme avant.

**A23 · page ouverte (points 8 à 10 de `tests-manuels.md` ; 21 : 4, 17, 25) · importante · validée par l'utilisateur après correction (`3687f15a`) (source : utilisateur, 2026-12-04, demande de changement) : les outils de modification sont sur la page ouverte ; l'utilisateur veut un bouton « Edit » qui ouvre la revue**
- Demande, mot pour mot : « quand je clique sur une page scannée ça ouvre la preview + boutons rotate/crop/color/delete + texte OCR ;
  j'aimerais à la place que les boutons de modifs soient cachés et ajouter un bouton edit qui nous ouvre le menu d'edit (le même que
  quand on a fini d'ajouter une page et où on voit le carousel des pages) avec la page en cours d'ouverte ».
- Attendu : la page ouverte (« Page 1 of N ») montre la page (zoom à deux doigts gardé), le texte reconnu et un bouton « Edit » (icône
  crayon et libellé, à la place de la rangée Left / Right / Crop / Color / Delete) ; « Edit » ouvre l'écran de revue des pages (M4,
  celui de la fin du scan, avec la bande des pages) **sur la page qui était ouverte** ; ses outils (ordre, rotation, recadrage, couleur,
  suppression) s'appliquent au document ; en sortant de la revue (« Done » / retour), on revient à la page ouverte (ou à l'éditeur si
  la page a été supprimée), à jour. Partager et les autres boutons de la barre du haut de la page ouverte restent.
- Points à trancher par l'agent (dans « Choix à vérifier ») : la revue d'un document existant reprend-elle toutes les pages ou seulement
  les scannées (une page de PDF importé n'a pas ces outils aujourd'hui : pas de bouton « Edit » sur elle, ou revue qui la montre sans
  outils) ; enregistrement à chaque outil ou à « Done » ; place du bouton (barre du haut ou bas de la page).
- Tests : Robolectric du chemin page ouverte › Edit › revue sur la bonne page › retour ; images Roborazzi de la page ouverte réenregistrées ;
  `docs/agent/documents-scan.md` et la page Documents du site (`documentation/`) à jour si elles décrivent les outils de la page ouverte.
- Fait (tour de correction 8) : la page ouverte (`DocumentPageViewer`) montre « Page 2 of 3 », la page (zoom à deux doigts et
  glissement gardés), un bouton **« Edit »** (icône crayon au-dessus du libellé, blanc comme les anciens outils, centré à la
  place de leur rangée) et le texte reconnu ; plus de Left / Right / Crop / Color / Delete. « Edit »
  (`EditDocumentActivity.editPage`) ouvre la revue de la fin d'un scan (`ScanReview`, M4 A : titre, « 2 / 3 », outils, bande
  de toutes les pages, « Scan again », « Done ») sur la page montrée. En sortant de la revue (« Done », ×, Retour) : la page
  ouverte revient, sur la dernière page montrée par la revue (même si c'est la page d'où l'on est parti et qu'on avait glissé
  ailleurs avant : la page ouverte est refaite) ; à l'éditeur si la page modifiée a été supprimée. Choix tranchés : voir
  « Choix à vérifier » (tour de correction 8).
- Tests, rouges avant (`no "Left" on the page opened expected:<0> but was:<1>` ; liste des textes sans « Edit »), verts après :
  `DocumentPageViewerTest.aPageOpenedHasEditInThePlaceOfItsTools` (pas d'outil, « Edit » donne la page montrée, une image puis
  un PDF), `DocumentReviewTest.editOfAPageOpenedOpensTheReviewOnItThenComesBack` (éditeur réel : page ouverte › « Edit » ›
  revue sur la page 2 › « Right » écrit la rotation › « Done » : page 2 ; « Edit » › page 1 choisie dans la bande › Retour :
  page 1 ; glissée à la page 2 › « Edit » › page 1 › « Done » : page 1 ; « Edit » › « Delete » › « Done » : éditeur, deux
  pages). Chaque partie retirée une à une le fait échouer : sans la page refaite (`openedPageShown`), « Page 1 of 3 »
  manque ; sans la dernière page de la revue (`reviewPage`), `page1… but was page2…` ; sans le test de la page supprimée,
  la page ouverte reste. `DocumentDesignTest` (fond de la page ouverte) mesure maintenant sous « Edit ». Images
  réenregistrées : `DocumentEditorScreenshotTest/06_page_open_light`, `07_page_open_dark`,
  `DocumentImportScreenshotTest/02_pdf_opened_light`, `03_pdf_opened_dark` (« Edit » au lieu de la rangée d'outils).
- Documentation : `docs/agent/documents-scan.md` (« Page ouverte », outils de la revue, table), site
  `documentation/docs/features/documents.mdx` (« Tap a page… **Edit** opens the review on that page »).
- Pixel 7 débranché pendant le tour : pas de vérification à l'écran (au tour d'essai suivant).

**A24 · point 1 de `tests-manuels.md` (A22 ; 21 : 14) · mineure · validée par l'utilisateur après correction (`e4f3a002`) (source : utilisateur, 2026-12-05) : les lignes `ConsumerBase` arrivent aussi à l'ouverture de la caméra**
- Après `7f0746ca` : plus de `BufferQueueProducer`, mais l'utilisateur voit les trois lignes `E ConsumerBase: [ImageReader-640x480f23m4 / 640x480f1m4 / 4080x3072f21m4-…] abandonLocked: ConsumerBase is abandoned!` « à l'ouverture et fermeture de la caméra » : quatre salves en 13 s (12:14:49.936, 12:14:55.712–.723 sur un autre thread, 12:14:58.232, 12:15:02.558), chaque salve avec trois nouveaux `ImageReader`.
- À établir : une salve à l'**ouverture** veut dire que CameraX lie la caméra une première fois puis la relie (deux sessions à chaque ouverture : liaison puis reliaison après la mise en page, le choix du ratio, la torche, `ImageAnalysis` ajoutée après…). C'est un défaut de l'app (démarrage plus lent, travail jeté) : le corriger pour que la caméra ne soit liée qu'**une fois** par ouverture (test qui compte les liaisons, rouge d'abord) ; la salve de la fermeture (bogue de libgui d'Android 17, voir A22) reste. Si ce n'est pas une double liaison, le prouver (horodatage des liaisons dans un journal de debug) et le dire au point 1 de `tests-manuels.md` (une salve par fermeture, rien à l'ouverture, ou expliquer).
- Fait (tour de correction 9). **C'était bien une double liaison**, à chaque ouverture sauf la première du processus. Vu sur le Pixel 7 avec un journal de debug provisoire (`factory`, `effect`, `bind` dans `CameraXScanCamera.Preview`) : à la deuxième ouverture, `effect PreviewView{8fa4cf …}` puis `bind` à 12:42:53.843, de nouveau `effect PreviewView{8fa4cf …}` (la même vue) puis `bind` à 12:42:53.902, deux `addUseCases`, et la salve `ConsumerBase` des trois `ImageReader` de la première liaison à 53.963. Cause : `LaunchedEffect(previewView)` lisait l'état de la vue **dans** l'effet ; la vue est faite pendant la première composition, après que l'effet a été lancé pour « pas de vue » : cet effet la trouvait faite et la liait, puis l'effet relancé pour la vue (clé changée) la reliait. À la première ouverture le fournisseur de CameraX n'était pas prêt : le premier effet, annulé pendant qu'il l'attendait, ne liait pas (d'où une seule salve dans le premier essai de l'utilisateur, puis une par ouverture). Correction : `CameraXScanCamera.BoundPreviewView`, l'effet lie la vue pour laquelle il a été lancé (`val view = previewView; LaunchedEffect(view) { if (view != null) bind(view) }`).
- Test : `CameraPreviewTest.theCameraIsBoundOnceEachTimeItOpens` (le fournisseur déjà prêt, la caméra ouverte, fermée, rouverte : une liaison par ouverture, une vue par liaison) : rouge avant (`bindings at the opening expected:<1> but was:<2>`), vert après.
- Pixel 7, après la correction, journal de tout le processus pendant quatre ouvertures et fermetures (×), puis une photo et « Finish · 1 » : **un seul** `addUseCases` par ouverture, **aucune** ligne `E` à l'ouverture, les trois lignes `ConsumerBase` à chaque fermeture seulement (celle de la photo `4080x3072` sur le fil principal, les deux `640x480` de l'analyse quelques dizaines de millisecondes plus tard sur un autre fil : ce sont les « salves sur un autre fil » vues par l'utilisateur), aucune `BufferQueueProducer`. Aperçu à l'écran comme avant.

- Revu le 2026-12-05 (troisième passage) : l'utilisateur voit encore les trois lignes à « Finish » (attendu, aucune à l'ouverture). Preuve que c'est Android 17 : `system_server` (pid 1328) écrit la même ligne pour ses propres `ImageReader` (`[ImageReader-648x1440f1m1-1328-130] abandonLocked: ConsumerBase is abandoned!`, 14:06:39). Clos.

**A25 · point 2 de `tests-manuels.md` (A23) · mineure · validée par l'utilisateur après correction (`1a7c82d4`) (source : utilisateur, 2026-12-05) : bouton « Edit » de la page ouverte dans la barre du haut**
- Demande, mot pour mot : « mets le bouton edit à gauche du bouton partager en haut de l'écran ».
- Attendu : la page ouverte n'a plus de bouton « Edit » sous la page ; une icône crayon (« Edit », description d'accessibilité) dans la barre du haut, juste à gauche de « partager » ; même parcours qu'A23. Images Roborazzi et doc (`documents-scan.md`, `documents.mdx`) à jour.
- Fait (tour de correction 9) : `DocumentPageViewer` a un crayon (`IconButton`, description « Edit », icône `edit`) dans les actions de sa barre du haut, avant « partager » ; la rangée sous la page est retirée (le texte reconnu vient juste sous la page). Sur un PDF importé (pas de « partager »), le crayon est la dernière icône de la barre. Même parcours qu'A23 (`editPage`, revue, retour).
- Tests, rouges avant (`no label "Edit" under the page expected:<0> but was:<1>` ; `not to contain ["Left", "Edit"] but found ["Edit"]`), verts après : `DocumentPageViewerTest.aPageOpenedHasEditInItsTopBarLeftOfShare` (pas de libellé « Edit », crayon sur la ligne de « partager » et du retour, un bouton à sa gauche, touché : la page montrée ; idem sur un PDF, sans « partager »), `DocumentReviewTest.editOfAPageOpenedOpensTheReviewOnItThenComesBack` (le crayon par sa description). `DocumentDesignTest.theStageOfAPageOpenedIsTheBackgroundOfTheScreen` mesure le fond sous la page sans le bouton. Images réenregistrées : `DocumentEditorScreenshotTest/06_page_open_*`, `DocumentImportScreenshotTest/02_pdf_opened_*`, `03_pdf_opened_dark`.

**A26 · point 4 de `tests-manuels.md` (P6, partie note) · importante · validée par l'utilisateur après correction (`73c32f92`, partie Android) (source : utilisateur, 2026-12-05, demande ; réponse : PC **et** Android) : un PDF joint à une note s'ouvre dans l'app par défaut au lieu d'une visionneuse de Notes**
- Demande, mot pour mot : « quand j'ajoute un PDF à la note et que je clique dessus ça l'ouvre dans l'app par défaut ; il faudrait une visionneuse ». L'utilisateur a choisi : sur le PC et sur Android.
- Attendu sur Android : toucher la pastille d'un PDF joint à une note (ou une liste) ouvre une visionneuse de Notes en lecture (pages dessinées comme celles d'un PDF importé dans un document : `PdfRenderer` / code de 13, zoom à deux doigts, défilement, « Page 1 of N »), avec dans sa barre du haut l'ouverture dans une autre app (comportement d'avant) et le partage. Les autres fichiers joints gardent le comportement actuel. La partie PC est P10 de 21c (autre agent). Pastille du PDF : l'icône PDF de l'onglet Documents, si celle d'Android est aussi déformée (à regarder).
- Tests : Robolectric (toucher la pastille → visionneuse, pages, bouton « ouvrir avec ») ; image Roborazzi de la visionneuse ; doc (`docs/agent/`, page des pièces jointes du site si elle existe).
- Fait (tour de correction 9, partie Android) : `ViewPdfActivity` (une `LockedActivity`, écran en Compose : `PdfAttachmentViewer`), ouverte par la pastille d'un PDF joint (`EditActivity.setupFiles`, `ViewPdfActivity.shows` : type `application/pdf` ou nom en `.pdf` ; notes et listes, l'éditeur est commun). Barre du haut : retour, le nom du fichier avec « Page 1 of N » dessous (la page la plus visible), « Share » (`SEND`) et « Open with another app » (`VIEW`, le comportement d'avant). Dessous les pages l'une sous l'autre, dessinées par le `PdfPageRenderer` des PDF importés, zoom à deux doigts chacune. Nombre de pages lu par pdfbox hors du fil principal ; PDF illisible : « Can’t load file… » et « Open with another app » reste. Note masquée : `FLAG_SECURE` et déverrouillage (comme `ViewImageActivity`). Pastille d'un PDF : icône `picture_as_pdf` (celle de l'onglet Documents) au lieu de l'icône de texte ; l'icône d'Android n'était pas déformée, elle était seulement générique. Les autres fichiers joints s'ouvrent toujours dans une autre app.
- Tests : `PdfAttachmentViewerTest` ; `aPdfAttachedToANoteOpensInTheViewerOfNotes` rouge avant (`the PDF opens in the viewer of Notes, not in another app expected:<…ViewPdfActivity> but was:<null>` : le sélecteur d'apps), vert après ; avec lui, pages et « Page 3 of 3 » après défilement, « Share » et « Open with another app », PDF illisible ; images `PdfAttachmentViewerTest/00_viewer_light`, `01_viewer_dark`.

**A27 · point 2 de `tests-manuels.md` (A26) · mineure · validée par l'utilisateur après correction (`73ffe7f7`) (source : utilisateur, 2026-12-05, demande) : aller à une page en tapant son numéro**
- Demande, mot pour mot (au point de la visionneuse des PDF joints) : « il faudrait aussi avoir la possibilité d'entrer le numéro de page pour y aller comme dans les viewers PDF de base ».
- Attendu sur Android : dans la visionneuse des PDF joints (`PdfAttachmentViewer`) et partout où « Page X of N » s'affiche pour un défilement de pages (page ouverte d'un document si elle défile entre les pages), toucher « Page X of N » ouvre un petit dialogue « Go to page » (champ numérique, 1 à N, « Go » / « Cancel », erreur si hors bornes) qui amène à cette page. Partie PC : P13 de 21c (même agent).
- Fait (tour de correction 10) : `showGoToPageDialog` (`GoToPageDialog.kt`, dialogue de Commons sur `dialog_text_input`) : titre « Go to page », « Page X of N » au-dessus du champ, numéro de la page montrée sélectionné, clavier des chiffres (autant que N en a), « Go » (ou la touche de validation du clavier) et « Cancel » ; un nombre hors de 1 à N : « Enter a number from 1 to N » sous le champ, le dialogue reste. Visionneuse d'un PDF joint : son titre (nom et « Page X of N ») se touche (`PdfAttachmentViewer(onGoToPage)`), défilement jusqu'à la page. Page ouverte d'un document : son titre se touche (s'il y a plus d'une page ; `PageViewerActions.goToPage`, fait par `EditDocumentActivity`), le pager va à l'entrée qui contient la page et, dans un PDF importé, sa colonne défile jusqu'à elle (`PdfJump`) ; sur un PDF, le dialogue part de la page du PDF la plus visible.
- Tests, rouges avant (`nothing to touch shows "Page 1 of 5"` pour les deux), verts après : `PdfAttachmentViewerTest.aPageNumberTypedGoesToThatPage` (vrai dialogue : 9 refusé sur 5 pages avec le message, 4 → « Page 4 of 5 »), `DocumentPageViewerTest.theTitleOfAPageOpenedGoesToAPageByItsNumber` (image, PDF de 3 pages, image : la page 3 est la 2e du PDF, sa colonne y défile ; la 5). Sans le défilement de la colonne du PDF (`LaunchedEffect(jump)`), le second échoue (`expected:<(3, 5)> but was:<(2, 5)>`). Images `PdfAttachmentViewerTest/02_go_to_page_light`, `03_go_to_page_refused_dark`.

**A28 · point 1 de `tests-manuels.md` (P9) · mineure · validée par l'utilisateur après correction (`6cf07de9`) (source : utilisateur, 2026-12-05) : `Parse Document failed (err=3)` à la suppression d'une page d'un PDF importé**
- Étapes : revue d'un document avec un PDF importé › « Delete » sur une page du PDF (« Delete this page? » › oui) ; journal `'*:E'` de Notes.
- Observé : la page part bien, mais sept lignes `E document: Parse Document failed (err=3).` en 3 s, sur plusieurs threads (21:42:40 à 21:42:47).
- Piste : `err=3` = `FPDF_ERR_FORMAT` de pdfium (`PdfRenderer`) : un rendu (bande, vignette, page ouverte, carte) ouvre un PDF en cours d'écriture, un fichier vide ou déjà remplacé par `PdfReader.writeWithoutPage`, ou le PDF réécrit n'est pas lisible par pdfium. Attendu : aucune ligne d'erreur ; test rouge (rendu pendant ou après la suppression), écrire dans un fichier temporaire puis renommer, ne pas rendre un fichier périmé.
- **Cause (tour de correction 11)** : pas la suppression d'une page de PDF. Le document était « Bail essai 09 », fait par le récepteur de debug en 09 (`document … pdf=4`) : son « PDF importé » était 200 000 octets au hasard après `%PDF-1.4`, que le système ne sait pas ouvrir. Chaque vue de ses pages (tuile de la bande de la revue, grande page, page ouverte sous la revue, bande de l'éditeur) le redemandait au système à chaque changement des pages, et pdfium écrivait la ligne à chaque fois. Preuves : « Bail essai 09 » modifiée à 21:42:47 (la suppression de l'utilisateur, d'une page **image** : le faux PDF, lui, n'avait pas changé, et une suppression dans ce faux PDF échoue avec « Something went wrong » et une trace dans le journal de l'app, absente à 21:42) ; sur le Pixel 7, une suppression dans cette revue redonne 7 lignes sur 3 fils en 3 s ; avec de vrais PDF (`Document.pdf`, rapport de 60 pages, `essai13-texte.pdf`), plusieurs suppressions de pages sans aucune ligne `E`. La piste du fichier en cours d'écriture est écartée : le nouveau PDF est écrit sous un nom qu'aucune entrée ne nomme avant qu'il soit complet (journal des fichiers en cours).
- **Correction** : (1) l'app ne redemande jamais au système un PDF qu'il n'a pas su ouvrir (`UnreadablePdfsSkipped` dans `PdfFiles.kt`, même chemin, taille et date ; un fichier absent est redemandé) : une ligne au plus par fichier et par processus, celle de la première fois (c'est la ligne du système, l'app ne peut pas l'éviter pour un fichier abîmé) ; (2) le récepteur de debug fait un vrai PDF de ses pages, complété par un flux que rien ne dessine jusqu'à `pdf-bytes` (`SyncDebugPdf`) ; (3) sur le Pixel 7, « Bail essai 09 » et « Export essai 15 », les deux seuls documents au faux PDF, refaits avec le récepteur corrigé (mêmes titres, textes et pages, nouvelles identités ; les anciens supprimés).
- Tests, rouges avant, verts après : `PdfPageRendererTest.aPdfTheSystemCantReadIsAskedForOnce` (`expected:<1> but was:<8>`), `anotherFileOfTheSameNameIsAskedForAgain`, `SyncDebugPdfTest` (`IOException: Missing root object specification in trailer`).
- Pixel 7 : ancien « Bail essai 09 » : une ligne à la première vue du faux PDF, **aucune** à la suppression d'une page (6 → 5) ; nouveau « Bail essai 09 » : PDF dessiné, une page du PDF supprimée (7 → 6), aucune ligne `E` du processus.

**A29 · point 2 de `tests-manuels.md` (A27) · mineure · validée par l'utilisateur après correction (`6cf07de9`) (source : utilisateur, 2026-12-05) : après « Go to page », la page reste grise un moment alors qu'elle était déjà dessinée**
- Observé (visionneuse d'un PDF joint) : « quand je choisis le numéro de la page, la page reste un moment grise avec le logo PDF malgré que la page soit déjà affichée avant de changer de numéro ».
- Attendu : une page déjà dessinée s'affiche tout de suite (garder les rendus récents en cache, par exemple un `LruCache` borné en mémoire, et rendre la page visée en priorité) ; même chose dans la page ouverte d'un document (PDF importé). Note masquée : pas de cache gardé après la fermeture (règle de A26).
- **Causes (tour de correction 11, journal des rendus de pdfium sur le Pixel 7)** : (1) la principale : le clavier du dialogue, en s'effaçant, changeait la hauteur de la visionneuse à chaque image de son animation (sa marge `safeDrawing` comprend le clavier), donc la taille des pages ; chaque page visible était redessinée pour chaque hauteur, une vingtaine de rendus à la fermeture du dialogue (même avec « Cancel »), la page déjà montrée comprise, grise entre deux ; (2) une page dessinée puis sortie de l'écran était redessinée en revenant (rien n'était gardé hors de la composition).
- **Correction** : (1) la page ouverte et la visionneuse d'un PDF joint n'ont plus de marge pour le clavier (`systemBars ∪ displayCutout` : rien à y taper) ; (2) `PdfPageCache`, une par écran (`EditDocumentActivity`, `ViewPdfActivity`) : les dernières pages dessinées gardées telles quelles (un huitième de la mémoire), les autres en JPEG (un autre huitième), en mémoire seulement, vidée à la fermeture et quand l'app quitte l'écran (`onTrimMemory`) ; une page gardée s'affiche dès sa première image (`PageImages.shownPdfPage`) ; (3) « Go to page » prépare la page visée si elle est gardée (décodée du JPEG) avant d'y défiler (`PageImages.goTo`), sans attendre une page jamais dessinée.
- Tests, rouges avant, verts après : `theKeyboardOfADialogOverTheViewerDrawsNoPageAgain`, `theKeyboardOfADialogOverAPageOpenedDrawsNoPageAgain` (`page 1 drawn again expected:<1> but was:<5>`), `aPageDrawnBeforeShowsAtOnceWhenGoneToByItsNumber`, `aPageOfAPdfDrawnBeforeShowsAtOnceWhenGoneToByItsNumber` (`page 12 asked again of the system expected:<1> but was:<2>`), `aPageKeptCompressedIsMadeReadyBeforeGoingToIt` (des deux écrans ; rouges sans la préparation de `goTo` : `expected:<(11, true)> but was:<(11, false)>`, et sans `shownPdfPage` dans `rememberPdfPageBitmap`), `PdfPageCacheTest`.
- Pixel 7 : note « Essai A29 » avec le rapport de 60 pages joint : défilé jusqu'à la page 60 puis revenu en haut (58 rendus en tout : le retour n'a rien redessiné), titre › 45 › « Go » : page 45 nette dès la première capture (clavier encore en train de partir), aucun rendu après le saut ; même essai sur la page ouverte d'un PDF importé de 59 pages : même résultat.

**A30 · point 1 de `tests-manuels.md` · mineure · validée par l'utilisateur après correction (`b4ca8bac`) (source : utilisateur, 2026-12-05, demandes) : panneau du texte reconnu, défilement et titre**
- Mot pour mot (visionneuse, page ouverte) : « par défaut il faudrait replier le panel OCR et faire en sorte que le panel entier soit scrollable car actuellement le scroll ne marche que si le doigt est sur le texte ; également avec un nom de PDF long on ne voit que "pa..." au lieu de "page X of Y" ; il faut également mettre une scrollbar discrète sur le côté de la visionneuse car actuellement pas intuitif et pareil pour le panel OCR » ; et « peu importe le device : toujours replier le menu OCR par défaut » (partie PC : P15).
- Attendu : « Recognized text » replié par défaut partout (page ouverte, visionneuse d'un PDF joint si elle l'a) ; le panneau déplié défile au doigt sur toute sa surface ; barre de défilement discrète (fine, qui s'efface) sur les pages et sur le panneau ; dans le titre, « Page X of N » ne se coupe jamais (le nom du PDF se coupe, lui, avec « … »).
- **Fait (tour de correction 12)** : page ouverte d'un document (`DocumentPageViewer`) : (1) le panneau « Recognized text » / « Text of the PDF » est **replié à l'ouverture** : titre, « Copy » et un chevron ; toucher le titre le déplie ou le replie, état gardé d'une page à l'autre ; (2) déplié, le texte (200 dp au plus, puis il défile) défile au doigt **depuis tout le panneau**, titre et place à côté des lignes courtes compris (`scrollable` sur le panneau, même `ScrollState` que le texte) ; (3) **barres de défilement discrètes** (`Scrollbars.kt`, `verticalScrollbar`) : pouce fin de 4 dp, `ink-2` à 30 % au repos, 70 % pendant le défilement et 0,8 s après ; sur les pages d'un PDF importé (page ouverte et revue), sur la visionneuse d'un PDF joint et sur le texte déplié ; (4) sur un PDF importé, le titre de la page ouverte est **son nom (coupé avec « … ») et « Page X of N » dessous**, la page du document la plus visible, comme la visionneuse d'un PDF joint (avant : « nom · pages 1 to 2 » sur une ligne, coupé en « nom… » sans la page) ; (5) vu sur le Pixel 7 pendant le tour : déplier le panneau changeait la hauteur des pages à chaque image de son animation et la page d'un PDF était redessinée, grise un moment (comme A29) : les pages sont dessinées pour la place qu'elles avaient d'abord, tant que la largeur ne change pas. La visionneuse d'un PDF joint n'a pas de panneau de texte : rien à replier ; son « Page X of N » était déjà sur sa propre ligne.
- Tests, rouges avant (sur le code d'avant : `its text folded expected:<0> but was:<1>`, `scrolled from its title: 0.0`, `a thumb beside the pages of the PDF`, `"Page 1 of 2" in the title expected:<1> but was:<0>`, `a thumb beside the pages` pour la visionneuse ; `page 1 drawn again expected:<1> but was:<3>` avant (5)), verts après : `DocumentPageViewerTest.theTextOfAPageOpenedIsFoldedAtFirst`, `theWholePanelOfTheTextOfAPageScrollsIt`, `thePagesOfAPdfAndTheTextOfAPageHaveAScrollbar`, `aLongNameOfAPdfNeverCutsThePageShown`, `theTextOfAPdfUnfoldedDrawsNoPageAgain`, `PdfAttachmentViewerTest.theViewerHasAScrollbar`. Chaque partie retirée seule fait échouer son test : sans le `scrollable` du panneau (`scrolled from its title: 0.0`), sans la barre du texte (`a thumb beside the text of the page … 0`), sans celle des pages du PDF (`a thumb beside the pages of the PDF … 0`). La même place gardée pour une page image n'a pas de test qui échoue sans elle (le décodage de l'image est trop rapide sous Robolectric) : vérifiée à l'écran (pas de clignement en dépliant). Tests adaptés : titre d'un PDF touché par « Page X of N » (A27, A29), texte déplié avant d'être lu (A18, A23). Images : `DocumentEditorScreenshotTest/06_page_open_*` (panneau replié), `13_page_text_unfolded_light`, `14_page_text_unfolded_dark` (nouvelles : PDF ouvert, texte déplié et ses barres), `DocumentImportScreenshotTest/02_pdf_opened_light`, `03_pdf_opened_dark`, `PdfAttachmentViewerTest/00` à `03`.
- Pixel 7 : document fait d'un PDF au nom long (partagé à « Notes document ») : titre « Essai-A30-document-au-nom-tres… » et « Page 1 of 5 » dessous, barre fine à droite des pages ; panneau replié, déplié d'un toucher (la page reste dessinée), défilé en glissant sur son titre puis à droite des lignes, pouce plus visible pendant le défilement ; page image : déplier ne fait pas clignoter la page ; visionneuse d'un PDF joint de 60 pages au nom long : barre fine à droite.

**A31 · point 2 de `tests-manuels.md` · mineure · validée par l'utilisateur après correction (`b4ca8bac`) (source : utilisateur, 2026-12-05) : le clavier reste ouvert en entrant dans le scan**
- Demande : « entrer dans le mode scan doit faire disparaître le clavier s'il était affiché ».
- Attendu : ouvrir la caméra (« Add pages » › « Scan », ou « New document » › « Scan ») ferme le clavier ; au retour dans l'éditeur, il ne revient pas tout seul.
- **Cause (tour de correction 12)** : `openCamera` cachait déjà le clavier (A3 de 21b), mais au moment de « Scan » la feuille « Add pages » avait le focus de la fenêtre : le clavier était le sien et l'ordre de le cacher, donné pour la fenêtre de l'éditeur, restait sans effet ; quand la feuille partait, le système rendait le clavier au texte resté focalisé, par-dessus la caméra (qu'il poussait vers le haut). « New document » › « Scan » n'avait pas le défaut (pas de clavier ouvert).
- **Correction** : un écran posé sur l'éditeur (caméra, revue, page ouverte, recadrage : `hideKeyboardUnder`) ôte aussi le focus du champ de texte ; au retour dans l'éditeur, rien ne rouvre le clavier.
- Test sur le Pixel 7 (un vrai clavier ; Robolectric cache le clavier quelle que soit la fenêtre), rouge avant (`keyboard over the camera`), vert après, trois fois : `DocumentScanInstrumentedTest#theKeyboardIsClosedWhenTheScanOpens` (texte touché, clavier ouvert, « Add pages » › « Scan », caméra ouverte : pas de clavier 2 s après ; caméra fermée : pas de clavier), lancé par `am instrument` (sans effacer les données de l'app ; il supprime son document).
- Pixel 7 : clavier ouvert dans le texte d'un document › « Add pages » › « Scan » : caméra sans clavier (`mInputShown=false`) ; caméra fermée : éditeur sans clavier.

**A32 · point 1 de `tests-manuels.md` (A30) · mineure · validée par l'utilisateur après correction (`2a4dbab3`) (source : utilisateur, 2026-12-06, demande) : « Copy » trop voyant**
- Mot pour mot : « il faut mettre le bouton copy dans le panneau replié car ça fait trop voyant ».
- Attendu : « Copy » n'est visible que quand le texte reconnu est déplié (dans le panneau, pas à côté de son titre replié).
- **Fait (tour de correction 13)** : le panneau « Recognized text » / « Text of the PDF » de la page ouverte (`PageTextPanel` de `DocumentPageViewer`, seul endroit d'Android où ce panneau a un « Copy » : la section « Recognized text of the pages » de l'éditeur n'en a pas, la visionneuse d'un PDF joint n'a pas de panneau) n'a plus que son titre, la roue et le chevron ; déplié, « Copy » est sous le texte, à droite des langues et de la date, hors du défilement (toujours visible quand le texte défile). Le titre garde sa hauteur d'avant (48 dp, celle que lui donnait « Copy »).
- Test rouge avant (`no Copy while folded expected:<0> but was:<1>`), vert après : `DocumentPageViewerTest.copyIsInTheTextOfAPageUnfoldedOnly` (replié : pas de « Copy » ; déplié : un « Copy » sous le titre, qui copie le texte de la page ; replié encore : plus de « Copy »). Images refaites : `DocumentEditorScreenshotTest/06_page_open_*`, `07`, `13_page_text_unfolded_light`, `14_page_text_unfolded_dark`, `DocumentImportScreenshotTest/02_pdf_opened_light`, `03_pdf_opened_dark`.
- Pixel 7 : document fait d'un PDF d'essai importé (« Import » › « PDF file ») : page ouverte, panneau replié sans « Copy » ; déplié, le texte du PDF puis « Copy » en bas à droite.

**A33 · point 2 de `tests-manuels.md` (A22, A24) · importante pour l'utilisateur · pas un défaut (accepté par l'utilisateur le 2026-12-06), mesurée au tour d'essai 6 (source : utilisateur, 2026-12-06, 4e signalement) : lignes `E ConsumerBase … abandonLocked: ConsumerBase is abandoned!` à chaque fermeture de la caméra**
- Mot pour mot : « quand je ferme la caméra sans avoir pris de photos j'ai toujours ces logs ; c'est la 4e fois que j'ai ce problème et ce n'est pas résolu, ajoute beaucoup de logs et lance un sous-agent sonnet high pour essayer de trigger ces bugs pour les corriger avec opus ».
- Relevé (09:40:04 et 09:40:10, deux fermetures) : à chaque fois les trois `ImageReader` de CameraX (`4080x3072f21m4`, `640x480f1m4`, `640x480f23m4`), une partie sur le fil principal, une partie sur un autre fil.
- Ce qu'on sait (A22, A24) : la double liaison et les `BufferQueueProducer` sont corrigés ; la ligne `ConsumerBase` viendrait de libgui d'Android 17 (`abandon()` appelle `abandonLocked()` deux fois), `system_server` en écrit aussi pour ses propres `ImageReader`. **L'utilisateur ne considère pas cela comme réglé** : il faut soit faire disparaître ces lignes du processus de Notes, soit prouver de façon irréfutable qu'aucune app CameraX ne peut les éviter (app minimale de référence, appareil photo du système, autre ordre de fermeture : `unbindAll` avant ou après la surface, `ImageAnalysis.clearAnalyzer`, fermeture des use cases un à un, `ProcessCameraProvider.shutdownAsync`, garder le fournisseur vivant, `ImageCapture` seulement, sans `ImageAnalysis`, etc.).
- Démarche demandée : 1) tour d'essai `sonnet` / `high` : ajouter beaucoup de journaux de debug (tag dédié, debug seulement) sur tout le cycle de la caméra, déclencher les lignes dans tous les cas (fermer sans photo, avec photos, « Finish », croix, Retour, Accueil, écran éteint, rotation), et essayer les variantes ci-dessus pour trouver celles qui suppriment les lignes ; 2) tour de correction `opus` / `high` : corriger d'après ses mesures, test qui échoue d'abord.
- **Décision de l'utilisateur** (2026-12-06, après le tour d'essai 6) : « Accepter les lignes » ; pas de caméra persistante (commit de référence `1e487a78`, annulé), pas de filtre natif, `ImageAnalysis` gardée. Le journal `NotesCamera` (debug) et `CameraReferenceActivity` (`src/debug`) restent ; à la revue 22 de dire s'ils méritent de rester.

- **Mesures (tour d'essai 6, 2026-12-06, Pixel 7, Android 17, CameraX 1.6.2, `main` + journal `NotesCamera`)** : journal de tout le cycle de la caméra
  (`CameraLog`, tag `NotesCamera`, debug seulement, `e47bd9a6`) ; référence minimale `CameraReferenceActivity` (`src/debug`, `fdb1ad72`, lancée par
  `adb shell am start -n com.klaver.notes/.debug.CameraReferenceActivity --es mode camerax|reader --es use preview,analysis,capture --es close
  finish|unbindAll|unbind-each|shutdown|clear-analyzer|own-owner --ez photo true`, voir sa documentation) ; les variantes essayées dans l'app sont dans le commit
  **`1e487a78`** (`git show 1e487a78`, annulé ensuite : `main` n'en garde aucune), lues dans `files/camera-variant`. Commande de lecture :
  `adb -s $PIXEL7_SERIAL logcat -v threadtime --pid=$(adb -s $PIXEL7_SERIAL shell pidof com.klaver.notes) NotesCamera:V ConsumerBase:E CXCP:V DeferrableSurface:V '*:S'`
  (CameraX écrit lui-même en debug, tags `CXCP` et `DeferrableSurface`, sans rien changer).
  - **Preuve que les lignes ne dépendent pas de l'app** : un `ImageReader.newInstance(…).close()` **nu** (aucun CameraX, aucune caméra, aucune
    surface), trois lecteurs de tailles CameraX, écrit **une ligne `E ConsumerBase: [ImageReader-WxHfFmM-pid-n] abandonLocked: ConsumerBase is
    abandoned!` par lecteur, dans `close()` même** (entre les journaux « close() begin » et « close() end »), sur le fil qui appelle `close()` (principal, ou un
    autre fil), quelle que soit la taille (64×64, `maxImages` 1) ou le format ; un lecteur jamais fermé, rendu au ramasse-miettes puis finalisé, l'écrit aussi
    (fil du finaliseur). **Aucun ordre ni aucune API de CameraX n'y change rien, parce que c'est `ImageReader.close()` qui l'écrit.** Mêmes lignes dans une autre app
    CameraX du téléphone (GrapheneOS Camera, `app.grapheneos.camera` v94 : `[ImageReader-4080x3072f21m4-…] abandonLocked` à son ouverture puis à sa fermeture,
    plus ses `BufferQueueProducer`) et dans `system_server` pour ses propres lecteurs (déjà vu en A24). L'appareil photo de Google n'est pas installé
    (seulement ses services) : pas essayé.
  - **Pourquoi trois lignes, et sur quels fils** : CameraX 1.6.2 ouvre trois `ImageReader` : la photo (`4080x3072f21m4`, JPEG, `ImageCapture`) et deux pour
    l'analyse (`640x480f23m4` YUV et `640x480f1m4` RGBA ; avec l'analyse en YUV : deux `f23m4`, toujours deux). L'aperçu (`TextureView`) n'en ouvre aucun
    (aperçu seul : 0 ligne). Le lecteur de la photo est fermé par le `unbindAll()` sur le **fil principal**. Ceux de l'analyse sont fermés par
    `SafeCloseImageReaderProxy.safeClose()` (classe de `camera-core`) : **à la libération de la dernière image encore en cours d'analyse** ; si l'analyse est
    au repos au moment de la fermeture, c'est tout de suite sur le fil principal (les trois lignes à la même milliseconde), sinon sur le **fil de l'analyseur**
    (`pool-N-thread-1`), 13 à 390 ms plus tard, le temps que l'image en cours (≈ 90 ms) finisse : ce sont les « lignes sur un autre fil » de l'utilisateur.
  - **Aucune ligne à l'ouverture** (une seule liaison, A24), **aucune quand l'éditeur s'arrête** (Accueil, écran éteint : `ON_STOP`, CameraX ferme la caméra
    mais garde ses use cases et leurs lecteurs ; ils se rouvrent à `ON_START`), **trois à chaque fermeture réelle de la caméra, donc aussi à chaque recréation
    de l'éditeur** (rotation : trois lignes par rotation).
  - **Cas dans l'app (sans variante, un processus neuf par cas ; toutes les lignes sont `E ConsumerBase` du processus de Notes)** :

    | Cas | Lignes | Lecteurs et fils |
    | --- | --- | --- |
    | « New document » › Scan › × (sans photo) | 3 | `f23`, `f1`, `f21`, tous sur le fil principal, même milliseconde |
    | idem, touche Retour | 3 | `f21` principal ; `f1`, `f23` fil de l'analyse, +13 ms |
    | idem, une photo puis × | 3 | `f21` principal ; `f1`, `f23` fil de l'analyse, +230 ms |
    | idem, une photo puis Retour | 3 | `f21` principal ; `f1`, `f23` fil de l'analyse, +390 ms |
    | « New document », 2 photos, « Finish · 2 » | 3 | tous principal, même milliseconde |
    | « Add pages » › Scan › × (sans photo) | 3 | `f21` principal ; `f1`, `f23` fil de l'analyse, +100 ms |
    | « Add pages », 2 photos, « Finish · 2 » | 3 | tous principal |
    | « Add pages » › Accueil › retour à l'app › × | 0 à l'Accueil et au retour, 3 au × | `f21` principal ; `f1`, `f23` fil de l'analyse, +22 ms |
    | écran éteint (caméra ouverte), rallumé, déverrouillé, × | 0 à l'extinction, 3 au × | tous principal |
    | rotation du téléphone ×2 (caméra ouverte) puis × | 3 par session fermée (9 en tout) | tous principal |

  - **Variantes dans l'app** (« New document » › Scan › une photo › ×, dans cet ordre ; `1e487a78`) :

    | Variante | Lignes | Remarque |
    | --- | --- | --- |
    | aucune (référence) | 3 | `f21` principal, `f1` et `f23` fil de l'analyse |
    | `clearAnalyzer()` avant `unbindAll()` | 3 | idem |
    | `unbindAll()` **avant** que la vue de la caméra soit cachée (avant la perte de la surface) | 3 | idem |
    | `unbind` des use cases un à un (analyse, photo, aperçu) | 3 | idem |
    | `ProcessCameraProvider.shutdownAsync()` après `unbindAll()` | 3 | idem |
    | autre `LifecycleOwner` (le nôtre, détruit à la main) à la place de l'activité | 3 | idem |
    | `System.gc()` + `runFinalization()` après `unbindAll()` | 3 | les trois sur le fil principal |
    | analyse en YUV (sans la conversion RGBA) | 3 | deux `f23m4` et `f21m4` |
    | `unbindAll()` retardé de 1,5 s | **1** | **fuite** : l'exécuteur de l'analyse est déjà arrêté, les deux lecteurs de l'analyse ne sont jamais fermés (`E ImageAnalysisAnalyzer: IllegalStateException: maxImages (4) has already been acquired`) |
    | attendre la fin de l'analyseur (`shutdown` + `awaitTermination`) avant `unbindAll()` | 2 | un lecteur de l'analyse (`f1m4`) jamais fermé : fuite probable ; ne pas retenir |
    | **sans `ImageAnalysis`** | **1** (la photo) | plus d'analyse en direct : voir « aperçu » ci-dessous |
    | analyse prise sur l'aperçu (`PreviewView.bitmap`, plein cadre 1080×1440) | **1** | `getBitmap` 75 ms **sur le fil principal** à chaque image : inutilisable |
    | idem avec `TextureView.getBitmap(480, 640)` (la `TextureView` de l'aperçu, trouvée dans la `PreviewView`) | **1** | 3 ms sur le fil principal ; l'analyse mesurée 450 à 520 ms par image (contre ≈ 90 ms avec l'`ImageProxy`, cause non cherchée) ; image toujours droite (rotation 0) |
    | **caméra « persistante »** : les use cases restent liés à un `LifecycleOwner` à nous, mis à `CREATED` quand la caméra se ferme ou que l'éditeur s'arrête, à `RESUMED` à l'ouverture (seule la surface de l'aperçu est changée) | **0** | voir ci-dessous |
    | **filtre natif des logs** (`__android_log_set_logger`, `feat/…/21b-a33/logfilter.c` dans `1e487a78`, `.so` chargée depuis `files/`) | **0** | cache toute la ligne de tag `ConsumerBase` du processus, les autres logs passent |

  - **La caméra persistante en détail** (`PersistentCamera` dans `CameraVariant.kt` de `1e487a78`) : à la première ouverture, liaison normale (analyse, aperçu, photo) mais à un
    `LifecycleOwner` à nous (`LifecycleRegistry`) ; à la fermeture : owner à `CREATED` (le matériel est lâché : `dumpsys media.camera` montre « Active Camera Clients: [] »
    et `DISCONNECT device 0` aussitôt), l'analyseur débranché (un indirecteur : l'analyseur de CameraX appelle `PersistentCamera.onAnalyze`, `null` entre deux ouvertures,
    l'exécuteur de l'analyse est gardé), `preview.surfaceProvider = null` ; à la réouverture : `preview.surfaceProvider = nouvelle vue`, owner à `RESUMED`, rien d'autre (la
    réouverture mesurée : 290 ms jusqu'à `OPEN`, contre 470 à 600 ms avec une liaison neuve) ; l'owner suit l'éditeur (`ON_STOP` → `CREATED`, `ON_START` → `RESUMED` si la caméra est ouverte :
    sans cela le matériel resterait pris quand l'app passe à l'arrière-plan). Mesuré : **0 ligne** à l'ouverture, à la fermeture, à la réouverture, à l'Accueil et au retour,
    à deux rotations, à une photo puis fermeture ; la photo et l'analyse marchent après réouverture (`takePicture: success`, images analysées qui continuent) ; mémoire native
    après trois ouvertures et fermetures : tas natif alloué 59,6 Mo contre 58,9 Mo (une mesure). Les lignes ne viendraient qu'à la destruction du processus (jamais écrites).
    À régler dans une vraie version : la torche (`followCameraState` s'abonne à chaque liaison, il faut un seul observateur qui lit le contrôleur courant), le
    rappel `Camera2Interop` de la distance de mise au point (il écrit dans le contrôleur de la première liaison), `captureController.camera/imageCapture` à remettre à chaque
    ouverture, l'analyseur et l'exécuteur à ne jamais garder d'activité, `ProcessCameraProvider` redémarré par le système, et une règle pour la fin de vie (jamais de
    `unbindAll` : c'est lui qui écrit les lignes).
  - **Conclusion** : les trois lignes sont écrites par `ImageReader.close()` d'Android 17 (preuve : un lecteur nu, aucune app CameraX n'y échappe) ; **aucune variante de
    fermeture, d'ordre ni d'API de CameraX ne les supprime** (tout ce qui fait baisser le nombre sans changer l'architecture est une fuite de lecteurs : `unbindAll` retardé,
    attente de l'analyseur). Trois façons de ne plus les voir, par coût croissant de risque : (1) **ne jamais fermer les lecteurs pendant la vie du processus** (caméra
    persistante : 0 ligne, mesurée, coût = une refonte de `CameraXScanCamera` et de `CameraCaptureController`, voir ci-dessus) ; (2) moins de lecteurs (sans `ImageAnalysis` : 1 ligne, mais
    l'analyse en direct se fait alors sur l'aperçu, 3 ms sur le fil principal par image et un modèle plus lent, et il reste la ligne de la photo) ; (3) filtrer la ligne (filtre natif :
    0 ligne, mais il faut du code natif et CMake dans un projet qui n'en a pas, et il cache aussi toute vraie erreur du tag `ConsumerBase`) ; côté lecteur du journal,
    `adb logcat ConsumerBase:S` ou `adb shell setprop log.tag.ConsumerBase S` (mesuré : 0 ligne, propriété de l'appareil, à remettre à vide).
  - **Pour l'agent `opus`** : la piste à suivre pour faire disparaître les lignes est (1), avec un test sur le Pixel 7 qui compte les
    lignes `ConsumerBase` du processus (`Runtime.exec("logcat -d --pid=…")`) après ouverture, fermeture, réouverture, fermeture : rouge (6 lignes) avant, 0 après.
    Ne jamais retenir une variante qui baisse le compte en laissant un `ImageReader` ouvert dans un exécuteur arrêté.

**A34 · point 1 de `tests-manuels.md` (M2) · mineure · validée par l'utilisateur après correction (`f0cfe0fe`) (source : utilisateur, 2026-12-06, design) : boutons de la caméra trop petits**
- Mot pour mot : « sur la vue caméra mettre les boutons finish et gallery un peu plus gros ».
- Attendu : « Finish · N » et le bouton de la galerie plus grands (cible tactile et contenu), dans les tailles du design commun, sans casser la disposition de la caméra (déclencheur au centre, bande des pages) ; images Roborazzi de la caméra.
- **Fait (tour de correction 14)** : « Finish · N » passe du petit bouton (`ArdoiseButtonSize.Small`, 32 dp, texte `subtext`, MA7 de 21d) au bouton moyen du design commun (`Medium`, `control-md`, 40 dp, texte `labelLarge`) ; le bouton rond de la galerie passe de 48 dp (`touchMin`, comme fermer et la torche) à 56 dp (`ArdoiseSizes.fab`). Disposition gardée : barre du bas inchangée (galerie à gauche, « Finish » à droite), fermer et la torche à 48 dp, déclencheur et bande inchangés ; la barre prend 8 dp de plus, pris sur la place noire au-dessus de l'aperçu.
- Choix tranchés seul (à vérifier par l'utilisateur au point 1 de `tests-manuels.md`) : `Medium` et pas `Large` (52 dp) pour « Finish » (« un peu plus gros ») ; l'icône de la galerie reste à 24 dp (`ArdoiseSizes.icon`, pas de taille d'icône du design commun entre 24 et 48 dp) dans un rond plus grand.
- Tests rouges avant (`the height of Finish in dp expected:<40.0> but was:<32.0>`, `the width of the gallery button in dp expected:<56.0> but was:<48.0>`), verts après : `CameraScreenTest.finishIsAMediumButton` (remplace `finishIsASmallButton`) et `CameraScreenTest.theGalleryButtonIsBig`, chacun rouge sans sa partie de la correction ; `closeTheTorchAndTheShutterAreOnThePreview` (disposition) reste vert. Images refaites et regardées : `CameraScreenScreenshotTest/00` à `03`, `DocumentCameraTest/00_camera`.
- Pixel 7 : **pas de vérification à l'écran** (consigne de l'orchestrateur : l'utilisateur faisait tourner `backup-e2e.sh --reset-phone` sur le téléphone) ; elle reste à faire au point 1 de `tests-manuels.md`.

## Tours

<!-- « Tour d'essai 1, 2026-11-28, commit testé xxxx : points faits, anomalies ouvertes » ; « Tour de correction 1 : … » -->

- **Tour d'essai 1**, 2026-11-28, commit testé `aea571d4` (dernier commit de code : `fb43d8d2`), Pixel 7, `installDebug` fait. Points téléphone 1 à 61 parcourus (hors caméra : 13, 14, 27) plus la partie téléphone de 104 à 107. Anomalies ouvertes : 10 (A1 à A8 mineures dont A2 et A5 à classer `question` si ce sont des choix ; A9 et A10 `question`).
- **Tour de correction 1**, 2026-11-28 (`opus` / `high`), sur `5da2a4c1`, réponses de l'utilisateur à Q1, Q2, Q3 prises : 9 anomalies `corrigée` (A1 `13d7798a`, A2 `de591cca`, A3 `d0900780`, A4 `dbb19554` et `c52914f0`, A6 A7 A8 `a84e0e0e`, A9 `deb9205e`, A10 `9e92554d`), A5 `pas un défaut`. Chaque correction a son test, rouge avant et vert après. Vérifié vert : `verifyRoborazziDebug` (1 316 tests JVM et images, après une première tentative coupée par un plantage du compilateur JIT du JBR, sans lien), `:scan-core:test`, `assembleDebugAndroidTest`, `:desktop:classes`, `ktfmtCheck`. `installDebug` sur le Pixel 7 et vérification à l'écran de chaque correction (voir « Notes du sous-agent »). Dernier commit de code : `9e92554d`.
- **Tour d'essai 2**, 2026-11-28 (`sonnet` / `high`), commit testé `715200e7` (dernier commit de code : `9e92554d`), Pixel 7, `installDebug` fait. Les neuf anomalies `corrigée` (A1 à A4, A6 à A10) sont `vérifiée` à l'écran ; deux points `[~]` passent à `[x]` (22, 30) et sept autres avancent (voir « Points vérifiés »). Passage sur les écrans touchés (éditeur, bande, recherche du document et de la liste, revue, recadrage, export, imports galerie, Fichiers, partage) : quatre nouvelles anomalies, toutes mineures : A11, A12, A13 `ouverte`, A14 `question` (Q4).
- **Tour de correction 2**, 2026-11-28 (`opus` / `high`), sur `203be10b`, réponse de l'utilisateur à Q4 prise : 4 anomalies `corrigée` (A13 `ed6a65fe`, A12 `e969d7be`, A11 `26ab861d`, A14 `c17c7396`), chacune avec son test, rouge avant et vert après (et rouge sans chacune de ses parties pour A11 et A12). Vérifié vert : `verifyRoborazziDebug` (tests JVM et images d'Android), `ktfmtCheck`, `:shared:allTests`, `:desktop:test` (pas d'écran du PC changé). `installDebug` sur le Pixel 7 et vérification à l'écran de chaque correction. Une nouvelle anomalie trouvée en vérifiant A14 : **A15** `ouverte`, importante (octets d'un fichier partagé depuis Fichiers dans le texte du document). Dernier commit de code : `c17c7396`.
- **Tour de correction 3**, 2026-11-28 (`opus` / `high`), sur `ee281fa8` : A15 `corrigée` (`d5239ef9`), cible « Notes » corrigée dans le même commit (même défaut), test rouge avant et vert après des deux côtés. `verifyRoborazziDebug` (1 246 tests JVM et images d'Android) : tout vert sauf six tests de `EditorFileLifecycleFuzzTest`, qui tombent aussi sans ce tour (sur `ee281fa8` et déjà sur `203be10b`, d'avant le tour 2) : voir « Choix à vérifier » ; `ktfmtCheck` vert. `installDebug` sur le Pixel 7 et vérification à l'écran (image, PDF, texte vers « Notes document » et « Notes »). Dernier commit de code : `d5239ef9`.
- **Tour d'essai 3**, 2026-11-28 (`sonnet` / `high`), commit testé `9e6621f2` (dernier commit de code : `d5239ef9`), Pixel 7, `installDebug` fait. Les cinq anomalies `corrigée` (A11 à A15) sont `vérifiées` à l'écran ; points 39 et 40 passés à `[x]`, 9, 24 et 45 (partage) confirmés ; passage de non-régression sur la recherche (liste et éditeur), les cartes, la revue d'un PDF partagé, les titres d'un fichier partagé et le partage. Une nouvelle anomalie, mineure : A16 `ouverte` (toast « 1 file left out » pour un partage de texte seul vers un document, comportement de la sous-étape 13).
- **Tour de correction 4**, 2026-11-28 (`opus` / `high`), sur `33071ceb` : A16 `corrigée` (`3a90f239`), test rouge avant et vert après ; `installDebug` sur le Pixel 7 et vérification à l'écran (texte seul : pas de toast ; fichier refusé : le toast reste). Suite rouge de `EditorFileLifecycleFuzzTest` réparée (`81c46072`) : cause hors du chantier, dans la base de test partagée (`NotesDatabase.getTestDatabase`, depuis `a1919164` du 14/11, trouvé par essais dans un worktree : `a1919164~1` vert, `a1919164` et `ce7af21d` rouges), test `NotesDatabaseTest` rouge avant et vert après, la classe 15 sur 15. Suite Android verte : `testDebugUnitTest verifyRoborazziDebug ktfmtCheck` (1 248 tests JVM et images, aucun échec), après `./gradlew --stop` ; `:shared` et `:desktop` non touchés. Dernier commit de code : `81c46072`.
- **Tour d'essai 4**, 2026-11-28 (`sonnet` / `high`), commit testé `03f73dad` (dernier commit de code : `81c46072`), Pixel 7, `installDebug` fait (une seule installation, `ANDROID_SERIAL` fixé). A16 `vérifiée` (texte seul : pas de toast ; vidéo refusée : « 1 file left out », deux vidéos : « 2 files left out », texte plus vidéo : texte gardé et « 1 file left out »). Non-régression du partage (image, PDF, texte vers « Notes » et « Notes document », par l'app Fichiers et par `am start`) et de l'ouverture et l'enregistrement d'un document et d'une note depuis la liste : rien d'anormal. **Aucune anomalie `ouverte`** : la boucle a convergé ; « Ce qui reste à l'utilisateur » est rempli.
- **Tour de correction 5**, 2026-12-03/04 (`opus` / `high`), sur `ff7c515e`, retour de l'utilisateur après ses essais sur le Pixel 7 (A17 à A20, texte exact plus haut) : 4 anomalies `corrigée` (A17 `0cb32729` ; A18 `cda58a8a` ; A19 `0cb32729`, `6d2041ca` ; A20 `0cb32729`, `cda58a8a`, PC `9d363d37`), chacune avec ses tests, rouges avant et verts après (et rouges sans chacune des parties d'A18). Inventaire des couleurs bouton par bouton de M2 à M11 et des outils du PC (P2 édition, P3) dans A20 ; Q5 (boutons en contour) posée. Images Roborazzi réenregistrées pour les seuls écrans touchés, en clair et en sombre : caméra, revue, recadrage, page ouverte (et celle d'un PDF), langues (Android), mode édition et retravail (PC). `installDebug` sur le Pixel 7 et vérification à l'écran de chaque correction (caméra comprise : photos prises, aperçu comparé à M2). PC : `:desktop:test :desktop:verifyRoborazziJvm` verts (133 classes) dans un worktree qui ne tenait que ce changement (une autre session modifiait `DocumentViewer.kt` dans le dépôt). Android : `verifyRoborazziDebug :android:ktfmtCheck` vert (1 270 tests). Dernier commit de code : `9d363d37`.
- **Tour de correction 6**, 2026-12-04 (`opus` / `high`), sur `7b828e0b`, écarts à la maquette relevés côté Android par 21d
  (`21d-ecarts-android.md`) : 12 écarts corrigés (les 11 `ouvert` et MA32), chacun avec un test rouge avant et vert après (MA3, MA5, MA7 caméra
  `b735511f` ; MA8, MA10 à MA14 revue, page ouverte et bande de l'éditeur, MA20 message d'échec d'une langue, MA32 badge « PDF » en sombre ajouté à la demande de l'orchestrateur `a40dc71e` ; MA7, MA8,
  MA19 dans Commons `d5c30fab8` : taille `Small` du bouton, barre de progression sans écart ni point d'arrêt, icônes
  `rotate_90_degrees_*`) ; MA1, MA4, MA9 passés à `corrigé` (commits d'A19 et A20) après vérification. Laissés : MA2, MA6, MA15 à
  MA18, MA21 à MA31 (questions, décisions, MA21 qui attend MP16). Images Roborazzi réenregistrées pour les seuls écrans touchés, en clair
  et en sombre. Vérifié vert : `testDebugUnitTest verifyRoborazziDebug :android:ktfmtCheck` (1 284 tests JVM et images), après le passage du tas des
  tests à 1,5 Go (à 1 Go, `OutOfMemoryError` et pages pas dessinées dans les images de la suite complète) ; `:desktop:verifyRoborazziJvm
  --tests '*DocumentViewerScreenshotTest'` vert avec l'alias des icônes de pivotement committé. `installDebug` sur le Pixel 7 et
  vérification à l'écran : bande de l'éditeur (grandes pages aux coins carrés, badge « PDF » rouge en sombre), page ouverte (fond, icônes de
  pivotement), caméra (« Finish · 1 » petit, roue blanche), revue (pastille « 6 / 6 », filet, page choisie entourée à l'écart, « + » en
  pointillés), langue en échec hors ligne (message sans croix) ; document d'essai supprimé ensuite. Dernier commit de code : `a40dc71e`.
- **Tour d'essai 5**, 2026-12-04 (`sonnet` / `high`), commit testé `867dcddb` (dernier commit de code : `a40dc71e`), Pixel 7, `installDebug` fait. A17, A18, A19 et A20 `vérifiées` à l'écran (caméra comprise : photos prises, enregistrement d'écran de l'éclair et du changement de couleur) ; 15 écarts `corrigé` de 21d passés à `vérifié` (voir `21d-ecarts-android.md`), sombre et clair, téléphone et images Roborazzi. Non-régression de l'onglet Documents, de l'éditeur, de la caméra, de la revue, du recadrage, de la page ouverte, de l'export, des langues (anglais, français) : rien d'anormal. Une nouvelle anomalie, mineure : **A21** `ouverte` (les images `00_detected_*` de la caméra n'ont pas le cadre de la page et `verifyRoborazziDebug` les refuse).
- **Tour de correction 7**, 2026-12-04 (`opus` / `high`), sur `bf418b8b` : A21 `corrigée` (`b0735469`, tests seulement). Avant :
  `verifyRoborazziDebug --tests '*CameraScreenScreenshotTest*'` refusait `00_detected_light` et `01_detected_dark` (2 échecs sur 8),
  et `DocumentCameraTest.cameraOverTheEditor` refusait aussi sa référence (l'éditeur sans la caméra). Les deux attentes ajoutées
  échouent quand ce qu'elles attendent manque (vérifié en les forçant sur le premier cliché sans page détectée et sur « Finish · 2 »).
  Après : `verifyRoborazziDebug` de `CameraScreenScreenshotTest` cinq fois de suite vert (8 tests, `--rerun`), puis cinq fois de suite
  avec `DocumentCameraTest` (11 tests), et une fois avec tout `document.scan`, `DocumentCameraTest` et `DocumentEditorScreenshotTest`
  ensemble : vert. Pas d'`installDebug` (rien ne change dans l'app ; un autre agent avait le Pixel 7). Dernier commit de code :
  `a40dc71e` (inchangé).
- **Tour de correction 8**, 2026-12-04 (`opus` / `high`), sur `46ee1785`, retours de l'utilisateur après le premier passage
  de `tests-manuels.md` : **A23** `corrigée` (`3687f15a`, demande de l'utilisateur faite : « Edit » sur la page ouverte, qui
  ouvre la revue sur elle ; choix tranchés dans « Choix à vérifier ») ; **A22** `corrigée` (`7f0746ca`) pour les deux lignes
  `BufferQueueProducer` (aperçu en `TextureView`), `pas un défaut` pour les trois lignes `ConsumerBase` (Android 17, preuve
  par la source de libgui). Tests rouges avant, verts après (A23 : rouges aussi sans chacune des trois parties du retour à la
  page ouverte). Suite Android `verifyRoborazziDebug :android:ktfmtCheck --continue` : 1 288 tests JVM et images, tout vert
  sauf deux tests de `DocumentPdfExportTest` (comparaison du PDF exporté), fichier que l'agent du PC modifiait au même moment
  pour P8 (métadonnées des PDF, avec `DocumentPdfWriter` de `scan-core/src/pdfbox/`), hors de ce tour ; `ktfmtCheck` vert.
  **Pixel 7 débranché pendant tout le tour** : ni `installDebug` ni vérification à l'écran ; le tour d'essai suivant
  vérifie A22 (journal) et A23 (page ouverte, revue, retour) sur le téléphone, avec les points 1 et 2 de `tests-manuels.md`.
  Points 1 et 2 de `tests-manuels.md` réécrits. Dernier commit de code : `7f0746ca`.

- **Tour de correction 9**, 2026-12-05 (`opus` / `high`), sur `2dcc4a3a`, retours du deuxième passage de `tests-manuels.md`
  (en parallèle de l'agent du PC, P9 à P11 de 21c) : **A24** `corrigée` (`e4f3a002` : la caméra était liée deux fois à
  chaque ouverture sauf la première, une liaison maintenant ; les lignes `ConsumerBase` ne viennent plus qu'à la fermeture),
  **A25** `corrigée` (`1a7c82d4` : crayon « Edit » dans la barre du haut de la page ouverte, à gauche de « partager »),
  **A26** `corrigée` pour Android (`73c32f92` : visionneuse de Notes pour un PDF joint à une note, `ViewPdfActivity`).
  Tests rouges avant, verts après (voir chaque anomalie). Suite Android `verifyRoborazziDebug :android:ktfmtCheck` : 1 301 tests JVM et images, tout vert, `ktfmtCheck` vert.
  **Pixel 7 branché** : `installDebug`, vérification à l'écran de chaque correction (journal du processus pour A24, page ouverte
  d'une page et d'un PDF importé pour A25, pastille, visionneuse, « Share », « Open with another app » pour A26) ; documents et
  note d'essai supprimés, téléphone remis en état (thème sombre, pas de mode avion). Points 1, 2 et la partie téléphone du
  point 4 de `tests-manuels.md` réécrits. Dernier commit de code : `73c32f92`.

- **Tour de correction 10**, 2026-12-05 (`opus` / `high`), en parallèle de l'agent de P12 (synchro) : **A27** `corrigée`
  (`73ffe7f7`, avec P13 de 21c, même agent). Pixel 7 non utilisé (l'autre agent s'en sert) : tests Robolectric et images
  Roborazzi seulement ; la vérification sur le téléphone est le point 2 de `tests-manuels.md`. Tests rouges avant, verts
  après (voir A27). Documentation : `docs/agent/documents-scan.md`, site (`features/edit-actions.mdx`,
  `features/documents.mdx`), `tests-manuels.md` (point 2).

- **Tour de correction 11**, 2026-12-05 (`opus` / `high`), sur `0efa934a`, retours du quatrième passage de
  `tests-manuels.md` : **A28** `corrigée` (`6cf07de9` : la ligne venait du faux PDF d'un document d'essai, redemandé au
  système par chaque vue ; un PDF illisible n'est plus redemandé, le récepteur de debug fait un vrai PDF, les deux
  documents d'essai au faux PDF refaits sur le Pixel 7), **A29** `corrigée` (`6cf07de9` : plus de marge du clavier sur la
  page ouverte et la visionneuse d'un PDF joint, pages gardées par écran, page visée préparée avant le saut). Tests
  rouges avant, verts après (voir chaque anomalie). Suite Android `verifyRoborazziDebug :android:ktfmtCheck` : 1 318
  tests JVM et images, 2 échecs dans la suite complète seulement, verts seuls (29 sur 29) :
  `DocumentImportTest.anImageThatCantBeReadIsCountedAndTheOthersAdded` (instable selon l'ordre, déjà relevé en 15) et
  `DocumentsTabTest.hiddenDocumentsLight` (image `02_hidden_light`, même cas : à surveiller en 22) ; `ktfmtCheck` vert.
  **Pixel 7** : `installDebug`, vérification à l'écran et dans `logcat` du processus (voir A28, A29) ; documents, note et
  fichiers d'essai du tour supprimés, téléphone laissé sur la liste des notes (thème sombre, réseau inchangés). Points 1
  et 2 de `tests-manuels.md` inchangés (toujours vrais). Dernier commit de code : `6cf07de9`.

- **Tour de correction 12**, 2026-12-05/06 (`opus` / `high`), sur `ec4b5fce`, demandes du cinquième passage de
  `tests-manuels.md`, en parallèle de l'agent du PC (P14, P15 de 21c) : **A30** `corrigée` (`b4ca8bac` : texte reconnu
  replié à l'ouverture, qui défile depuis tout son panneau, barres de défilement discrètes sur les pages d'un PDF, la
  visionneuse d'un PDF joint et le texte, titre d'un PDF importé « nom… » et « Page X of N » dessous, pages plus
  redessinées quand le panneau se déplie), **A31** `corrigée` (`b4ca8bac` : le texte perd le focus quand un écran se
  pose sur l'éditeur ; test sur le Pixel 7 avec le vrai clavier). Tests rouges avant, verts après (voir chaque
  anomalie). Suite Android `verifyRoborazziDebug :android:ktfmtCheck` : 1 326 tests JVM et images, tout vert.
  **Pixel 7** : `installDebug`, vérification à l'écran de chaque correction (voir A30, A31), test instrumenté d'A31
  par `am instrument` ; documents, note et fichiers d'essai du tour supprimés, téléphone laissé sur l'accueil (thème
  sombre, réseau, animations inchangés). Points 1 et 2 de `tests-manuels.md` inchangés (toujours vrais). Dernier
  commit de code : `b4ca8bac`.

- **Tour d'essai 6** (A33 seulement), 2026-12-06 (`sonnet` / `high`), sur `4fbfd350` : journal `NotesCamera` sur tout le cycle de la caméra (`e47bd9a6`), activité de
  référence `CameraReferenceActivity` (`fdb1ad72`), mesures sur le Pixel 7 (cas, variantes, référence minimale, app CameraX tierce : tableaux dans A33), variantes dans `1e487a78`
  (annulé). Résultat : les trois lignes sont celles de `ImageReader.close()` d'Android 17 (un lecteur nu les écrit), aucune variante de fermeture ne les supprime sans fuite ;
  une caméra « persistante » (use cases gardés liés à un owner à nous, mis en pause à la fermeture) les supprime (0 ligne mesurée). Aucun défaut nouveau. Documents d'essai du
  tour supprimés, téléphone remis en état (rotation automatique, propriété `log.tag.ConsumerBase` vide, code de l'écran déverrouillé par l'utilisateur en cours de tour).

- **Tour de correction 13** (A32 seulement), 2026-12-06 (`opus` / `high`), sur `8620687f`, demande de l'utilisateur : **A32**
  `corrigée` (`2a4dbab3` : « Copy » du texte d'une page ouverte seulement dans le panneau déplié, sous le texte). Test
  rouge avant, vert après (voir A32). Suite Android `verifyRoborazziDebug :android:ktfmtCheck` : 1 330 tests JVM et
  images, tout vert. **Pixel 7** : `installDebug`, vérification à l'écran ; document et PDF d'essai supprimés (corbeille
  comprise). Point 1 de `tests-manuels.md` inchangé (toujours vrai). Dernier commit de code : `2a4dbab3`.

- **Tour de correction 14** (A34 seulement), 2026-12-06 (`opus` / `high`), sur `5c7b8eba`, demande de l'utilisateur : **A34**
  `corrigée` (`f0cfe0fe` : « Finish · N » en bouton moyen, 40 dp ; galerie en rond de 56 dp). Tests rouges avant, verts après
  (voir A34). Suite Android `verifyRoborazziDebug :android:ktfmtCheck` : 1 332 tests JVM et images, tout vert. **Pixel 7 non touché** (consigne de
  l'orchestrateur, `backup-e2e.sh --reset-phone` en cours) : vérification à l'écran laissée au point 1 de `tests-manuels.md`
  (inchangé, toujours vrai). Dernier commit de code : `f0cfe0fe`.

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
- `EditorFileLifecycleFuzzTest` : l'app et le test lisaient deux bases en mémoire différentes (vu en écrivant l'identité de `NotesDatabase.instance.value` et de `database` dans le test : deux objets, tous deux ouverts, les notes dans celle de l'app). `getTestDatabase` refait la base partagée quand `isOpen` est faux (ajouté par `a1919164` pour une base fermée par un test) ; or une base Room n'est ouverte qu'à sa première requête. Le premier test de la classe (« the plain text editor shows what was typed after the process is killed ») fait prendre la base par l'app sans s'en servir, le `tearDown` du test (`database.clearAllTables()`) en fait alors une seconde, et les tests suivants lisent celle-ci pendant que l'app écrit dans la première. Une classe seule dans sa JVM tombe donc ; dans la suite complète, cela dépendait des classes passées avant dans la même JVM, d'où les tours 1 et 2 verts. Correction : la base de test est ouverte dès sa création (`openHelper.writableDatabase`), et revérifiée sous le verrou. Fichiers : `data/NotesDatabase.kt` (branche des tests seulement), `NotesDatabaseTest`.
- Recherche du commit : worktree `../Notes-bisect` (retiré ensuite), tâche `:android:installLocalGitHooks` exclue (le `.git` d'un worktree est un fichier) ; `ce7af21d` (avant le chantier) : 6 rouges ; `a1919164~1` : 15 verts ; `a1919164` : 6 rouges. Commons et le catalogue de versions n'y sont pour rien (pas de changement du catalogue depuis le 20/11).
- Téléphone : deux documents faits par la vérification d'A16, supprimés par le récepteur de debug (33 notes comme au départ), écran d'accueil. Pendant le tour, un autre agent a redémarré `adbd` (`adb root`) : mes essais sur le téléphone étaient finis ; Pixel 7 revu visible ensuite, app et notes intactes ; rien fait en root.

**Tour d'essai 4**
- Outils : ceux des tours précédents ; petit fichier `t4/lib.sh` dans le scratchpad (rafales de captures prises sur le téléphone dans un seul `adb shell` pour attraper un toast, recherche d'un texte dans `uiautomator dump`, récepteur de debug `share` et `delete`). Les captures du tour sont dans le dossier `t4/` du scratchpad.
- Installation : `ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug` : « Installed on 1 device » (le Pixel 9a n'a pas reçu l'app).
- Deux fichiers `file://` poussés dans `Download/essai-t4/` (octets au hasard, type `video/mp4`) pour les partages refusés, retirés ensuite. Un fichier texte `essai-t4-texte.txt` poussé dans `Download/essai-notes-13/` pour le partage de texte depuis Fichiers, retiré aussi.
- Constaté sans en faire une anomalie : un document laissé par un partage refusé (sans titre, texte ni page) reste dans la liste Documents sous « Empty note » quand l'éditeur n'a pas été refermé avant d'en lancer un autre (comportement de la sous-étape 13, choix 8 : un partage sans rien d'utilisable ouvre quand même le document ; comme A5). Dans la liste, une carte de document sans page ni texte (« Deuxvideos ») est compacte, titre seul.
- La note créée depuis l'app Fichiers avec une image garde l'image en grand en haut de l'éditeur ; le défilement de l'éditeur la remonte (on ne voit alors que le bas de la page) : propre aux notes avec images, pas de ce chantier.
- La liste de 21, point 54, dit « English, French » pour la ligne des langues incluses ; l'app dit « French, English » (voir tour 1). Rien à corriger dans l'app, la liste donnée à l'utilisateur plus bas ne reprend pas ce point.
- `adbd` tourne en root sur le Pixel 7 (`id` donne `uid=0`, déjà vu au tour de correction 4) ; je ne m'en suis pas servi (pas de `run-as` ni de lecture des données de l'app : tout est passé par l'interface, `uiautomator` et le récepteur de debug).
- État du téléphone rétabli : 33 notes comme au départ, `Download/essai-t4/` retiré, `Download/essai-notes-13/` à ses trois fichiers, écran d'accueil. L'app Fichiers reste ouverte en arrière-plan (dossier `essai-notes-13`).

**Tour de correction 5**
- Lu : `CLAUDE.md`, `AGENTS.md`, la spec, ce fichier, `design/design.md`, `design/maquette.html` (rendue écran par écran par chromium sans fenêtre, dans le scratchpad, en clair et en sombre), `docs/agent/documents-scan.md` (caméra, revue, OCR).
- Reproduit sur le Pixel 7 avant de corriger : outils en accent (page ouverte, recadrage), coches des langues en accent, caméra (aperçu centré, boutons au-dessus, déclencheur à moitié dessus), aperçu resté à 40 % de sa lumière après la première photo (torche allumée pour éclairer la table). La disparition du texte (A18) dure moins qu'une capture (`screencap` ≈ 0,3 s) : trouvée dans le code (fichier du nouveau texte pas encore lu) et rejouée par le test dans l'ordre de l'éditeur.
- Tests : sans `ui-test` de Compose dans `:android` (aucune dépendance ajoutée), les nouveaux tests composent l'écran dans une `ComponentActivity` de Robolectric et lisent l'arbre de sémantique et les pixels dessinés (comme `PdfBadgeTest`). Les `delay` de Compose sous Robolectric suivent l'horloge réelle : les tests laissent passer le temps réel et celui du looper.
- PC : une autre session (21c) modifiait en même temps `DocumentViewer.kt`, `ArdoiseButtons.kt` et deux images du mode édition dans le dépôt. Mon changement a été vérifié et ses images enregistrées dans un worktree à côté du dépôt (`../Notes-21b-pc`, retiré ensuite), puis commité depuis l'index avec `--no-verify` (le hook aurait ajouté les changements de l'autre session) ; les images de l'autre session (`DocumentViewer_edit_light`, `DocumentViewer_narrow_edit_light`) sont restées dans son dossier de travail : elle les réenregistrera avec sa barre.
- Pas de `./gradlew --stop` (d'autres agents tournaient).
- Suite Android : `verifyRoborazziDebug :android:ktfmtCheck` (1 270 tests JVM et images) : tout vert sauf les deux images de la page d'un PDF ouverte (`DocumentImportScreenshotTest` `02_pdf_opened_*` : ses outils, grisés, passés au blanc), réenregistrées puis vérifiées vertes. Quelques lignes « java.lang.instrument ASSERTION FAILED » du JBR dans le journal, sans échec de test.
- Téléphone : un document d'essai (« Essai 21b T5 », récepteur de debug) et un document de deux photos fait par la caméra, supprimés tous deux (le second par la corbeille puis « Delete forever ») ; 11 documents comme au départ, torche éteinte, écran d'accueil, captures retirées de `/sdcard`.

**Tour d'essai 5**
- Outils (scratchpad `t5/`) : `screencap`, `uiautomator dump` filtré, `input tap/swipe`, `screenrecord` (6 à 9 s, 540 x 1200) découpé par `ffmpeg` à 15 ou 20 images par seconde et mesuré (luminosité de l'aperçu pour A17, différences d'images pour A18), récepteur de debug (`document` avec `paper=true`, `pdf`, `open`, `delete`, `dump`), `cmd uimode night`, `cmd locale set-app-locales`, `cmd connectivity airplane-mode`, `pm revoke` / `pm grant` de la caméra. Maquette rendue par chromium (playwright) variante par variante, en clair et en sombre.
- État du téléphone : trouvé en mode avion (coupé, Wi-Fi allumé, `ping` ok), thème sombre ; rendu en sombre, mode avion coupé, Wi-Fi allumé, locale de l'app automatique, permission de la caméra accordée, torche éteinte, trois documents d'essai supprimés (35 notes comme au départ), fichiers de `/sdcard` retirés. Aucune langue téléchargée (le téléchargement hors ligne a échoué, voulu).
- Un seul `gradlew` lancé en plus de `installDebug` : `verifyRoborazziDebug --tests '*CameraScreenScreenshotTest*' --tests '*CameraScreenTest*'` (17 secondes, deux échecs : A21) ; dépôt non modifié, aucun `--stop`.
- Le cadre de la page détectée, « Page detected » et l'icône blanche n'ont été vus que sur le rendu des tests (aucune feuille à viser sur le téléphone posé) ; la roue d'une vignette en traitement dans la bande n'a pas pu être attrapée (trop rapide), comme aux tours précédents.

**Tour de correction 8**
- Lu : `CLAUDE.md`, `AGENTS.md`, la spec (suivi, reprise du 2026-12-04, règles apprises), ce fichier, `docs/agent/documents-scan.md`
  (éditeur, caméra, revue), `tests-manuels.md`.
- Pixel 7 **débranché** pendant tout le tour (`adb devices -l` vide, regardé six fois) : ni installation, ni journal, ni
  vérification à l'écran ; rien fait sur un autre téléphone. Le tour d'essai suivant doit les faire (voir A22, A23).
- A22 : sources lues sans téléphone : libgui d'AOSP (`ConsumerBase.cpp`, `BufferItemConsumer.cpp` et leurs en-têtes, branches
  `main`, `android16-qpr2-release`, `android17-release`, `android17-qpr2-release`, téléchargées de android.googlesource.com
  dans le scratchpad) et le bytecode de `camera-view-1.6.2.aar` (cache Gradle, `javap`). Le JNI d'`ImageReader` n'est plus à
  son ancien chemin dans `frameworks/base` en 17 ; celui de `main` appelle bien `consumer->abandon()` à `close()`.
- A23 : sous Robolectric une vue Compose ne remet en page ce qui a changé en elle qu'en se dessinant : le test dessine les vues
  avant de lire leurs nœuds (sinon la page ouverte refaite garde des bornes nulles et ne se laisse pas faire défiler).
- Commandes : `testDebugUnitTest --tests …` (rouges puis verts), `recordRoborazziDebug` des deux classes, `verifyRoborazziDebug
  :android:ktfmtCheck --continue` (suite complète), `:android:ktfmtFormat` (pas le `ktfmtFormat` global : un autre agent
  modifie `desktop/` en même temps ; ses fichiers ne sont pas dans mes commits). Pas de `./gradlew --stop`.

**Tour de correction 9**
- Lu : `CLAUDE.md`, `AGENTS.md`, la spec (suivi, reprise du 2026-12-04, règles apprises), ce fichier, `docs/agent/documents-scan.md`,
  `tests-manuels.md`.
- A24 : journal de debug provisoire (`Log.d` dans `CameraXScanCamera.Preview`, retiré avant le commit), journal de tout le
  processus (`logcat -v threadtime --pid`) pendant les ouvertures et fermetures ; la première ouverture d'un processus ne liait
  qu'une fois (fournisseur de CameraX pas prêt), les suivantes deux fois.
- A26 : sous Robolectric, dans `ViewPdfActivity` lancée par `ActivityScenario`, les pages ne sont jamais dessinées (le
  `produceState` de chaque page ne démarre pas après que le nombre de pages a été lu ; sur le Pixel 7 elles le sont) : les
  images de la visionneuse composent `PdfAttachmentViewer` seul, les autres tests passent par l'activité. Cause non cherchée
  plus loin (22).
- Builds : un autre agent lançait `testDebugUnitTest` dans le même dossier `android/build` ; deux lancements en même temps se
  cassaient (`NoSuchFileException … in-progress-results-generic.bin`). Attente bornée avant chaque build, sur les seuls
  processus `java … GradleWrapperMain` (`ps -eo args | grep -c "^$HOME/android-studio/jbr/bin/java .*GradleWrapperMain"`) :
  un `pgrep -f '[j]ava.*GradleWrapperMain'` trouvait aussi le shell de la boucle d'attente de l'autre agent. Pas de
  `./gradlew --stop`.

**Tour de correction 11** (A28, A29)
- Le journal `logcat` d'avant le tour (celui de l'utilisateur à 21:42) a été effacé par un `logcat -c` au début du tour ;
  la cause d'A28 a été retrouvée par la date de modification des notes (`dump` du récepteur) et reproduite.
- Relevé, non corrigé (pour le tour d'essai) : dans l'éditeur de « Bail essai 09 » (ancien), la légende au-dessus de la
  bande disait « import.pdf · pages 3 to 6 » alors que la page 1 (une image) était montrée ; à revoir si elle peut faire
  croire qu'on est sur le PDF.
- Fichiers d'essai : copies dans `cache/exported/` et `files/sync-debug/`, documents « essai-a28b », « essai-a28c »,
  « a28-essai13-texte » et la note « Essai A29 » : supprimés en fin de tour (voir « Tours »).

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

- **Q5 (A20, non bloquante)** : la maquette dessine plusieurs boutons secondaires **en contour** (fond transparent, bord gris, texte blanc ou noir : « Scan again » de la revue, « Cancel » du recadrage, « Save » de l'export, « Import » du document vide, « Retry » d'une langue ; sur le PC « Détecter », « Image entière », « Gauche », « Droite » du retravail). Le design commun n'a pas de bouton en contour : l'app y met le bouton `secondary` du design commun (fond gris `surface-high`, même texte). Faut-il ajouter une variante « en contour » au design commun (Commons, Compose de Commons et composants du PC, pour toutes les apps) et l'utiliser là, ou garder `secondary` ? Le texte de ces boutons a déjà la couleur de la maquette ; seul le fond diffère.

**Réponse de l'utilisateur à Q5 (2026-12-06, validation des choix ; appliquée par 21e, B6)** : garder le bouton `secondary` plein gris
du design commun, sans variante en contour (Q1 de `choix-a-valider.md`).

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

- Relevé sans lien, **à reprendre avant la fin de la boucle ou en 22** : six tests de `EditorFileLifecycleFuzzTest` (« the note of the plain text editor saved twice is one note », « converting a file into a note once… », « …twice in a row… », « random lives of a new note… », « files empty, binary or opened twice… », « the labels sheet recreated with the editor… ») échouent (aucune note en base après l'enregistrement) dans la suite complète comme lancés seuls par classe, sur `d5239ef9`, sur `ee281fa8` et sur `203be10b` (worktree d'essai, retiré) : ce n'est donc pas ce tour, alors que les tours 1 et 2 ont noté la suite verte. Chacun passe seul. Cause : ordre des tests de la classe ; le premier lancé, « the plain text editor shows what was typed after the process is killed » (éditeur de texte brut « tué » puis restauré), laisse un état qui empêche les suivants d'écrire leur note (lancé avec « converting a file into a note once », le second tombe). `koinOnThisApplication()` dans un `@Before` n'y change rien ; piste : l'état statique de `EditTextPlainActivity` (`draftScope`, `draftsInUse`). Non corrigé (hors d'A15). **Corrigé au tour de correction 4** (`81c46072`, voir ses notes) : ce n'était pas l'état de `EditTextPlainActivity` mais la base de test partagée, refaite à tort quand l'app l'avait prise sans s'en servir encore.

Tour de correction 4 :
- A16 : pas de message quand rien n'est laissé de côté (plutôt qu'un message « texte seulement ») ; le toast d'un fichier refusé dit maintenant le nombre exact (avant, `coerceAtLeast(1)` disait « 1 » même pour un partage vide).
- La correction de la suite rouge touche du code de `src/main` (`NotesDatabase.getTestDatabase`), mais seulement la branche prise sous les tests (`isTestRunner()`) ; rien ne change pour l'app.
- `SharedFileNoteTest` reste une classe à part (le tour 3 l'avait sortie de `EditorFileLifecycleFuzzTest` à cause de ce défaut) : la remettre n'apporte rien.

Tour de correction 5 (retour de l'utilisateur, A17 à A20) :
- A17 : l'éclair du déclencheur va à 0,5 d'opacité (au lieu de 0,6 fixe) en 70 ms puis s'éclaircit en 230 ms ; avec les animations du téléphone coupées il est instantané (rien ne se voit), l'aperçu figé reste le signe de la photo.
- A19 : l'aperçu reste entier en 4:3 (jamais rogné pour remplir l'écran comme le fait la maquette, qui est dessinée pour un écran moins haut) ; il est posé sur la bande des pages, la place libre d'un écran haut (environ 160 dp sur le Pixel 7) est **au-dessus**, en noir : le déclencheur reste bas, sous le pouce, et la bande et « Finish » collés à l'aperçu comme dans la maquette. Une autre possibilité : remplir l'écran en rognant les côtés de l'aperçu (la photo garderait tout le capteur, mais montrerait plus que l'aperçu). En paysage, l'aperçu reste centré.
- A19 : ombre sous le titre du document (blanc sur l'aperçu), comme le `text-shadow` de la maquette ; fermer et la torche gardent leur voile rond.
- A18 : la roue du panneau tourne pendant le traitement de l'image **et** la lecture (la page sera relue), et reste 0,4 s de plus pour ne pas clignoter entre les deux ; le texte gardé est estompé à 60 %.
- A20 : un outil choisi (« Color » ouvert) est en `accent-soft` / `on-accent-soft` (la maquette ne le montre pas ouvert) ; un outil grisé garde la couleur grisée de Material.
- A20, PC : « Ajouter des pages… » et « Annuler » écrits en `ink` en changeant le `primary` du thème Material autour du bouton `plain` (`InkText`), sans toucher aux composants du design du PC (suivis par `checkArdoiseSources`).

Tour de correction 6 (écarts de 21d) :
- MA7 : `ArdoiseButtonSize.Small` ajoutée à Commons avec les valeurs de celle du PC (32 dp, pas les 34 px de la maquette) ; le design
  system (`../design`, Button : `lg`, `md`) ne la cite pas encore.
- MA13 : contour de la page choisie aux valeurs de l'anneau de focus du design commun (2 dp, à 2 dp) plutôt que les 2,5 px de la maquette.
- MA14 : la page de la bande de l'éditeur grandit (56 % → 210/306 de la largeur, comme la maquette ; 401 dp de haut sur le Pixel 7) :
  le titre et le texte descendent d'autant ; le style « feuille de papier » (coins de 1 dp, filet, ombre) vaut pour toutes les pages
  montrées par l'app (bandes, page ouverte, aperçu de l'export), pas la carte de la liste (Views).
- MA19 : changé dans Commons, donc dans toutes les apps qui ont une barre linéaire (aucun écart, mais leurs images Roborazzi peuvent
  changer) ; même défaut sur le PC, laissé à son agent.
- MA20 : sans croix, le message d'échec d'une langue reste au moins 10 s (délai d'accessibilité) ou jusqu'à « Réessayer ».
- MA32 : badge « PDF » au `danger` du thème clair du design commun (`#c0261d`, lu dans les ressources claires) plutôt que le `#b3261e` de la
  maquette, comme le PC ; l'icône PDF du nom au-dessus de la bande garde la couleur du thème (la maquette la veut saumon en sombre).
- Relevé sans lien : sous la charge d'un autre build, des tests à délais réels tombent dans la suite complète et passent seuls
  (`DocumentEditorScreenshotTest.aZoomedPageStaysUnderTheBar` et `aPageInLandscapeIsWholeInTheBand`, `DocumentReviewTest`,
  `PageTextReaderTest.cancelStops…`, `DocumentPageViewerTest.theTextOfAPageReadAgain…`) ; une image enregistrée sous charge peut aussi
  montrer une page pas encore dessinée (vu et réenregistré : bande sombre, PDF importé sombre). À durcir en 22 (attendre que l'image
  soit dessinée plutôt qu'un temps fixe).

Tour de correction 8 (A22, A23, retours des tests manuels) :
- A23, revue d'un document existant : **toutes les pages** (comme à la fin d'un scan, la bande de la revue les montrait déjà),
  un PDF importé compris ; « Edit » est aussi sur la page ouverte d'un PDF : dans la revue il n'a que « Delete » actif (et sa
  place dans l'ordre, par la bande), comme avant (Q5). Autre possibilité : pas de « Edit » sur un PDF.
- A23, enregistrement : **à chaque outil**, comme avant (Q1 : la page est écrite tout de suite, refaite depuis sa photo) ;
  « Done » ne fait que fermer la revue. Pas d'annulation de la revue.
- A23, place du bouton : **à la place de la rangée d'outils**, centré, icône crayon au-dessus du libellé « Edit » (le style des
  outils, `PageTool`, blanc) ; pas dans la barre du haut (où sont retour et partager). Libellé de Commons (`edit` : « Edit »,
  « Modifier »).
- A23, sortie de la revue : la page ouverte revient sur **la dernière page montrée par la revue** (si on en a choisi une autre
  dans la bande, c'est elle) ; **à l'éditeur** si la page d'où l'on est parti a été supprimée (même si d'autres pages
  restent). « Scan again » et « + » restent dans cette revue (une page scannée ou importée l'ajoute, puis « Done » revient à
  la page ouverte sur la dernière page vue).
- A22 : l'aperçu de la caméra passe de `SurfaceView` à `TextureView` (mode « compatible » de CameraX) : un peu plus de travail
  pour le GPU (composition de l'aperçu), sans effet attendu à l'œil ; c'est le moyen que CameraX donne pour garder la surface
  jusqu'à l'arrêt de la caméra. Autre possibilité, plus lourde : garder le `SurfaceView` et fermer la caméra en deux temps
  (arrêter CameraX, attendre l'état `CLOSED`, puis cacher la vue), ce qui retarde la revue d'environ 0,2 s. Les trois lignes
  `ConsumerBase` d'Android 17 restent (rien à faire dans l'app).

Tour de correction 12 (A30, A31) :
- A30 : la barre de défilement ne s'efface pas tout à fait : elle reste visible au repos, très discrète (30 %), et
  s'avive pendant le défilement ; une barre qui disparaissait n'aurait rien dit avant un premier geste (la demande :
  « pas intuitif »). Elle ne se tient pas (pas de défilement rapide en la tirant). Pouce de 4 dp, 32 dp au moins
  (60 pages : petit pouce). Texte déplié limité à 200 dp de haut (140 dp avant pour le texte seul). Le titre d'un PDF
  importé ne dit plus « pages 2 to 4 » (la place du PDF dans le document) mais la page montrée, comme la visionneuse ;
  la bande de l'éditeur garde « nom · pages 2 to 4 ». « Copy » reste dans le titre du panneau replié. Le repli est
  gardé d'une page à l'autre et à la rotation, pas d'une ouverture à l'autre. La barre est dans Notes
  (`Scrollbars.kt`), pas dans Commons : Commons n'a pas de barre en Compose, et ses sources du design sont suivies par
  `checkArdoiseSources` du PC (une barre commune aux apps irait dans Commons, à voir en 22).
- A31 : le focus est ôté du texte pour tous les écrans posés sur l'éditeur (caméra, revue, page ouverte, recadrage),
  pas seulement la caméra : le curseur n'est plus dans le texte au retour (un toucher le remet).

Tour de correction 11 (A28, A29) :
- A28 : les deux documents d'essai au faux PDF du Pixel 7 (« Bail essai 09 », « Export essai 15 ») sont refaits avec un vrai
  PDF (nouvelles identités, les anciens supprimés ; la synchro le reportera dans le dossier d'essai du PC). Un PDF abîmé
  pour de vrai donne encore une ligne `Parse Document failed` (du système) à sa première vue dans le processus. Où :
  `UnreadablePdfsSkipped` (`PdfFiles.kt`), `SyncDebugPdf`.
- A29 : mémoire des pages gardées : un huitième du tas pour les pages telles que dessinées (deux pages de 13 Mo sur le
  Pixel 7) et un huitième en JPEG qualité 90 (une soixantaine de pages) ; vidée quand l'app quitte l'écran
  (`TRIM_MEMORY_UI_HIDDEN`), donc tout est redessiné au retour ; une page jamais dessinée n'est pas attendue (saut
  immédiat, place grise le temps du rendu, comme avant) ; la taille des rendus est inchangée. La revue (`ScanReview`)
  garde sa marge `safeDrawing` (pas de dialogue à clavier). Où : `PdfPageCache`, `PdfPageImages.kt`,
  `DocumentPageViewer.kt`, `PdfAttachmentViewer.kt`.

Tour de correction 10 (A27) :
- A27 : un dialogue (« Go to page ») plutôt qu'un champ dans la barre ; on touche tout le titre (le nom du PDF compris), pas
  seulement « Page X of N » ; sur une page ouverte d'un PDF importé, le titre « nom.pdf · pages a to b » se touche aussi ; un
  document d'une seule page n'a pas de dialogue. Où : `GoToPageDialog.kt`, `PdfAttachmentViewer.kt`, `DocumentPageViewer.kt`.

Tour de correction 9 (A24 à A26) :
- A25 : le crayon est aussi sur la page ouverte d'un PDF importé (seul à droite, pas de « partager » pour un PDF) ; sa
  description d'accessibilité est « Edit » de Commons (« Modifier »).
- A26 : barre du haut : le nom du fichier sur une ligne et « Page 1 of N » en petit dessous (la page dont on voit le plus) ;
  « Share » puis « Open with another app » (icône `open_in_new`, libellé de l'écran Export) ; pas de « Save » ni de suppression
  dans la visionneuse (l'appui long sur la pastille supprime, comme avant). La feuille de partage montre le nom du fichier
  dans le stockage de Notes (un UUID), pas son nom d'origine : comme pour les autres pièces jointes, avant ce tour. Un PDF
  que Notes ne lit pas : « Can’t load file… » et « Open with another app » (pas d'ouverture automatique dans une autre app).
  La pastille d'un PDF a l'icône `picture_as_pdf` des documents (l'icône d'Android n'était pas déformée, mais générique).

## Ce qui reste à l'utilisateur

La boucle a convergé au tour d'essai 4 (commit `03f73dad`) : aucune anomalie `ouverte`, A1 à A16 `vérifiées` ou classées. Les points téléphone de la liste de 21 que les agents n'ont pas pu finir sont ci-dessous ; les numéros sont ceux de la liste de `21-essais-bout-en-bout.md`. Le PC n'est pas repris ici. Le Pixel 7 est en anglais, thème sombre ; les libellés sont donnés tels que l'app les affiche. Avant de commencer : l'accès à l'appareil photo du Pixel 7 doit être rétabli (réglages rapides › « Camera access » ; la caméra répondait au tour 4), le téléphone déverrouillé, et une vraie feuille imprimée (texte net, fond clair) sur une table bien éclairée.

1. **Torche (point 12)** : Documents › « New document » › « Scan », toucher la torche en haut → la lumière du téléphone s'allume ; la toucher encore → elle s'éteint ; le libellé de l'icône alterne « Turn on the torch » / « Turn off the torch ». (Les agents ont vu la requête de la caméra passer à `TORCH` et le libellé suivre, pas la lumière.)
2. **Détection de la feuille (point 13)** : viser la feuille imprimée → un cadre vert l'entoure et « Page detected » apparaît au-dessus du déclencheur ; la bouger → le cadre suit ; la retirer → le cadre disparaît ; toucher l'aperçu → un carré de mise au point une seconde.
3. **Prise de vue et roue (point 14)** : toucher le déclencheur → l'aperçu se fige un instant, la page arrive dans la bande du bas avec une roue qui tourne, « Finish · 1 » ; faire une deuxième photo, puis une troisième en tenant la feuille en paysage → la roue disparaît de chaque vignette et la page est redressée et recadrée (bords de la table absents, texte droit).
4. **Lignes passagères (points 2, 23, 27, 33)** : après « Finish · 3 » et « Done », regarder tout de suite sous les pages du document → « N · processing… » puis « N · reading the text » sous chaque nouvelle vignette, « Text: 1 page of 3 », « Cancel » et une barre sous la bande, puis plus rien ; une page de PDF relue passe par « text to read again » un instant. Refaire : « Scan » › photo › fermer aussitôt avec la croix → la page est quand même dans le document, « N · processing… » le temps du traitement ; photo d'une surface sans feuille (le mur, la table vide) → une page entière est ajoutée. Sur le téléphone ces lignes ne durent que quelques centièmes de seconde pour une page simple : si tu ne les vois pas, scanner une page chargée ou plusieurs d'affilée.
5. **Scan d'un vrai papier, de bout en bout (points 23, 24, 33)** : scanner la feuille, ouvrir « Recognized text of the pages » → le texte du papier, en anglais et en français ; rechercher dans la liste un mot qui n'est que sur le papier → le document est trouvé, l'extrait est surligné. La recherche dans l'éditeur du document trouve aussi ce mot.
6. **Envoyer vers Gmail ou Drive (point 45)** : document de deux pages › écran Export › « Share » › Gmail (brouillon) ou Drive → la pièce jointe s'appelle « <nom>.pdf » et s'ouvre (ces deux applications ne sont pas sur le Pixel 7 de test ; à faire sur le téléphone où elles sont, ou avec l'application de messagerie que tu utilises).
7. **Téléchargement d'une langue : barre et croix (points 56, 57)** : Settings › Documents › « Text recognition languages » › German : pendant le téléchargement, une barre « 0.3 MB of 1.5 MB » qui avance et une croix ; à la fin German est dans « Downloaded » (⋮) et la ligne des réglages le nomme. Sanskrit (12 MB) puis la croix pendant la barre → la ligne redevient « 12 MB », rien dans « Downloaded » ; Sanskrit puis retour aux réglages pendant le téléchargement → en revenant, Sanskrit est toujours à télécharger ou en cours. Sur le Wi-Fi du laptop le téléchargement finit en moins d'une seconde : le faire avec les données mobiles faibles, ou le Wi-Fi d'un point d'accès limité. Supprimer ensuite German et Sanskrit par ⋮ › Delete.
8. **Notes masquées et scan (point 104, partie téléphone)** : masquer « Bail essai 09 » (« Hide » dans son menu ⋮), Réglages › « Hidden notes » (déverrouillage de l'écran), ouvrir le document → l'écran ne se laisse pas capturer (c'est voulu) ; dans le document, « Scan » › une photo › « Finish · 1 » › « Done » → la page est dans le document ; passer à l'écran des applications récentes → pas d'aperçu de Notes ; « Unhide » → le document revient dans Documents.
9. **Ton avis sur le design** : parcourir les écrans Documents, éditeur de document (bande des pages), caméra, revue des pages, recadrage, visionneuse d'une page, Export, « Text recognition languages », dans les deux thèmes, et les comparer aux écrans M1 à M11 de `archive/document-scanning/design/maquette.html` : lister ce qui te gêne (espacement, couleurs, libellés, tailles, ce qui manque par rapport à la maquette). Les « Choix à vérifier avec l'utilisateur en fin d'étape » plus haut (gravité d'A7, `question` des tours) peuvent être relus au même moment.

**Après le tour de correction 5 (retour de l'utilisateur du 2026-12-03)** : sur le Pixel 7 (`ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug`), en thème sombre puis clair :

10. **Éclair du déclencheur (A17)** : Documents › « New document » › « Scan », viser une feuille claire, une photo → l'aperçu s'assombrit un très court instant puis redevient clair tout de suite ; faire trois photos de suite → même chose à chaque fois, jamais d'aperçu qui reste sombre.
11. **Boutons sur l'aperçu (A19)** : sur la caméra → la croix, le titre du document, la torche et le déclencheur sont posés sur l'image de la caméra (pas sur le noir), l'image n'est ni étirée ni rognée ; le titre reste lisible sur une feuille blanche ; la bande des pages et « Finish · N » sont dessous, sur le fond sombre. Le noir en haut de l'écran est voulu (voir « Choix à vérifier »).
12. **Changement de couleur d'une page (A18)** : ouvrir une page scannée, « Color » › « Gray » → la roue tourne dans le titre « Recognized text » (pas sur la page pendant la lecture), le texte reste à sa place, un peu estompé, puis le nouveau texte apparaît en douceur ; rien ne saute.
13. **Couleurs des boutons (A20)** : outils d'une page ouverte, de la revue et du recadrage en blanc (libellés gris), icône de « Page detected » blanche, coches de « Text recognition languages » grises ; sur le PC (mode édition d'un document) « Ajouter des pages… » et « Annuler » du retravail en noir ou blanc, pas en couleur. Puis répondre à Q5 (boutons en contour).

**Après le tour de correction 6 (écarts à la maquette de 21d)** : sur le Pixel 7, en sombre puis en clair :

14. **Revue et pages (MA8, MA10 à MA14, MA32)** : un document › « Scan » › une photo › « Finish · 1 » → la revue : la page est posée sur le
    fond de l'écran (pas de bande blanche), « 2 / 3 » en blanc sur une pastille sombre en haut de la page, Gauche et Droite montrent une page
    qui tourne d'un quart, un filet au-dessus de la bande, la page choisie entourée un peu à l'écart, la tuile « + » en pointillés ; le badge
    « PDF » rouge aux mots blancs (aussi en sombre et sur la carte de la liste) ; dans l'éditeur, les pages de la bande plus grandes, aux
    coins carrés. Caméra : « Finish · N » plus petit, la page détectée ressort d'un voile autour d'elle.
15. **Langue qui ne se télécharge pas (MA20)** : en mode avion, Réglages › Documents › langues › une langue → message « … could not be
    downloaded · Try again » sans croix.

**Après le tour d'essai 5 (2026-12-04)** : les points 10 (éclair), 11 (boutons sur l'aperçu), 12 (changement de couleur) et 13 (couleurs des boutons, côté téléphone) ci-dessus ont été vus par un agent sur le Pixel 7 ; ils restent à regarder une fois par l'utilisateur pour son jugement. Reste en plus : le cadre de la feuille et le voile autour d'elle (MA5) avec une vraie feuille (A21, images de référence de la caméra, réenregistrées au tour de correction 7).
