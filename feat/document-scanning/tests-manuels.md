# Tests manuels : documents et scan

> Document de fin de la sous-étape 21 de [Documents et scan](document-scanning.md). Il rassemble **seulement ce qui reste à
> l'utilisateur** : ce qu'un agent n'a pas pu faire (vraie caméra, vrai papier, gestes réels, glisser-déposer, outils du bureau), le
> jugement du design et les questions à trancher.
>
> Sources : [21](document-scanning/21-essais-bout-en-bout.md) (liste finale), [21b](document-scanning/21b-essais-interface-android.md)
> (anomalies A…), [21c](document-scanning/21c-essais-app-pc.md) (anomalies P…), [21d](document-scanning/21d-conformite-maquette.md)
> ([écarts Android](document-scanning/21d-ecarts-android.md), [écarts PC](document-scanning/21d-ecarts-pc.md)),
> [20b](document-scanning/20b-credits-licences-apps.md). Entre parenthèses, après chaque point : son numéro dans la liste de 21 et
> l'anomalie ou l'écart qu'il revoit.

## Premier passage (2026-12-04)

Numéros de ce premier passage (la liste ci-dessous est renumérotée).

- **Validés, retirés de la liste** : téléphone 1 à 13 (torche, disposition de la caméra, détection, prise de vue, lignes passagères,
  vrai papier, fermeture aussitôt, gestes à deux doigts, couleur de la page, couleurs des boutons, document masqué, langues, envoi du
  PDF) ; PC 14 (sélecteur de fichiers), 17 (Okular), 18 (gros PDF : la page est grise un très court instant au défilement rapide, « pas
  gênant », gardé tel quel), 19 (barre du mode édition, hors métadonnées), 21 (fenêtre étroite et thème sombre, hors barre d'onglets).
- **Retours, en correction** (puis à refaire ci-dessous) : **A22** erreurs du journal à la fermeture de la caméra (point 4) ; **A23** page
  ouverte : outils cachés, bouton « Edit » qui ouvre la revue sur cette page (demande) ; **P6** glisser-déposer depuis Dolphin refusé
  (points 15, 16, 20 non faits) ; **P7** barre d'onglets du PC sans défilement (point 21) ; **P8** métadonnées (auteur « ImageMagick ») dans
  les PDF et les images exportés (point 19).
- Point 2 : la bande noire en haut de la caméra est gardée (pas de demande d'aperçu plein écran).

## Deuxième passage (2026-12-05)

Numéros du deuxième passage (avant cette renumérotation).

- **Validés, retirés** : 5 (un seul message pour un import mêlé), 6 (aucune métadonnée dans les exports, PC et téléphone) ; 3, 4 et 7
  marchent (glisser-déposer accepté, copie, défilement des onglets) et restent pour les retours ci-dessous.
- **Retours, en correction** : **A24** lignes `ConsumerBase` aussi à l'ouverture de la caméra (point 1) ; **A25** bouton « Edit » dans
  la barre du haut, à gauche de « partager » (point 2) ; **P9** « Delete » sur une page de PDF importé supprime tout le PDF et laisse
  un document vide → ne supprimer que la page, PC et Android (point 3) ; **P10** et **A26** visionneuse de Notes pour un PDF joint à
  une note, PC et Android, et icône du PDF déformée (point 4) ; **P11** couleur de la note, plus foncée, dans les onglets inactifs
  (point 7).

Ordre : à faire d'une traite, dans l'ordre. Le Pixel 7 et l'app PC sont en anglais : les libellés sont ceux que l'app affiche. Pour
chaque point : l'action, puis « → » le résultat attendu. **Les points 1 à 5 revoient les corrections du deuxième passage** (A24 à A26 de 21b, P9 à P11 de 21c) : leur texte est réécrit par les agents qui corrigent.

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

4. Facultatif, pendant la partie téléphone, dans un autre terminal : le journal des erreurs de Notes → aucune ligne, sauf les
   trois lignes `ConsumerBase … abandonLocked: ConsumerBase is abandoned!` à chaque fermeture de la caméra, rien à son
   ouverture (Android 17, voir le point 1). À relancer si Notes a été réinstallée ou arrêtée (le journal suit le numéro du processus).

   ```bash
   adb -s $PIXEL7_SERIAL logcat -T 1 --pid=$(adb -s $PIXEL7_SERIAL shell pidof com.klaver.notes) '*:E'
   ```

La commande pour tout effacer est à la fin (« Après les tests »).

## Téléphone (Pixel 7)

1. **Journal à l'ouverture et à la fermeture de la caméra** (A24, A22 ; 21 : 14) : avec le journal des erreurs de la commande 4
   ouvert, « Essai manuel » › « Add pages » › « Scan », deux photos, « Finish · 2 », « Done » ; puis encore deux fois : « Scan »,
   une photo, fermer avec la croix en haut à gauche ; « Scan », une photo, Retour →
   - à l'**ouverture** de la caméra : **aucune ligne** (avant, trois lignes `ConsumerBase` à chaque ouverture sauf la première :
     la caméra était liée deux fois, A24) ;
   - à chaque **fermeture** : seulement ces trois lignes, qui viennent d'Android 17 et pas de Notes (un `ImageReader` fermé est
     abandonné deux fois par libgui) ; les deux `640x480` peuvent arriver un instant après la troisième :

   ```
   E ConsumerBase: [ImageReader-4080x3072f21m4-…] abandonLocked: ConsumerBase is abandoned!
   E ConsumerBase: [ImageReader-640x480f1m4-…] abandonLocked: ConsumerBase is abandoned!
   E ConsumerBase: [ImageReader-640x480f23m4-…] abandonLocked: ConsumerBase is abandoned!
   ```

   Aucune ligne `BufferQueueProducer … dequeueBuffer: BufferQueue has been abandoned` (A22). L'aperçu reste comme avant : net, en
   4:3, avec le cadre vert de la feuille, « Page detected », l'assombrissement bref à chaque photo et la torche, et il s'ouvre un
   peu plus vite.

2. **Bouton « Edit » de la page ouverte, dans la barre du haut** (A25, A23, demandes) : toucher la deuxième page scannée
   d'« Essai manuel » → en haut : la flèche de retour, « Page 2 of N », puis **un crayon** (« Edit ») **juste à gauche de l'icône
   de partage** ; dessous la page (zoom à deux doigts et glissement vers la page suivante toujours là), puis directement
   « Recognized text » et « Copy » : plus aucun bouton entre la page et son texte.
   - Le crayon → la revue des pages, titrée du nom du document : la page 2 en grand avec « 2 / N » sur une pastille sombre,
     Left / Right / Crop / Color / Delete, la bande de toutes les pages (la 2 entourée), « Scan again » et « Done ».
   - « Right », puis « Color » › « Gray », puis « Crop » › « Whole image » › « Apply » → la page change à chaque fois.
   - « Done » → retour sur « Page 2 of N », la page telle que modifiée ; son texte reconnu est relu (la roue dans le titre
     « Recognized text », puis le texte).
   - Glisser la page ouverte vers la page 3, le crayon → la revue sur la page 3 ; toucher la page 1 dans la bande, puis Retour
     (ou la croix) → retour sur « Page 1 of N ».
   - Sur la page 1 : le crayon › « Delete » › confirmer « Delete » › « Done » → l'éditeur du document (pas la page ouverte), la
     page n'y est plus, N – 1 pages.
   - Si le document a un PDF importé : toucher son bloc → en haut le nom du PDF et ses pages, le crayon seul à droite (pas de
     partage pour un PDF) ; le crayon → la revue sur le PDF.

## PC (app d'essai de la commande 3)

3. **Supprimer une page d'un PDF importé** (P9, demande ; 21 : 95) : documents › « Contrat d'assurance » (un PDF de 3 pages,
   puis une page scannée) › crayon « Edit pages » › dans la bande, la **page 2** du groupe « PDF » › la corbeille de la barre (ou
   Suppr) →
   - la question est « Delete this page? », comme pour une page scannée (plus « Delete the PDF and its 3 pages? ») ;
   - « Delete » → **seule la page 2 part** : la bande montre « PDF » avec 2 pages, puis la page scannée ; « 3 pages » sous le
     titre ; la page choisie est celle qui a pris sa place. En lecture (« Done »), les pages 1 et 3 du PDF d'avant (« Conditions
     generales… », puis la page sans texte), puis la page scannée.
   - Recherche « exclusions » (le texte de la page retirée) → plus rien ; « conditions » → le document.
   - ⋮ › « Export as PDF… » → un PDF de 3 pages (`pdfinfo` : `Pages: 3`).
   - Supprimer les deux pages qui restent du PDF → le groupe « PDF » disparaît, la page scannée reste.
   - Un document fait d'un PDF seul (glisser `essai13-texte.pdf` de `essai-notes-13/` sur la colonne Documents), supprimer
     toutes ses pages → l'état « No pages » avec « Import… », sans crayon, et il reste dans **Documents** (pas une note vide).

   Sur le téléphone, après la synchro (point 6) ou sur un document à lui : ouvrir un document qui a un PDF importé (sinon « Add
   pages » › « PDF file » › `essai13-scan.pdf` de `Download/essai-notes-13/`), toucher son bloc › le crayon → la revue sur le
   PDF : la pastille dit « 1 / N » ; faire défiler les pages du PDF vers le haut → la pastille suit la page la plus visible
   (« 2 / N »…) ; « Delete » → « Delete this page? » → **seule cette page part** (N – 1 pages, le nom du PDF garde ses pages
   « 1 to … » moins une) ; sur la dernière page du PDF, « Delete » retire le PDF. Si le PC est appairé : le même document y a
   aussitôt le PDF d'une page de moins.

4. **PDF joint à une note** (P10, A26, demandes) : écran Notes › « Bivouac : matériel » (jeu d'exemple) → sous le titre, la
   pastille « reservation.pdf » a **l'icône des documents** (une feuille, à ses proportions, plus l'icône étirée) ; « materiel.txt »
   garde la sienne.
   - Clic sur « reservation.pdf » → **la visionneuse de Notes**, sur la note (plus Okular) : la flèche de retour, « reservation.pdf »,
     « Page 1 of 1 », puis deux icônes : « Open with the default app » et « Save as… » ; dessous la page (« Reservation de test »),
     le zoom « − 100 % + » en bas à droite (un clic sur la valeur la remet à la largeur).
   - « Open with the default app » → Okular (comme avant) ; « Save as… » → le dialogue d'enregistrement ; Échap (ou la flèche) →
     retour à la note.
   - Clic droit sur la pastille → « Open », « Open with the default app », « Save as… », « Delete ».
   - Un PDF de plusieurs pages : glisser `rapport-60-pages-scanne.pdf` sur la note, clic sur sa pastille → « Page 1 of 60 », qui
     suit la page la plus visible quand on fait défiler ; molette et zoom fluides.
   - « materiel.txt » → toujours l'éditeur de texte du bureau.

   Sur le téléphone : écran Notes › « New note », le bouton ⊕ en bas à gauche (« Adding files ») › « Attach file » ›
   `Download/essai-notes-13/essai13-texte.pdf` → la pastille « essai13-texte.pdf » sous le titre, avec l'icône PDF des documents ;
   la toucher → **la visionneuse de Notes** (plus l'app de PDF) : la flèche de retour, « essai13-texte.pdf » avec « Page 1 of 2 »
   dessous, puis « Share » et « Open with another app » ; dessous les deux pages (« Contrat essai treize… », « Deuxieme page
   Ornithorynque »), zoom à deux doigts sur chacune ; faire défiler → « Page 2 of 2 ». « Open with another app » → l'app de PDF
   (comme avant) ; « Share » → la feuille de partage du système ; Retour → la note. Un fichier qui n'est pas un PDF s'ouvre
   toujours dans une autre app. Supprimer la note ensuite.

5. **Couleur de la note dans les onglets** (P11, demande) : ouvrir « Réunion d'équipe » (bleu), « Courses de la semaine » (vert),
   « Lectures » (sans couleur), dans cet ordre → l'onglet affiché a la couleur de sa note, comme avant ; les onglets **inactifs**
   d'une note de couleur gardent cette couleur, **plus foncée** (vert un peu plus sombre pour « Courses de la semaine », bleu pour
   « Réunion d'équipe ») ; « Lectures » inactif reste gris. Le titre des onglets reste lisible. Au survol, un onglet inactif de
   couleur s'éclaircit à moitié vers la couleur de sa note. Refaire en thème sombre (Settings › Appearance › Theme › Dark) → la
   couleur sombre de la note, plus foncée encore, titre clair lisible.

## Les deux appareils

6. **Appairage** (mise en place ; 21 : 97) : PC, Settings › Synchronisation › Devices (garder l'écran ouvert) ; téléphone, ⋮ ›
   Settings › Synchronisation › Devices › le PC sous « Nearby devices » (« Tap to pair ») ; mêmes codes des deux côtés → « Pair »
   sur le téléphone puis sur le PC → les deux écrans « Devices » disent appairé, à jour, au bout de quelques secondes.
7. **Documents du téléphone dans la colonne du PC** (21 : 63, partie non vue) : Documents du PC → « Essai manuel » et les autres
   documents du téléphone, avec la page 1, le nombre de pages, « PDF » quand il y en a un ; bascule en liste → une ligne par
   document. Ouvrir « Essai manuel » → ses pages ; son texte reconnu dans le panneau ; la recherche du PC trouve le mot rare.
8. **Page ajoutée par le téléphone, onglet du PC ouvert** (21 : 99, partie non vue) : laisser « Essai manuel » ouvert sur le PC ;
    sur le téléphone, « Add pages » › « Scan », une photo, « Finish · 1 », « Done » → la page apparaît dans l'onglet du PC sans le
    fermer, en quelques secondes.
9. **Notes masquées des deux côtés** (21 : 104, parties non vues) : sur le téléphone, masquer « Essai manuel » (⋮ › « Hide ») ; sur
    le PC, menu de gauche › « Hidden notes », mot de passe de la session › onglet Documents → « Essai manuel » y est, et nulle part
    ailleurs (Documents, recherche). Ouvrir « Carnet de santé de Moka », puis réduire la fenêtre → au retour, les notes masquées
    sont reverrouillées et son onglet est fermé. Dans les notes masquées du PC › Documents, « Import… » › `page-paysage.jpg` →
    un document masqué ; sur le téléphone il est dans Settings › « Hidden notes » › Documents. Démasquer les deux (⋮ › « Unhide »
    de chaque côté) → listés de nouveau des deux côtés.
10. **Réglages du PC importés sur le téléphone** (21 : 105, partie non vue) : PC, Settings › Documents › « Default export quality »
    › High ; Settings › « Export settings » → un fichier `.json` ; le pousser sur le téléphone :

    ```bash
    ! adb -s $PIXEL7_SERIAL push <fichier exporté>.json /sdcard/Download/
    ```

    Téléphone, Settings › « Import settings… » › ce fichier → Settings › Documents › « Default export quality » dit « High ».
    Remettre « Balanced » des deux côtés.

11. **Mesure du document de 20 pages en Wi-Fi** (06 et 21 : à refaire sur un réseau sain) : fermer d'abord l'app PC d'essai (et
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

12. **Écrans du téléphone contre la maquette** : ouvrir la maquette (`! xdg-open
~/projects/android-apps/Notes/feat/document-scanning/design/maquette.html`) et comparer, en sombre puis en clair, les
    écrans M1 à M11 : M1 onglet Documents et feuille « New document », M2 caméra, M3 recadrage avec loupe, M4 revue des pages, M5
    éditeur (bande des pages, page ouverte, feuille « Add pages »), M6 Export (menu « Quality » ouvert compris), M7 « Text
    recognition languages », M8 Settings › Documents et le dialogue « Default export quality », M9 document vide et PDF importé, M10
    lignes sous les pages et lecture du texte, M11 caméra refusée, langue en échec, notes masquées. Noter ce qui gêne (espacement,
    couleurs, libellés, tailles, ce qui manque).
13. **Écrans du PC contre la maquette** : P1 menu et colonne Documents (grille et liste), P2 visionneuse en lecture et en édition,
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
- **Q7 · Cadenas des notes masquées du téléphone** (MA22) : la maquette met un cadenas (verrouiller) dans la barre du haut ; vu au
  premier passage (point 11, validé sans dire s'il y a un cadenas). S'il manque : A : l'ajouter ; B : s'en passer. Pas de recommandation.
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

1. Fermer l'app PC d'essai, puis vérifier que le PDF ouvert dans Okular au premier passage (et au point 6) est effacé → rien ne s'affiche (ou « No such file ») :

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

- **Les numéros qui diffèrent**, avec ce qui a été vu (« 4 : le badge est décalé de 2 cm vers la droite »). Un point qui va
  n'a pas besoin d'être cité ; un point passé, le dire (« 9 : pas fait »).
- **Les deux mesures** du point 11 (ou « réseau pas sain » avec la perte du `ping`).
- **Ce qui gêne dans le design** (points 12 et 13), écran par écran.
- **Les réponses aux questions**, par leur numéro et la lettre choisie : « Q1 : A, Q2 : A, Q9 : B… », ou une phrase quand aucune
  lettre ne convient.
