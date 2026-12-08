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

Huit passages (2026-12-04 au 08) : tout le reste est validé ; le détail des retours est dans les anomalies A22 à A34 de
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

## 21f

Points écrits par les agents de 21f (corrections après le test de 21e, le 2026-12-08). 21e : tout validé sauf les retours repris
dans 21f.

### Téléphone (lot A)

1. **Titre d'une liste** (A1) : une longue liste avec un titre, faire défiler doucement → le titre (et sa progression) passe dans la barre du haut dès que le titre sort de l'écran, comme dans une note.
2. **Page après la photo** (A2) : Scanner, prendre une page → la page traitée arrive en grandissant, l'aperçu s'assombrit autour, elle reste 1,5 s puis descend dans la bande ; une autre photo pendant ce temps → prise.
3. **Ordre des réglages** (A3) : ⋮ › Settings → « Synchronisation » avant « Backups ».
4. **Page grise après une synchro** (A4) : document ouvert sur le téléphone, une page ajoutée ou retravaillée sur le PC, synchro → la page se dessine d'elle-même (plus de gris avec l'icône PDF), sans quitter le document.
5. **« Bin »** (A5) : ⋮ → « Bin » ; sélection d'une note → « Move to bin », « Move this note to the bin? », bouton « Move to bin », message « Moved 1 note to the bin » ; dans la note › ⋮ → « Move to bin » ; dans la corbeille → « Delete forever » inchangé ; en français → « Corbeille », « Mettre à la corbeille ».

### PC et corbeille (lot B)

1. **Ouvrir après l'export** (B1) : PC, un document › ⋮ › « Exporter en PDF… » → le message « Exporté dans « … » » a « Ouvrir », qui ouvre le PDF dans Okular ; « Enregistrer les pages en JPEG… » → « Ouvrir » ouvre le dossier ; sélection de notes › « Exporter… » → « Ouvrir » aussi.
2. **Ordre des réglages et « Corbeille »** (B2) : PC, Réglages → « Synchronisation » avant « Sauvegardes » ; une note sélectionnée, puis ⋮ d'une note ouverte → « Mettre à la corbeille », sa question, puis « 1 note mise à la corbeille ».
3. **Corbeille, appareils séparés** (B3) : Wi-Fi du téléphone coupé, une liste et un document à la corbeille sur le téléphone, leur titre changé puis du texte écrit sur le PC ; Wi-Fi rétabli → les deux hors de la corbeille des deux côtés.
4. **Corbeille, appareils connectés** (B3) : Wi-Fi allumé, une liste et un document à la corbeille sur le téléphone (ils y sont aussi sur le PC), puis sur le PC, ouverts depuis la Corbeille, titre changé puis texte écrit → ils quittent la corbeille sur le PC, puis sur le téléphone ; pareil dans l'autre sens (corbeille sur le PC, écrit sur le téléphone).

### Les deux apps (lot C)

1. **Progression de la synchro** (C1) : téléphone appairé au PC, un gros document (20 pages) fait sur le PC, téléphone sur l'écran « Appareils », puis menu de gauche et écran « Appareils » du PC → des deux côtés « Synchronisation… · 3 sur 21 · 4,1 Mo sur 38 Mo » (les nombres montent ensemble) et une barre sous la ligne de l'appareil (pourcentage et barre dans le menu du PC) ; plus de « fichier : 0 % » ; « À jour » sans barre à la fin.

## Questions tranchées

Q1 à Q17 et les choix des sous-étapes : décidés par l'utilisateur les 2026-12-06 et 08 (réponses dans
[21e](document-scanning/21e-corrections-choix.md) et [21f](document-scanning/21f-corrections-test-21e.md)). Reste : Q17, adresse du
code source à donner avant de publier.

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
