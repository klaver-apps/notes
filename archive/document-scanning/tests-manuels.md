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

## Déjà fait

Neuf passages (2026-12-04 au 09) : tout le reste est validé ; le détail des retours est dans les anomalies A22 à A34 de
[21b](document-scanning/21b-essais-interface-android.md) et P6 à P17 de [21c](document-scanning/21c-essais-app-pc.md). Les lignes
`ConsumerBase … abandoned!` à la fermeture de la caméra sont acceptées (A33 : écrites par `ImageReader.close()` d'Android 17 ; `adb logcat ConsumerBase:S …` pour les masquer). Mesure de 20 pages en Wi-Fi (2026-12-06, 7 sur 7 `ok`) : téléphone → PC 68,0 s création comprise (43 s de synchro), PC → téléphone 36,6 s.

Format : **titre**, action, « → » résultat attendu.

## Avant de commencer

1. Config Pixel 7 :

   ```bash
   D=/tmp/notes-essai-manuel-fichiers && mkdir -p $D && adb -s $PIXEL7_SERIAL pull /sdcard/Download/essai-notes-13 $D/ && adb -s $PIXEL7_SERIAL pull /sdcard/Download/essai-notes-21 $D/ && printf 'Un fichier texte\n' > $D/notes.txt && head -c 3000 $D/essai-notes-13/essai13-scan.pdf > $D/abime.pdf && cp $D/essai-notes-21/page-paysage.jpg $D/ && ls -R $D && \
   export JAVA_HOME=~/android-studio/jbr && cd ~/projects/android-apps/Notes && ANDROID_SERIAL=$PIXEL7_SERIAL ./gradlew installDebug && \
   clear && echo "Prêt" && adb -s $PIXEL7_SERIAL logcat -T 1 --pid=$(adb -s $PIXEL7_SERIAL shell pidof com.klaver.notes) '*:E'
   ```

2. Lancer l'app PC :

   ```bash
   export JAVA_HOME=~/android-studio/jbr && cd ~/projects/android-apps/Notes && ./gradlew :desktop:run --args="--data-dir /tmp/notes-essai-manuel --trial --sample-data"
   ```

## 21g

Points écrits par l'agent de 21g (2026-12-09). 21f : tout validé ; saut de l'en-tête « Notes » de l'accueil corrigé (`5f642540`) et
revérifié par l'utilisateur.

1. **Icônes du menu ⋮ (téléphone)** : accueil, ⋮ → chaque entrée (Modifier les labels, Archives, Corbeille, Notes masquées, Réglages) a son icône à gauche.

> OK

2. **Images d'une note (PC)** : ouvrir « Week-end à la mer », pointeur hors de l'image → trois points sous l'image (le premier en accent) et « 1 / 3 » dans le coin ; flèches au survol seulement.

> OK mais ajoute aussi possibilité de scroll avec la molette pour faire defiler les images; une fois sur la derniere image scroller ne reviens _pas_ au debut

3. **Images d'une note (téléphone)** : note à 2 images ou plus, glisser l'image → le point en accent et « 2 / 3 » suivent ; une seule image → ni points ni pastille.

> OK

4. **Molette sur les images (PC)** : « Week-end à la mer », molette (puis pavé tactile) vers le bas sur l'image → une image par cran ou par geste jusqu'à « 3 / 3 », puis la note défile ; vers le haut, retour à « 1 / 3 » sans boucle.

> OK ; dans la visionneuse une fois la photo ouverte on doit pouvoir utiliser la molette et fleches du clavier pour naviguer et le bouton save as doit utiliser le meme icone que sur mobile

5. **Visionneuse d'une image (PC)** : « Week-end à la mer », clic sur l'image, puis → / ← et molette (puis pavé tactile) → une image par touche, cran ou geste, sans boucle de « 3 / 3 » à « 1 / 3 » ; « Enregistrer sous… » a la disquette du téléphone.

> OK

## Questions tranchées

Q1 à Q17 et les choix des sous-étapes : décidés par l'utilisateur les 2026-12-06 et 08 (réponses dans
[21e](document-scanning/21e-corrections-choix.md) et [21f](document-scanning/21f-corrections-test-21e.md)). Q17 réglée : adresse du code source
`https://github.com/klaver-apps/notes` (`Credits.SOURCE_URL`, ligne « Code source » des crédits).

## Après les tests

1. Fermer l'app PC d'essai, puis vérifier que le PDF ouvert dans Okular au premier passage (et au point 6) est effacé → rien ne s'affiche (ou « No such file ») :

   ```bash
   ▷  ls -R $XDG_RUNTIME_DIR/com.klaver.notes/
   /run/user/1000/com.klaver.notes/:
   ```

2. Sur le téléphone : ⋮ › Settings › Synchronisation › Devices › le PC d'essai › « Forget » (s'il est encore là). Supprimer les
   documents d'essai si tu le souhaites (« Essai manuel », « essai13-quittance »…).
3. Effacer les dossiers d'essai :

   ```bash
   ! rm -rf /tmp/notes-essai-manuel /tmp/notes-essai-manuel-fichiers /tmp/notes-essai-manuel-copie-p12
   ```

> ok

4. Facultatif (Q15) : les essais de sauvegarde qui remettent Notes à neuf sur le Pixel 7 (il les remet ensuite dans l'état de
   départ, sans les appairages) :

   ```bash
   ! cd ~/projects/android-apps/Notes && scripts/backup-e2e.sh --reset-phone
   ```

> OK

5. Relancer l'app Notes installée sur le PC.

## Comment répondre

- **Les numéros qui diffèrent**, avec ce qui a été vu (« 4 : le badge est décalé de 2 cm vers la droite »). Un point qui va
  n'a pas besoin d'être cité ; un point passé, le dire (« 3 : pas fait »).
- **Ce qui gêne dans le design** (points 3 et 4), écran par écran.
