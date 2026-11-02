package com.philkes.notallyx.presentation.activity.main

import com.philkes.notallyx.data.imports.google.GoogleKeepImporterTest.Companion.createBaseNote
import com.philkes.notallyx.data.model.BaseNote
import com.philkes.notallyx.data.model.Color
import com.philkes.notallyx.data.model.FileAttachment
import com.philkes.notallyx.data.model.Label
import com.philkes.notallyx.data.model.Reminder
import com.philkes.notallyx.data.model.Type
import com.philkes.notallyx.data.model.toColorString
import com.philkes.notallyx.test.createListItem
import com.philkes.notallyx.test.database
import java.util.Date

/** Realistic notes, close to the design mockup, used for the redesign screenshots. */
object ShowcaseData {

    val LABELS = listOf("Cuisine", "Maison", "Perso", "Travail", "Livres", "Déco")

    fun notes(now: Date): List<BaseNote> {
        val time = now.time
        return listOf(
            createBaseNote(
                title = "Idées week-end",
                body =
                    "Rando au lac si beau temps, sinon expo photo au musée.\nRéserver le resto pour vendredi soir.",
                color = Color.SAGE.toColorString(),
                pinned = true,
                labels = listOf("Perso"),
                reminders = listOf(Reminder(1, Date(time + 26 * 60 * 60 * 1000L), null)),
                timestamp = time - 1000,
                modifiedTimestamp = time - 1000,
            ),
            createBaseNote(
                title = "Codes & infos maison",
                body = "Portail 4821B\nBoîte aux lettres n° 12\nCompteur eau : cave, à gauche",
                pinned = true,
                labels = listOf("Maison"),
                timestamp = time - 2000,
                modifiedTimestamp = time - 2000,
            ),
            createBaseNote(
                title = "Inspiration salon",
                body = "Tons sauge et lin, lampe en papier, étagère basse en chêne.",
                color = Color.DUSK.toColorString(),
                labels = listOf("Maison", "Déco"),
                timestamp = time - 3000,
                modifiedTimestamp = time - 3000,
            ),
            createBaseNote(
                title = "Réunion produit",
                body = "• Prioriser la synchro\n• Revoir l'onboarding\n• Démo le 14",
                labels = listOf("Travail"),
                timestamp = time - 4000,
                modifiedTimestamp = time - 4000,
            ),
            createBaseNote(
                title = "",
                body = "« La simplicité est la sophistication suprême. »",
                color = Color.STORM.toColorString(),
                timestamp = time - 5000,
                modifiedTimestamp = time - 5000,
            ),
            createBaseNote(
                title = "Pâte à crêpes",
                body =
                    "250 g de farine, 4 œufs, 50 cl de lait, une pincée de sel, 50 g de beurre fondu.",
                color = Color.CORAL.toColorString(),
                labels = listOf("Cuisine"),
                files = listOf(FileAttachment("recette.pdf", "recette.pdf", "application/pdf")),
                timestamp = time - 6000,
                modifiedTimestamp = time - 6000,
            ),
            createBaseNote(
                title = "Notes de lecture",
                body = "Chap. 3 : les petites habitudes l'emportent sur la motivation.",
                color = Color.FOG.toColorString(),
                labels = listOf("Perso", "Livres", "Travail"),
                timestamp = time - 7000,
                modifiedTimestamp = time - 7000,
            ),
            createBaseNote(
                type = Type.LIST,
                title = "Courses",
                color = Color.SAND.toColorString(),
                pinned = true,
                labels = listOf("Maison"),
                items =
                    listOf(
                        createListItem("Lait d'avoine", order = 0),
                        createListItem("Pain complet", order = 1),
                        createListItem("Tomates", order = 2),
                        createListItem("Fromage", order = 3),
                        createListItem("Comté", isChild = true, order = 4),
                        createListItem("Café", checked = true, order = 5),
                        createListItem("Pâtes", checked = true, order = 6),
                        createListItem("Bananes", checked = true, order = 7),
                    ),
                timestamp = time - 8000,
                modifiedTimestamp = time - 8000,
            ),
            createBaseNote(
                type = Type.LIST,
                title = "Valise Lisbonne",
                color = Color.MINT.toColorString(),
                items =
                    listOf(
                        createListItem("Passeport", order = 0),
                        createListItem("Chargeur", order = 1),
                        createListItem("Crème solaire", checked = true, order = 2),
                        createListItem("Billets", checked = true, order = 3),
                    ),
                reminders = listOf(Reminder(1, Date(time + 50 * 60 * 60 * 1000L), null)),
                timestamp = time - 9000,
                modifiedTimestamp = time - 9000,
            ),
            createBaseNote(
                type = Type.LIST,
                title = "Travaux appart",
                labels = listOf("Maison"),
                items =
                    listOf(
                        createListItem("Peinture chambre", order = 0),
                        createListItem("Joint salle de bain", order = 1),
                        createListItem("Poignée placard", checked = true, order = 2),
                    ),
                timestamp = time - 10000,
                modifiedTimestamp = time - 10000,
            ),
        )
    }

    suspend fun insert(now: Date): List<Long> {
        // The test database is shared between the tests of a class
        database.clearAllTables()
        database.getLabelDao().insert(LABELS.mapIndexed { idx, label -> Label(label, idx) })
        return database.getBaseNoteDao().insert(notes(now))
    }
}
