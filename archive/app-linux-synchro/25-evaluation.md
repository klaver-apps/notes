# Évaluation du rapport de la troisième revue

> Sous-étape [25](25-evaluation-revue-3.md) de [app-linux-synchro](../app-linux-synchro.md). Évaluation par `fable` / `high` du
> [rapport de la 24](24-rapport-revue.md) (opus), **avant toute modification du code** : chaque point est rejoué sur le code de
> `9fad1fbc`, puis jugé. Les corrections décidées sont listées à la fin ; elles sont faites ensuite, dans la même sous-étape.

## Méthode

- Chaque preuve de l'annexe du rapport a été copiée dans le dépôt, lancée, puis retirée (`git status` propre après chaque essai).
- Le code désigné par chaque point a été relu. Quand le rapport ne donnait qu'une lecture ou une suspicion, une preuve a été
  construite (remarques 6 et 8) ou une mesure faite (remarques 4 et 7).
- Verdicts : **confirmée** (preuve rejouée), **écartée**, **incertaine**. Aucun point n'est écarté ni incertain.
- Avec `export JAVA_HOME=~/android-studio/jbr`. Sources des preuves ajoutées par cette évaluation : en
  [annexe](#annexe--preuves-ajoutées-par-cette-évaluation).

## Synthèse

Le rapport d'opus est exact : ses quatre preuves échouent comme il le dit, avec les mêmes messages, et ses lectures du code sont
justes. Trois points sont plus graves qu'il ne le dit, un l'est moins :

- **Remarque 8, deuxième point (les deux `hello` jugés à des moments différents) : ce n'est pas théorique.** Un test construit ici
  perd ce que le téléphone a écrit (« Tea » disparaît des deux appareils). Le cas reste très rare, mais la correction tient en
  quelques lignes du moteur, sans migration.
- **Remarque 6 (widget) : ce n'est plus une suspicion.** Un test construit ici perd l'élément ajouté sur le PC, sur les deux
  appareils.
- **Remarque 3 (message d'oubli)** : le cas le plus courant est pire que celui du rapport. Quand c'est la tâche de fond qui apprend
  l'oubli, Notes n'est pas à l'écran et personne n'écoute : le message n'est jamais affiché.
- **Remarque 8, quatrième point** : le journal du PC dit déjà l'échec (ligne « Connexion entrante abandonnée »), mais sans dire
  qu'un oubli n'a pas pu être écrit.

Un fait que le rapport ne donne pas : **sans copie remise en place, le téléphone réel passe toutes les simulations** (15 000
scénarios joués avec un téléphone qui ne garde ni `sentRevision` ni `seenRevision`, 0 échec). Les pertes de l'anomalie 1 ne
concernent donc que les copies anciennes remises en place.

## Tableau des points

| Point | Verdict | Gravité retenue | Preuve rejouée et résultat | Commande |
| --- | --- | --- | --- | --- |
| **1 (a)** Copie ancienne de la base du **téléphone**, réécrite au-delà de ses anciennes révisions | **Confirmée** | À corriger selon le rapport ; **limite connue** par décision de l'utilisateur (pas de migration Room 16). Probabilité faible : il faut remplacer le fichier de la base (dossier public et outil tiers, ou à la main). Les sauvegardes d'Android n'y mènent pas : la base en est exclue (`data_rules.xml`, `backup_content.xml`) | `SyncReview24Test` : `aPhoneCopyPutBackAndWrittenPastItsRevisionsLosesNothing` rouge (« both say up to date, but they differ: computer: … Jam / phone: … Tea ») ; `aPhoneCopyPutBackThenChangedAgainKeepsWhatTheComputerHeld` rouge (« what the computer held (Jam) is written over: Milk Bread Eggs Tea Butter ») ; témoin `controlPhoneCopyWithAPhoneThatKeepsSent` vert. `MemorySyncStore(keepsSent = false)` se comporte bien comme `AndroidSyncStore` (`peerState` sans les deux repères, `sent` vide) | `./gradlew :shared:jvmTest --tests '*SyncReview24Test*'` |
| **1 (b)** PC remis en arrière alors que le téléphone tenait un message appliqué en partie | **Confirmée** | Remarque (très rare : coupure pendant qu'une note du message est ouverte sur le téléphone, puis copie ancienne du PC, puis modification de la même note sur le PC d'abord) ; **limite connue** par la même décision | `aComputerPutBackWhileThePhoneHeldAMessageInPartLosesNothing` rouge (« what the phone alone still held (Coffee) is lost: Milk Tea ») ; témoin `controlComputerCopyWithAPhoneThatKeepsSeen` vert | même commande |
| **1, preuve 3** La simulation des copies ne joue pas le téléphone réel | **Confirmée** | Remarque (couverture des tests) | Script de l'annexe du rapport : « 2 of 6000 scenarios fail » (graines 2913 et 1211, « The devices don't hold the same notes »). **Ajout** : les trois autres simulations (sans copie) jouées avec le même téléphone : 15 000 scénarios, 0 échec | `python3 -I simulation_phone_keeps_less.py "$PWD"` puis `./gradlew :shared:jvmTest --tests '*SyncSessionSimulationTest*'` |
| **1, site** `pairing-and-sync.mdx:83` promet que rien n'est perdu | **Confirmée** | À corriger (texte faux pour le téléphone) | Lecture : « what you wrote since on either device is kept » | — |
| **2** `devices.json` du PC illisible : le téléphone retire le PC | **Confirmée** | À corriger (mineur) : aucune note perdue, mais message faux et appairage à refaire. Le même refus sort de la branche `FORGET` | `TransportReview24Test` rouge (« the phone is told it was forgotten (UNPAIRED) while the computer keeps it »). Lecture : `SyncServer.serve` (`devices.get` nul → `UNPAIRED`), `SyncManager.refused` et `DevicesViewModel` (tout autre refus : « injoignable », rien n'est retiré) | `./gradlew :shared:jvmTest --tests '*TransportReview24Test*'` |
| **3** Message « … a oublié ce téléphone » seulement sur l'écran « Appareils » | **Confirmée** | Remarque, **à corriger** : le site dit le contraire, et le cas de la tâche de fond n'affiche jamais rien | Lecture : `SyncManager.forgotten` est un `SharedFlow` sans rejeu, lu par `DevicesViewModel` seul (`grep` : un seul lecteur) ; `refused()` appelé par `SyncWorker` émet sans lecteur | `grep -rn "\.forgotten\b" android/src/main` |
| **4** `TransportReview22Test` occupe tous les processeurs | **Confirmée** (le fait) ; l'effet sur les autres tests reste une suspicion | Remarque | Mesure : la JVM du test à **1 114 à 1 143 %** (12 cœurs) pendant **35 s**, charge moyenne montée de 0,9 à 19,4 ; lancé deux fois par suite (`jvmTest`, `testAndroidHostTest`) | `./gradlew :shared:jvmTest --tests '*TransportReview22Test*' --rerun` avec `ps` et `/proc/loadavg` |
| **5** La tenue de la note par `setState` n'a pas de test | **Confirmée** | Remarque (test manquant sur un chemin réel : écran recréé, `RemindersActivity`) | Le `hold(id)` de `setState` retiré : `AndroidSyncStoreTest`, `NoteModel*`, `EditActivity*` verts (27 tests) | commande de l'annexe du rapport (`sed` puis `:android:testDebugUnitTest`) |
| **6** Les widgets cochent un élément sans tenir la note | **Confirmée, par un test** (le rapport : suspicion) | **À corriger (mineur)** : perte silencieuse sur les deux appareils, fenêtre de quelques millisecondes, pendant que la tâche de fond synchronise | Test construit ici : la synchro écrit entre la lecture et l'écriture de `updateChecked` ; attendu « [Lait, Pain, Confiture] » des deux côtés, obtenu « [Lait, Pain] / [Lait, Pain] » | annexe, preuve A |
| **7** `VACUUM` à chaque sauvegarde « en quittant une note » | **Confirmée** (le fait) | Sans effet mesurable : **garder** | Mesure sur une base faite pour l'essai (laptop, `sqlite3`) : 500 notes de 2 Ko, 2,9 Mo : `DELETE` 4 ms, `VACUUM` 6 ms ; 5 000 notes, 30,8 Mo : `DELETE` 33 ms, `VACUUM` 40 ms, pour 23 ms de copie. Sur un téléphone, quelques dixièmes de seconde au plus, en fond. Non mesuré sur le Pixel 7 (7 notes) | script Python du dossier de travail (non commité) |
| **8.1** `setState` lit `Cache.list` avant `getForEditing` | **Confirmée** | Remarque (code mort) | Lecture : `Cache.list` n'est jamais rempli (seule écriture : `ArrayList()`) | `grep -rn "Cache\." android/src` |
| **8.2** Les deux `hello` jugés à des moments différents | **Confirmée, par un test** (le rapport : théorique) | **À corriger** (très rare, mais perte prouvée et correction courte) | Test construit ici : le téléphone, remis en arrière, écrit entre l'envoi de son `hello` et la lecture de celui du PC. Le PC conclut « tout recomparer », le téléphone non : « Tea » est perdu (« computer: Milk Bread Eggs Jam / phone: Milk Bread Eggs Jam »). Sans cette écriture, ou avec un téléphone qui garde `sentRevision` : vert | annexe, preuve B |
| **8.3** `expiredForgotten` puis effacement hors du verrou des sessions | **Confirmée** à la lecture | Théorique, issue sûre : **pas de correction** | Lecture : il faut un réappairage dans les millisecondes qui suivent trois mois d'oubli ; l'état effacé donne « tout recomparer » (condition `forgotten` de `onHello`), sans perte | — |
| **8.4** Branche `FORGET` quand la liste du PC ne peut pas être écrite | **Confirmée**, en partie | Remarque : le journal le dit déjà (« Connexion entrante abandonnée (…) : … », `SyncService.onFailed`), sans dire qu'un oubli n'a pas pu être écrit | Lecture : `devices.remove` lève, `serve` aussi, `acceptLoop` appelle `onFailed` ; le téléphone retire le PC comme pour un PC éteint | — |
| **8.5** `exportRawDatabase` de l'écran d'erreur peut échouer sur une base abîmée | **Confirmée** à la lecture | Remarque (mineur) : l'export de secours doit copier ce qu'il peut | Lecture : `exportRawDatabase` → `copyDatabaseForBackup` → `DELETE` puis `VACUUM`, qui relit toute la base ; une erreur supprime la copie et lève | — |

## Avis sur la question de la 24

> Faut-il traiter les remarques 3 et 4 dans la prochaine correction ?

**Oui, les deux.**

- **Remarque 3** : le site promet un message que l'app n'affiche pas, et l'utilisateur va justement oublier et réappairer des
  appareils pendant l'essai en conditions réelles. La correction est petite (garder l'oubli jusqu'à ce qu'un écran le montre).
- **Remarque 4** : rien ne prouve que la charge a déjà fait échouer un test, mais les sous-étapes 21 à 23 ont passé du temps sur
  des tests sensibles au temps. Faire tourner les tests de `:shared` après ceux des autres modules coûte une ligne de Gradle et
  garde le test dans la suite.

## Corrections décidées

Chaque correction de bug commence par son test rouge (règle en tête de `CLAUDE.md`). Un commit par point ou groupe.

| # | Quoi | Où | Test rouge de départ | Critère de succès |
| --- | --- | --- | --- | --- |
| C1 | **Anomalie 1, décision de l'utilisateur** : les cas (a) et (b) deviennent des limites connues. Le site dit ce qui est détecté (copie ancienne des données du PC) et ce qui ne l'est pas (base du téléphone remplacée par une copie plus ancienne). Les deux cas sont gardés comme tests de limite connue, avec leurs témoins ; la simulation joue aussi le téléphone réel | `documentation/docs/linux-app/pairing-and-sync.mdx`, `CLAUDE.md`, `AGENTS.md`, commentaire de `AndroidSyncStore.sent`, `SyncSessionSimulationTest`, nouveau `SyncKnownLimitsTest` | Aucun (documentation d'une limite). Les tests de limite constatent la perte actuelle et échoueront le jour où elle sera fermée | Le site ne promet plus rien de faux ; simulations vertes avec le téléphone réel hors des deux limites ; site construit |
| C2 | **Anomalie 2, décision de l'utilisateur** : tant que la liste du PC ne peut pas être lue, le serveur répond « indisponible » (nouveau refus, lu « autre » par un téléphone d'avant) aux canaux `CONNECT` et `FORGET` ; le téléphone garde l'appairage et réessaie. Même réponse, et une ligne claire au journal, quand un oubli ne peut pas être écrit (8.4) | `PairedDevices.kt`, `TransportProtocol.kt`, `SyncServer.kt`, `SyncClient.kt`, `SyncService.kt`, `DevicesViewModel.kt` | Preuve 4 du rapport, commitée dans les tests du transport ; un test du téléphone (`SyncManagerTest`) | Tests rouges avant, verts après ; le téléphone garde le PC |
| C3 | **Remarque 3** : l'oubli appris par la synchro de l'app est gardé jusqu'à ce qu'un écran le montre (tâche de fond comprise), et montré sur tout écran principal | `SyncManager.kt`, `MainActivity`, `DevicesViewModel.kt` | Test : oubli appris sans écran « Appareils » ouvert, puis écran ouvert : aucun message | Message affiché une fois, où que soit l'utilisateur ; texte du site vrai |
| C4 | **Remarque 4** : les tests de `:shared` tournent après ceux de `:android` et de `:desktop` dans une même commande | `shared/build.gradle.kts` | Aucun (ordre des tâches) ; constat par l'ordre réel d'une suite complète | `TransportReview22Test` ne tourne plus pendant les tests des autres modules |
| C5 | **Remarque 5** : test du chemin `setState` seul (sans `prefetch`) | `AndroidSyncStoreTest` | Le test doit échouer quand le `hold(id)` de `setState` est retiré | Rouge sans la ligne, vert avec |
| C6 | **Remarque 6** : la case cochée dans un widget lit et écrit dans une seule transaction | `WidgetProvider.kt`, `BaseNoteDao.kt` | Preuve A, adaptée au vrai chemin du widget | Rouge avant, vert après : rien de perdu sur les deux appareils |
| C7 | **Remarque 8.1** : `Cache` retiré (code mort) | `NoteModel.kt`, `utils/Cache.kt` | Aucun (code jamais exécuté) | Suite verte |
| C8 | **Remarque 8.2** : chaque appareil juge avec la révision qu'il a dite dans son `hello` | `SyncSession.kt` | Preuve B | Rouge avant, vert après ; `SyncSessionSimulationTest` vert |
| C9 | **Remarque 8.5** : l'export de secours de l'écran d'erreur copie la base telle quelle quand elle ne peut pas être préparée | `ExportExtensions.kt` | Test avec une base abîmée : l'export échoue | Rouge avant, vert après |
| C10 | **Décision de l'utilisateur** : retrait des conseils FolderSync / Syncthing | `data_in_public_message` (toutes les langues), `settings.mdx`, `backups.mdx` | Aucun (textes) | Plus aucune mention ; l'option reste |

Sans correction : **7** (`VACUUM`, coût négligeable) et **8.3** (théorique, issue sûre).

> Ce tableau est le plan décidé avant de toucher au code. Ce qui a été fait, avec ses écarts (C3 branché dans `NotesApplication`
> et non `MainActivity` ; C6 sans transaction ajoutée au DAO), est dans les
> [notes de la sous-étape](25-evaluation-revue-3.md#notes-du-sous-agent).

## Annexe : preuves ajoutées par cette évaluation

Rien n'est commité avec cette évaluation. Les preuves A et B deviennent les tests rouges des corrections C6 et C8.

### Preuve A : widget (remarque 6)

Méthode ajoutée le temps de l'essai à `android/src/test/kotlin/com/klaver/notes/data/sync/AndroidSyncStoreTest.kt`, puis
`./gradlew :android:testDebugUnitTest --tests '*AndroidSyncStoreTest*'`. Résultat : `ComparisonFailure: phone / computer
expected:<[Lait, Pain[, Confiture] / [Lait, Pain, Confiture]]> but was:<[Lait, Pain[] / [Lait, Pain]]>`.

```kotlin
@Test
fun `an item checked in a widget while the list is received loses nothing`() {
    val (id, identity) =
        insert(
            note(
                "Courses",
                type = Type.LIST,
                items =
                    listOf(
                        ListItem("Lait", false, false, 0, mutableListOf()),
                        ListItem("Pain", false, false, 1, mutableListOf()),
                    ),
            )
        )
    synchronise()
    var reads = 0
    val real = notes
    // WidgetProvider.checkChanged : get, puis updateChecked (get, updateItems). La synchro écrit
    // entre la lecture de updateChecked et son écriture
    val dao =
        object : com.klaver.notes.data.dao.BaseNoteDao by real {
            override fun get(id: Long): BaseNote? {
                val read = real.get(id)
                if (++reads == 2) {
                    val list = computer.note(identity)!!
                    computer.put(
                        identity,
                        list.copy(
                            items = list.items + NoteItem("Confiture"),
                            modifiedTimestamp = 3_000,
                        ),
                    )
                    synchronise()
                    assertEquals(3, stored(identity)!!.items.size)
                }
                return read
            }

            override suspend fun updateChecked(id: Long, positions: List<Int>, checked: Boolean) =
                super.updateChecked(id, positions, checked)
        }
    runBlocking {
        val note = dao.get(id)!!
        assertFalse(note.items[0].isChild)
        dao.updateChecked(id, listOf(0), true)
    }
    synchronise()

    assertSettled()
    val onPhone = stored(identity)!!.items.map { it.body }
    val onComputer = computer.note(identity)!!.items.map { it.body }
    assertEquals(
        "phone / computer",
        "[Lait, Pain, Confiture] / [Lait, Pain, Confiture]",
        "$onPhone / $onComputer",
    )
}
```

### Preuve B : les deux `hello` jugés à des moments différents (remarque 8.2)

Fichier `shared/src/commonTest/kotlin/com/klaver/notes/shared/sync/engine/SyncEval25Test.kt`, puis
`./gradlew :shared:jvmTest --tests '*SyncEval25Test*'`. Résultat : `phoneKeepsLessWritesBetween` rouge (« keepsSent=false
writesBetween=true computer: Milk Bread Eggs Jam / phone: Milk Bread Eggs Jam ») ; `phoneKeepsLessNoWrite` et
`phoneKeepsSentWritesBetween` verts.

```kotlin
package com.klaver.notes.shared.sync.engine

import com.klaver.notes.shared.model.Note
import kotlin.test.Test
import kotlin.test.assertTrue

class SyncEval25Test {
    private val shopping =
        Note(title = "Shopping", body = "Milk\nBread\nEggs", timestamp = 5, modifiedTimestamp = 10)

    private fun scenario(keepsSent: Boolean, writesBetween: Boolean) {
        val phone = MemorySyncStore("phone-database-1", ::testFingerprint, keepsSent)
        val computer = MemorySyncStore("computer-database-1", ::testFingerprint)
        val link = Link(phone, computer)
        phone.put(noteId(1), shopping)
        link.run()
        val copy = phone.copy()
        phone.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nJam", modifiedTimestamp = 70))
        for (number in 30..33) phone.put(noteId(number), Note(title = "Old $number"))
        link.sync()
        link.assertSameNotes()
        link.putBack(phone, copy)
        copy.put(noteId(1), shopping.copy(body = "Milk\nBread\nEggs\nTea", modifiedTimestamp = 80))
        assertTrue(copy.revision() < phone.revision(), "the copy is below the revisions of before")
        if (writesBetween) {
            // Les deux hello partent (révision basse pour le téléphone)…
            link.phoneSends()
            link.computerSends()
            // … puis le téléphone dépasse ses anciennes révisions avant de lire celui du PC
            for (number in 20..29) copy.put(noteId(number), Note(title = "New $number"))
            assertTrue(copy.revision() > phone.revision())
        }
        link.run()
        link.sync()
        link.assertSettled()
        val onComputer = computer.note(noteId(1))?.body.orEmpty().replace("\n", " ")
        val onPhone = copy.note(noteId(1))?.body.orEmpty().replace("\n", " ")
        assertTrue(
            onComputer == onPhone && "Jam" in onPhone && "Tea" in onPhone,
            "keepsSent=$keepsSent writesBetween=$writesBetween computer: $onComputer / phone: $onPhone",
        )
        link.assertSameNotes()
    }

    @Test fun phoneKeepsLessNoWrite() = scenario(keepsSent = false, writesBetween = false)

    @Test fun phoneKeepsLessWritesBetween() = scenario(keepsSent = false, writesBetween = true)

    @Test fun phoneKeepsSentWritesBetween() = scenario(keepsSent = true, writesBetween = true)
}
```

### Simulations avec le téléphone réel (anomalie 1, preuve 3, étendue)

Le script de l'annexe du rapport, étendu aux quatre tests de `SyncSessionSimulationTest` (téléphone
`MemorySyncStore(…, keepsSent = false)`, graines en échec comptées) : `changesInAnyOrder`, `changesAndDeletionsInAnyOrder` et
`conflictsKeptAsCopies` verts (15 000 scénarios) ; `olderCopiesOfTheDataPutBackInAnyOrder` : 2 échecs sur 6 000 (graines 2913 et
1211).
