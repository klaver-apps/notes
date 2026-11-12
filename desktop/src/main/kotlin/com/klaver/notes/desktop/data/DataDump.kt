package com.klaver.notes.desktop.data

import com.klaver.notes.shared.model.Note
import com.klaver.notes.shared.sync.SyncFormat
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * What the database holds in a few numbers, as JSON: for the scripts that drive the app (`--control
 * "data status"`). Blocks.
 */
fun NotesStorage.statusJson(): JsonObject = database.readBlocking {
    buildJsonObject {
        put("databaseId", databaseId())
        put("revision", revision())
        put("notes", noteCount())
        put("labels", labels().size)
        put("attachments", attachments().size)
        put("devices", devices().size)
        put("key", keyPlace.name)
    }
}

/**
 * Everything the database holds, as JSON: the encrypted file can't be read with another tool, this
 * is how a script or a test of the synchronisation looks at the notes of the running app
 * (`--control "data dump"`). The content of the notes is in it: for trials. Blocks.
 */
fun NotesStorage.dumpJson(): JsonObject = database.readBlocking {
    fun origin(origin: String?) = origin?.let(::JsonPrimitive) ?: JsonNull
    buildJsonObject {
        put("databaseId", databaseId())
        put("revision", revision())
        put(
            "notes",
            JsonArray(
                allNotes().map { stored ->
                    buildJsonObject {
                        put("id", stored.id)
                        put("revision", stored.revision)
                        put("origin", origin(stored.origin))
                        put(
                            "note",
                            SyncFormat.json.encodeToJsonElement(Note.serializer(), stored.note),
                        )
                    }
                }
            ),
        )
        put(
            "deletedNotes",
            JsonArray(
                deletedNotesSince(0).map {
                    buildJsonObject {
                        put("id", it.id)
                        put("revision", it.revision)
                        put("origin", origin(it.origin))
                    }
                }
            ),
        )
        put(
            "labels",
            JsonArray(
                labels().map {
                    buildJsonObject {
                        put("id", it.id)
                        put("value", it.value)
                        put("order", it.order)
                        put("revision", it.revision)
                        put("origin", origin(it.origin))
                    }
                }
            ),
        )
        put(
            "deletedLabels",
            JsonArray(
                deletedLabelsSince(0).map {
                    buildJsonObject {
                        put("id", it.id)
                        put("value", it.value)
                        put("revision", it.revision)
                        put("origin", origin(it.origin))
                    }
                }
            ),
        )
        put(
            "attachments",
            JsonArray(
                attachments().map {
                    buildJsonObject {
                        put("kind", it.kind.name)
                        put("name", it.name)
                        put("sha256", it.sha256)
                        put("size", it.size)
                    }
                }
            ),
        )
        put(
            "devices",
            JsonArray(
                devices().map { device ->
                    buildJsonObject {
                        put("id", device.device)
                        put("databaseId", device.databaseId?.let(::JsonPrimitive) ?: JsonNull)
                        put("receivedRevision", device.receivedRevision)
                        put("acknowledgedRevision", device.acknowledgedRevision)
                        put(
                            "lastSyncTimestamp",
                            device.lastSyncTimestamp?.let(::JsonPrimitive) ?: JsonNull,
                        )
                        put("noteBases", noteBaseIds(device.device).size)
                    }
                }
            ),
        )
    }
}
