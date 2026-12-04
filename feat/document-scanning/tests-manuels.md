# Tests manuels : documents et scan

> Document de fin de la sous-étape 21 de [Documents et scan](document-scanning.md) (demande de l'utilisateur du 2026-11-28). Il
> rassemble **seulement ce qui reste à l'utilisateur** : ce qu'un agent n'a pas pu faire ou n'a pas le droit de faire (vraie
> caméra, vrai papier, gestes réels, outils du bureau), ce qu'une sous-étape demande de « voir une fois », le jugement du design et
> les questions à trancher. Tout le reste de la liste finale de 21 est vérifié par les agents (21, 21b, 21c, 21d).
>
> Sources : [21](document-scanning/21-essais-bout-en-bout.md) (liste finale, points 1 à 108),
> [21b](document-scanning/21b-essais-interface-android.md) (« Ce qui reste à l'utilisateur »),
> [21c](document-scanning/21c-essais-app-pc.md) (points `[u]` et `[~]`), [21d](document-scanning/21d-conformite-maquette.md)
> ([écarts Android](document-scanning/21d-ecarts-android.md), [écarts PC](document-scanning/21d-ecarts-pc.md)),
> [20b](document-scanning/20b-credits-licences-apps.md). Entre parenthèses, après chaque point : son numéro dans la liste de 21 et
> l'anomalie ou l'écart qu'il revoit.

Ordre : à faire d'une traite, dans l'ordre (environ 1 h 30). Le Pixel 7 et l'app PC sont en anglais : les libellés sont ceux que
l'app affiche. Pour chaque point : l'action, puis « → » le résultat attendu.

## Avant de commencer

- **Pixel 7** : déverrouillé, branché au PC, sur le Wi-Fi du laptop ; accès à l'appareil photo permis (réglages rapides ›
  « Camera access » allumé ; il l'était au troisième passage de 21). Thème sombre au départ.
- **Une vraie feuille imprimée** (texte net, fond clair), sur une table bien éclairée, avec au moins **un mot rare** qui n'est que
  sur elle (par exemple « Ornithorynque » écrit à la main en gros), et si possible quelques lignes en anglais et en français.
- **App Notes installée sur le PC : fermée** pendant toute la liste (icône de la barre système › « Quit ») : l'app d'essai écoute
  sur le même port (47231).

Commandes, à copier dans l'ordre (dans Claude Code avec `!`, ou dans un terminal sans le `!`) :

1. Installer la dernière version sur le Pixel 7 (jamais sur le Pixel 9a : la série est donnée) :

   ```bash
   ! export JAVA_HOME=~/android-studio/jbr && cd ~/projects/android-apps/Notes && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug
   ```

2. Copier les fichiers d'essai du Pixel 7 sur le PC (ceux de 21 dans `/tmp` ont été effacés), et fabriquer un fichier texte et un
   PDF abîmé :

   ```bash
   ! D=/tmp/notes-essai-manuel-fichiers && mkdir -p $D && adb -s $PIXEL7_SERIAL pull /sdcard/Download/essai-notes-13 $D/ && adb -s $PIXEL7_SERIAL pull /sdcard/Download/essai-notes-21 $D/ && printf 'Un fichier texte\n' > $D/notes.txt && head -c 3000 $D/essai-notes-13/essai13-scan.pdf > $D/abime.pdf && cp $D/essai-notes-21/page-paysage.jpg $D/ && ls -R $D
   ```

   → `essai-notes-13/` (`essai13-quittance.jpg`, `essai13-scan.pdf`, `essai13-texte.pdf`), `essai-notes-21/` (`page-paysage.jpg`,
   `rapport-60-pages-scanne.pdf`, `seite-deutsch.jpg`, `Document.pdf`), et à la racine `notes.txt`, `abime.pdf`, `page-paysage.jpg`.

3. Lancer l'app PC d'essai sur un dossier neuf, avec le jeu d'exemple (« Bail de l'appartement », « Contrat d'assurance »,
   « Carnet de santé de Moka » masqué), dans un terminal à part (la commande rend la main quand on ferme la fenêtre) :

   ```bash
   ! export JAVA_HOME=~/android-studio/jbr && cd ~/projects/android-apps/Notes && ./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-manuel --trial --sample-data"
   ```

4. Facultatif, pendant la partie téléphone, dans un autre terminal : le journal des erreurs de Notes → aucune ligne.

   ```bash
   adb -s $PIXEL7_SERIAL logcat -T 1 --pid=$(adb -s $PIXEL7_SERIAL shell pidof com.klaver.notes) '*:E'
   ```

La commande pour tout effacer est à la fin (« Après les tests »).

## Téléphone (Pixel 7)

1. **Torche** (21 : 12) : Documents › « New document » › « Scan » ; toucher la torche en haut → la lumière du téléphone s'allume,
   l'icône dit « Turn off the torch » ; la toucher encore → elle s'éteint, « Turn on the torch ».
2. **Disposition de la caméra, à voir une fois** (A19, MA9) : la croix, le titre du document, la torche et le déclencheur sont posés
   sur l'image de la caméra (pas sur le noir) ; l'image n'est ni étirée ni rognée (4:3) ; le titre reste lisible sur la feuille
   blanche (ombre) ; la bande des pages et « Finish · N » (bouton plutôt petit) sont dessous, sur le fond sombre. La bande noire en
   haut de l'écran est voulue (choix de 21b : le déclencheur reste sous le pouce) ; si tu préfères un aperçu qui remplit l'écran
   en rognant les côtés, dis-le dans ta réponse.
3. **Détection de la feuille** (21 : 13 ; MA5, A21) : viser la feuille → un cadre en couleur d'accent l'entoure, le reste de
   l'image est voilé autour d'elle, « Page detected » (icône blanche) au-dessus du déclencheur ; bouger la feuille → le cadre suit ;
   la retirer → le cadre disparaît. Toucher l'aperçu → un carré de mise au point une seconde.
4. **Prise de vue** (21 : 14 ; A17, à voir une fois) : déclencheur → l'aperçu se fige et s'assombrit un très court instant, puis
   redevient clair tout de suite ; la page arrive dans la bande avec une roue blanche, « Finish · 1 ». Une deuxième photo, puis
   une troisième en tenant la feuille en paysage → jamais d'aperçu qui reste sombre ; la roue quitte chaque vignette, et la page
   est redressée et recadrée (bords de la table absents, texte droit).
5. **Lignes passagères** (21 : 2, 23, 33) : « Finish · 3 » → la revue ; « Done » → l'éditeur ; regarder tout de suite sous la
   bande → « N · processing… » puis « N · reading the text » sous chaque nouvelle page, « Text: 1 page of 3 », « Cancel » et une
   barre, puis plus rien. Ces lignes ne durent qu'un instant sur une page simple : si tu ne les vois pas, scanner plusieurs pages
   chargées d'affilée.
6. **Le vrai papier, de bout en bout** (21 : 23, 24) : titrer le document « Essai manuel » ; déplier « Recognized text of the
   pages » → le texte du papier (anglais et français), le mot rare compris ; Retour, rechercher le mot rare dans la vue d'ensemble
   → « Essai manuel » est trouvé, l'extrait surligné ; l'ouvrir et chercher le mot par la recherche de l'éditeur → trouvé,
   surligné.
7. **Photo puis fermeture aussitôt** (21 : 27) : dans « Essai manuel », « Add pages » › « Scan », une photo, puis la croix tout de
   suite → la page est quand même dans le document, « N · processing… » le temps du traitement. Refaire avec une photo du mur ou
   de la table vide → une page entière est ajoutée (la photo). Supprimer ensuite ces deux pages (page › « Delete »).
8. **Gestes à deux doigts** (21 : 4, 6 ; A1) : toucher une page d'« Essai manuel » → « Page 1 of N » ; écarter deux doigts → la page
   grandit et ne passe pas sur le titre de la barre du haut ; resserrer → retour. Dans « Recognized text », appui long sur un mot →
   il se sélectionne. (Les agents n'ont pas pu pincer : `input` ne le sait pas.)
9. **Couleur d'une page ouverte, à voir une fois** (21 : 17, 25 ; A18) : sur la même page, « Color » › « Gray » → la roue tourne
   dans le titre « Recognized text » (pas sur la page), le texte reste à sa place un peu estompé, puis le nouveau texte arrive en
   douceur ; rien ne saute. Remettre « Auto ».
10. **Couleurs des boutons, à voir une fois** (A20, MA1) : outils de la page ouverte (Left, Right, Crop, Color, Delete), de la revue
    et du recadrage (Rotate, Detect, Whole image) en blanc en sombre (noir en clair), libellés gris ; « Color » ouvert sur un fond
    d'accent pâle ; Settings › Documents › « Text recognition languages » : coches, ⋮ et icônes de téléchargement grises. Les
    boutons secondaires pleins gris (« Scan again », « Cancel » du recadrage, « Save » de l'export) : voir la question Q1. Refaire
    un coup d'œil en thème clair.
11. **Document masqué et scan** (21 : 104, partie téléphone ; MA22) : « Essai manuel » › ⋮ › « Hide » → il n'est plus dans
    Documents ni dans la recherche. Settings › « Hidden notes » (déverrouillage de l'écran) › Documents → il y est ; noter si la
    barre du haut a un cadenas (question Q7). L'ouvrir, « Add pages » › « Scan », une photo, « Finish · 1 », « Done » → la page est
    dans le document ; écran des applications récentes → pas d'aperçu de Notes. ⋮ › « Unhide » → il revient dans Documents.
12. **Téléchargement d'une langue : barre et croix** (21 : 56, 57) — facultatif, seulement sur un réseau lent (données mobiles
    faibles, point d'accès limité ; sur le Wi-Fi du laptop tout finit en moins d'une seconde) : Settings › Documents › « Text
    recognition languages » › German → une barre « 0.3 MB of 1.5 MB » qui avance et une croix ; à la fin German est dans
    « Downloaded » (⋮). Sanskrit (12 MB) puis la croix pendant la barre → la ligne redevient « 12 MB », rien dans « Downloaded ».
    Sanskrit puis retour aux réglages pendant le téléchargement → en revenant, Sanskrit est encore à télécharger ou en cours.
    Supprimer German (⋮ › « Delete ») ; remettre le Wi-Fi du laptop.
13. **Envoi du PDF à une autre app** (21 : 45) : « Essai manuel » › icône « partager » en haut › écran Export › « Share » › une app
    de messagerie ou de stockage du Pixel 7 (Gmail et Drive n'y sont pas ; s'il n'y en a aucune, passer ce point) → la pièce
    jointe s'appelle « Essai manuel.pdf » et s'ouvre.

## PC (app d'essai de la commande 3)

14. **Le vrai sélecteur de fichiers** (21 : 65) : Documents › « Import… » → le sélecteur du bureau, filtré sur les images et les
    PDF ; dans `/tmp/notes-essai-manuel-fichiers/essai-notes-13/`, choisir `essai13-quittance.jpg` et `essai13-texte.pdf` → un
    nouveau document, titré « essai13-quittance » (sans extension), s'ouvre en lecture : la photo à l'endroit, puis les deux pages
    du PDF dessinées ; sa carte : la photo, « 3 » pages, « PDF ».
15. **Glisser depuis Dolphin** (21 : 68) : le document du point 14 ouvert, glisser depuis Dolphin les trois fichiers de
    `/tmp/notes-essai-manuel-fichiers/essai-notes-21/` (`page-paysage.jpg`, `seite-deutsch.jpg`, `rapport-60-pages-scanne.pdf`)
    au-dessus de la fenêtre → deux zones en pointillés, « New document » sur la colonne et « Add to “essai13-quittance” » sur
    l'onglet, celle sous le pointeur en couleur ; si un badge « 3 files » suit le pointeur, il est **collé au pointeur**, sans
    décalage, à l'échelle 1,15 de l'écran (sans badge : le bureau ne donne pas la liste avant le dépôt, c'est prévu). Sortir de la
    fenêtre sans lâcher → les zones disparaissent. Revenir et lâcher sur l'onglet → « 62 pages added to “essai13-quittance” » (le PDF
    compte ses 60 pages), les pages apparaissent à la fin. Refaire en lâchant sur la colonne → un nouveau document s'ouvre.
16. **Fichier déposé sur une note** (21 : 69) : écran Notes, ouvrir une note du jeu d'exemple, y glisser `page-paysage.jpg` depuis
    Dolphin → pas de zone « New document » ; le fichier s'ajoute en pièce jointe de la note, comme avant (« Drop to attach to the
    note »).
17. **Okular** (21 : 78) : ouvrir « Bail de l'appartement », icône « Open with the default app » (ou Ctrl+Shift+O) → Okular ouvre
    « Bail de l'appartement.pdf » ; Ctrl+F « garantie » → trouvé. Fermer Okular. (L'effacement du fichier à l'arrêt de l'app se
    vérifie à la fin, « Après les tests ».)
18. **Défilement d'un gros PDF** (21 : 85) : ouvrir le document créé par le dépôt sur la colonne au point 15 (avec le PDF de 60
    pages), défiler vite avec la molette jusqu'en bas → les pages arrivent sans bloquer la fenêtre ; noter l'impression de vitesse.
19. **Barre du mode édition à la taille par défaut, à voir une fois** (P1, MP1) : fenêtre à sa taille de départ, « Edit pages » sur
    « Bail de l'appartement » → la barre finit par « Add pages… », « Done », puis ⋮, tous entiers ; ⋮ → « Export as PDF… », « Save
    the pages as JPEG… ». « Done ».
20. **Un seul message pour un import mêlé, à voir une fois** (21 : 67 ; P2) : glisser depuis Dolphin `notes.txt`, `abime.pdf` et
    `page-paysage.jpg` (racine de `/tmp/notes-essai-manuel-fichiers/`) sur la colonne Documents → un seul message qui dit les deux
    parties, séparées par « · » : « 1 file could not be imported » et « 1 file left out: a document takes images and PDFs » ; le
    nouveau document n'a que l'image.
21. **Fenêtre étroite réelle** (21 : 84) : rétrécir la fenêtre sous 900 px de large, un document ouvert → menu en icônes, l'onglet à
    la place de la colonne, panneau de droite plus étroit ; « Edit pages » → « Add pages… » (éventuellement coupé), « Done » et ⋮
    visibles. Passer l'app en thème sombre (Settings › Appearance) → visionneuse, bande, panneau et dialogue « Export as PDF… »
    (Ctrl+E) lisibles. Remettre la taille et le thème.

## Les deux appareils

22. **Appairage** (mise en place ; 21 : 97) : PC, Settings › Synchronisation › Devices (garder l'écran ouvert) ; téléphone, ⋮ ›
    Settings › Synchronisation › Devices › le PC sous « Nearby devices » (« Tap to pair ») ; mêmes codes des deux côtés → « Pair »
    sur le téléphone puis sur le PC → les deux écrans « Devices » disent appairé, à jour, au bout de quelques secondes.
23. **Documents du téléphone dans la colonne du PC** (21 : 63, partie non vue) : Documents du PC → « Essai manuel » et les autres
    documents du téléphone, avec la page 1, le nombre de pages, « PDF » quand il y en a un ; bascule en liste → une ligne par
    document. Ouvrir « Essai manuel » → ses pages ; son texte reconnu dans le panneau ; la recherche du PC trouve le mot rare.
24. **Page ajoutée par le téléphone, onglet du PC ouvert** (21 : 99, partie non vue) : laisser « Essai manuel » ouvert sur le PC ;
    sur le téléphone, « Add pages » › « Scan », une photo, « Finish · 1 », « Done » → la page apparaît dans l'onglet du PC sans le
    fermer, en quelques secondes.
25. **Notes masquées des deux côtés** (21 : 104, parties non vues) : sur le téléphone, masquer « Essai manuel » (⋮ › « Hide ») ; sur
    le PC, menu de gauche › « Hidden notes », mot de passe de la session › onglet Documents → « Essai manuel » y est, et nulle part
    ailleurs (Documents, recherche). Ouvrir « Carnet de santé de Moka », puis réduire la fenêtre → au retour, les notes masquées
    sont reverrouillées et son onglet est fermé. Dans les notes masquées du PC › Documents, « Import… » › `page-paysage.jpg` →
    un document masqué ; sur le téléphone il est dans Settings › « Hidden notes » › Documents. Démasquer les deux (⋮ › « Unhide »
    de chaque côté) → listés de nouveau des deux côtés.
26. **Réglages du PC importés sur le téléphone** (21 : 105, partie non vue) : PC, Settings › Documents › « Default export quality »
    › High ; Settings › « Export settings » → un fichier `.json` ; le pousser sur le téléphone :

    ```bash
    ! adb -s $PIXEL7_SERIAL push <fichier exporté>.json /sdcard/Download/
    ```

    Téléphone, Settings › « Import settings… » › ce fichier → Settings › Documents › « Default export quality » dit « High ».
    Remettre « Balanced » des deux côtés.
27. **Mesure du document de 20 pages en Wi-Fi** (06 et 21 : à refaire sur un réseau sain) : fermer d'abord l'app PC d'essai (et
    garder celle du PC installée fermée). Contrôle du réseau → moins de 5 % de paquets perdus (sinon, ne pas lancer la mesure et le
    dire) :

    ```bash
    ! ping -c 20 $(adb -s $PIXEL7_SERIAL shell ip -4 -o addr show wlan0 | awk '{print $4}' | cut -d/ -f1)
    ```

    Puis la mesure (environ 5 min ; le script appaire un PC d'essai à lui, puis l'oublie et range) :

    ```bash
    ! cd ~/projects/android-apps/Notes && export JAVA_HOME=~/android-studio/jbr && scripts/sync-e2e.sh --build appairage document-20-pages
    ```

    → toutes les lignes `ok`, et deux lignes `MESURE téléphone → PC : … s` et `MESURE PC → téléphone : … s` à recopier dans ta
    réponse. Repère : par le câble, 12 s et 9 s de synchro (38 s et 9 s avec la création).

## Design

28. **Écrans du téléphone contre la maquette** : ouvrir la maquette (`! xdg-open
    ~/projects/android-apps/Notes/feat/document-scanning/design/maquette.html`) et comparer, en sombre puis en clair, les
    écrans M1 à M11 : M1 onglet Documents et feuille « New document », M2 caméra, M3 recadrage avec loupe, M4 revue des pages, M5
    éditeur (bande des pages, page ouverte, feuille « Add pages »), M6 Export (menu « Quality » ouvert compris), M7 « Text
    recognition languages », M8 Settings › Documents et le dialogue « Default export quality », M9 document vide et PDF importé, M10
    lignes sous les pages et lecture du texte, M11 caméra refusée, langue en échec, notes masquées. Noter ce qui gêne (espacement,
    couleurs, libellés, tailles, ce qui manque).
29. **Écrans du PC contre la maquette** : P1 menu et colonne Documents (grille et liste), P2 visionneuse en lecture et en édition,
    P3 « Rework page » (Edit pages › une page scannée › Entrée), P4 import et dépôt, P5 dialogue « Export as PDF » et Settings ›
    Documents, P6 fenêtre étroite, P7 états (document vide, PDF importé, notes masquées, appareils). Noter ce qui gêne.

Ne sont pas des écarts (décisions déjà prises, inutile de les signaler) : l'accent suit celui du thème (la maquette est en menthe) ;
pas de menu ⋮ dans la revue ni la page ouverte ; segments de couleur sans aperçu ; un PDF importé tient une seule place dans la
bande ; libellé « Search your documents » ; poids par page 200 / 400 / 800 kB ; recadrage toujours sombre ; zoom du PC ajusté à la
largeur ; « Ask for the quality at each export » activé par défaut (détail : « Conforme à une décision » de
[21d-ecarts-android.md](document-scanning/21d-ecarts-android.md) et [21d-ecarts-pc.md](document-scanning/21d-ecarts-pc.md)).

## Questions à trancher

Écarts à la maquette ou choix laissés ouverts. « Recommandation » : celle de l'agent qui a posé la question, quand il en a écrit une.

- **Q1 · Boutons secondaires en contour** (Q5 de 21b, MA2 ; PC : « Detect », « Whole image », « Left », « Right » du retravail) :
  la maquette les dessine en contour (fond transparent, bord gris) ; Ardoise n'a pas de bouton en contour, l'app met le bouton
  `Secondary` (plein gris). A : garder `Secondary` ; B : ajouter une variante « en contour » à Ardoise (Commons et PC, pour toutes
  les apps). Pas de recommandation écrite (le texte a déjà la couleur de la maquette, seul le fond diffère).
- **Q2 · Icône de la torche** (MA6) : A : contour, comme toutes les autres icônes (aujourd'hui) ; B : pleine, comme la maquette.
  Recommandation : A (la maquette a sans doute un défaut de dessin : c'est sa seule icône pleine).
- **Q3 · Éditeur d'un document** (MA15) : la maquette a un titre en gras, pas de puce « + Label », pas de bouton « Tт » (mise en forme)
  dans la barre du bas ; l'app reprend l'éditeur des notes. A : garder l'éditeur des notes ; B : suivre la maquette pour les
  documents ; C : pour les trois types. Pas de recommandation.
- **Q4 · Feuille « Add pages »** (MA16) : elle a la couleur de l'éditeur (se fond dans la page en sombre), la maquette la veut
  `raised` (blanche, ou gris levé en sombre) comme la feuille « New document ». A : garder la convention des feuilles de l'éditeur ;
  B : suivre la maquette. Pas de recommandation.
- **Q5 · Sélecteurs à segments** (MA17 : PDF | JPEG, Notes | Lists | Documents) : piste pleine grise (Ardoise) ou contour à
  séparateurs (maquette) ? A : garder Ardoise ; B : changer le composant (toutes les apps). Pas de recommandation.
- **Q6 · Écran des langues** (MA18) : groupes en cartes arrondies (comme l'écran « Devices ») ou lignes à plat (maquette) ?
  Recommandation : garder les cartes (parti pris d'Ardoise).
- **Q7 · Cadenas des notes masquées du téléphone** (MA22) : la maquette met un cadenas (verrouiller) dans la barre du haut ; à voir
  au point 11. S'il manque : A : l'ajouter ; B : s'en passer. Pas de recommandation.
- **Q8 · Pastille du nombre de pages sur Android** (MA23) : légère (32 %, comme le badge des images des notes, choix de 08) ou
  sombre (64 %, comme la maquette et comme le PC depuis MP4) ? Pas de recommandation (la décision de 08 a été prise par l'agent).
- **Q9 · Refus « mettez à jour » de la synchro** (MA21 et MP16, les deux apps) : la maquette (M11, P7) a un bandeau `warning` « Mettez à
  jour Notes sur … » avec « Rien n'est perdu… », et l'état « À mettre à jour » dans le menu du PC ; les apps n'ont qu'une ligne de
  texte (« Update Notes on the other device to synchronise », choix 6 de 06) et « To check » dans le menu. A : faire le bandeau et l'état sur les deux apps ; B : garder les messages actuels. Pas de
  recommandation.
- **Q10 · Document épinglé sur le PC** (MP18) : épingle pleine sur une pastille d'accent (maquette) ou icône « Unpin » sans pastille
  (éditeur des notes du PC, aujourd'hui) ? Pas de recommandation.
- **Q11 · Menu replié du PC avec un onglet ouvert** (MP19) : entrée Documents surlignée, sans étiquettes (maquette P6), ou menu replié
  actuel (bouton « colonne » avec son badge, étiquettes listées, commun aux notes) ? Pas de recommandation.
- **Q12 · Notes masquées du PC** (MP20) : documents mêlés aux notes sans onglets (maquette P7, comme la réponse Q6 du design) ou onglets
  Notes | Lists | Documents (aujourd'hui) ? Et faut-il le bouton « Lock » de l'en-tête de la maquette ? Pas de recommandation.
- **Q13 · Liste des documents du PC** (MP21) : pleine largeur (maquette) ou centrée à 640 dp comme l'écran Notes (aujourd'hui) ? Pas
  de recommandation.
- **Q14 · Séparateurs Ardoise de Commons à reporter sur le PC** (`:desktop:checkArdoiseSources` rouge depuis les commits de Commons
  `2be9c188d` et `c628f3c51`, « Ardoise separators », d'une autre session) : A : un agent de ce chantier reporte le changement sur
  les composants du PC puis lance `:desktop:updateArdoiseSources` (en y prenant aussi `ArdoiseButton.kt` et `ArdoiseFeedback.kt` de
  `d5c30fab8`, que le PC suit déjà) ; B : la session qui a fait ces commits s'en charge ; C : plus tard, la tâche reste rouge. Pas
  de recommandation.
- **Q15 · `backup-e2e.sh --reset-phone`** (Q2 de 21) : refusé aux agents (il fait `pm clear` sur le Pixel 7). A : tu le lances toi-même
  à la fin (commande dans « Après les tests ») ; B : on s'en passe (ces essais ont passé en 07, le code des sauvegardes n'a pas changé
  depuis). Recommandation : A, facultatif.
- **Q16 · Titre d'un import mêlé** (21c, vu au point 67) : le document prend le nom du premier fichier donné, même s'il est laissé de
  côté (« notes.txt »), comme sur Android. A : garder ; B : prendre le premier fichier importé. Pas de recommandation.
- **Q17 · Adresse du code source** (20b) : `Credits.SOURCE_URL` est vide, donc l'écran « Credits and licences » n'a pas de ligne
  « Source code ». À remplir avant de publier l'app : quelle adresse, et quand ?

Les « Choix à vérifier avec l'utilisateur en fin d'étape » des sous-étapes 04 à 21 seront présentés par la revue finale (22).

## Après les tests

1. Fermer l'app PC d'essai, puis vérifier que le PDF du point 17 est effacé → rien ne s'affiche (ou « No such file ») :

   ```bash
   ! ls -R $XDG_RUNTIME_DIR/com.klaver.notes/
   ```

2. Sur le téléphone : ⋮ › Settings › Synchronisation › Devices › le PC d'essai › « Forget » (s'il est encore là). Supprimer les
   documents d'essai si tu le souhaites (« Essai manuel », « essai13-quittance »…).
3. Effacer les dossiers d'essai :

   ```bash
   ! rm -rf /tmp/notes-essai-manuel /tmp/notes-essai-manuel-fichiers
   ```

4. Facultatif (Q15) : les essais de sauvegarde qui remettent Notes à neuf sur le Pixel 7 (il les remet ensuite dans l'état de
   départ, sans les appairages) :

   ```bash
   ! cd ~/projects/android-apps/Notes && scripts/backup-e2e.sh --reset-phone
   ```

5. Relancer l'app Notes installée sur le PC.

## Comment répondre

- **Les numéros qui diffèrent**, avec ce qui a été vu (« 15 : le badge est décalé de 2 cm vers la droite »). Un point qui va
  n'a pas besoin d'être cité ; un point passé, le dire (« 12 : pas fait »).
- **Les deux mesures** du point 27 (ou « réseau pas sain » avec la perte du `ping`).
- **Ce qui gêne dans le design** (points 28 et 29), écran par écran.
- **Les réponses aux questions**, par leur numéro et la lettre choisie : « Q1 : A, Q2 : A, Q9 : B… », ou une phrase quand aucune
  lettre ne convient.
