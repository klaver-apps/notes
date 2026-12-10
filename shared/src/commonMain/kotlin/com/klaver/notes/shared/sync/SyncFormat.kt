package com.klaver.notes.shared.sync

import com.klaver.notes.shared.model.Note
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * The format of the messages of the synchronisation ([SyncMessage]) and of the notes kept as JSON.
 *
 * A message is one JSON object: `"type"` (which message), `"format"` (the version that wrote it),
 * `"since"` (the oldest version able to read it) and the properties of the message.
 *
 * How the format changes:
 * - **Something is added that an older app can ignore** (a new message, a new property that is only
 *   information): [VERSION] is increased. An older app ignores the properties it doesn't know and
 *   gets [SyncDecoded.Unknown] for a message it doesn't know.
 * - **Something is added that an older app would lose or get wrong** (a new property of the notes,
 *   which it would drop when sending the note back; a new value of an enumeration; a property whose
 *   meaning changes): [VERSION] and [READABLE_SINCE] are increased. An older app gets
 *   [SyncDecoded.TooNew] and applies nothing: it tells the user to update it. Nothing is lost, the
 *   changes wait on each device.
 * - Reading what an older version wrote is the job of the newer one, down to [OLDEST_READ].
 *
 * Two devices know from their first message ([SyncHello]) whether they can talk ([compatible]).
 */
object SyncFormat {
    /**
     * The version of the format this code writes.
     * - 2: [SyncHello.sent], [SyncHello.seen] and [SyncHello.acknowledged] (information: a version
     *   1 leaves them out, and nothing is told from them with a device of the version 1).
     * - 3: the documents (`NoteType.DOCUMENT`, a new value of an enumeration, and [Note.pages], a
     *   new property of the notes). An app of before reads a document as a note (an unknown value
     *   is read as the default) and would send it back without its pages: [READABLE_SINCE] is
     *   raised with it, and a session between an app of the version 3 and an older one is refused
     *   on both devices, each one saying which app is to update ([compatible]). The messages
     *   themselves are those of the version 2.
     * - 4: how much is left to exchange ([SyncChanges.left], [SyncAttachmentRequest.size],
     *   [SyncAttachmentRequest.more], [SyncAttachmentRequest.moreBytes]), for the progress shown on
     *   both devices (C1 of 21f of `archive/document-scanning`). Information only: an app of the
     *   version 3 ignores them, [READABLE_SINCE] stays 3 and the two apps still synchronise.
     */
    const val VERSION = 4

    /** The oldest version of this code able to read what this one writes. */
    const val READABLE_SINCE = 3

    /**
     * The oldest version whose messages this code reads ([decode]), and whose notes kept as JSON it
     * reads (the bases of the merges, the notes of the computer). A device that writes a version
     * below [READABLE_SINCE] is still read, and told to update: it could not read the answer.
     */
    const val OLDEST_READ = 1

    private const val KEY_TYPE = "type"
    private const val KEY_FORMAT = "format"
    private const val KEY_SINCE = "since"
    private const val KEY_HELLO_VERSION = "version"
    private const val KEY_HELLO_SINCE = "readableSince"

    /**
     * Default values are not written, unknown properties are ignored, an unknown value of an
     * enumeration is read as the default of its property.
     */
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
        coerceInputValues = true
        classDiscriminator = KEY_TYPE
    }

    /**
     * Whether this device can synchronise with one that writes the version [version], readable
     * since [readableSince] ([SyncHello]): each one reads what the other writes.
     */
    fun compatible(version: Int, readableSince: Int): Boolean =
        readableSince <= VERSION && version >= OLDEST_READ && READABLE_SINCE <= version

    fun encode(message: SyncMessage): String {
        val body = json.encodeToJsonElement(SyncMessage.serializer(), message).jsonObject
        val content = LinkedHashMap<String, kotlinx.serialization.json.JsonElement>()
        content[KEY_TYPE] = body.getValue(KEY_TYPE)
        content[KEY_FORMAT] = JsonPrimitive(VERSION)
        content[KEY_SINCE] = JsonPrimitive(READABLE_SINCE)
        for ((key, value) in body) if (key != KEY_TYPE) content[key] = value
        return JsonObject(content).toString()
    }

    /** Reads a message; never throws. */
    fun decode(text: String): SyncDecoded {
        val content =
            try {
                json.parseToJsonElement(text) as? JsonObject
            } catch (_: SerializationException) {
                null
            } ?: return SyncDecoded.Malformed("Not a JSON object")
        val format = (content[KEY_FORMAT] as? JsonPrimitive)?.intOrNull
        val since = (content[KEY_SINCE] as? JsonPrimitive)?.intOrNull ?: format
        val type = (content[KEY_TYPE] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (format == null || since == null || type == null) {
            return SyncDecoded.Malformed("No format or no type")
        }
        if (since > VERSION) return SyncDecoded.TooNew(format, since)
        if (format < OLDEST_READ) return SyncDecoded.TooOld(format)
        if (type !in types) return SyncDecoded.Unknown(type, format)
        return try {
            val message = json.decodeFromJsonElement(SyncMessage.serializer(), content)
            SyncDecoded.Message(
                // A hello leaves out its version and the version it is readable since when they
                // are the defaults of its writer, which are the writer's own format: left out, they
                // are read from "format" and "since", never from the defaults of this version (an
                // app of the version 2 would be read as one of this version, and never told to
                // update). Written, they are kept (a hello may be readable by older apps than the
                // rest of the messages of its writer)
                if (message is SyncHello) {
                    message.copy(
                        version = if (KEY_HELLO_VERSION in content) message.version else format,
                        readableSince =
                            if (KEY_HELLO_SINCE in content) message.readableSince else since,
                    )
                } else {
                    message
                },
                format,
            )
        } catch (e: SerializationException) {
            SyncDecoded.Malformed(e.message ?: "Unreadable message")
        } catch (e: IllegalArgumentException) {
            SyncDecoded.Malformed(e.message ?: "Unreadable message")
        }
    }

    private val types: Set<String> by lazy {
        val descriptor = SyncMessage.serializer().descriptor
        // A sealed serializer describes its subclasses in its second element
        val subclasses = descriptor.getElementDescriptor(1)
        (0 until subclasses.elementsCount).mapTo(HashSet()) { subclasses.getElementName(it) }
    }

    /**
     * A note as JSON, the same text for the same note: to keep a note as it was exchanged (the
     * common base of a merge), and what the PC keeps of a note.
     */
    fun encodeNote(note: Note): String = json.encodeToString(Note.serializer(), note)

    /** @throws IllegalArgumentException if [text] is not a note */
    fun decodeNote(text: String): Note = json.decodeFromString(Note.serializer(), text)
}

/** What [SyncFormat.decode] made of a text received. */
sealed interface SyncDecoded {
    /** @property format the version that wrote it, this one or an older or a newer one */
    data class Message(val message: SyncMessage, val format: Int) : SyncDecoded

    /**
     * A message that this version can't read without losing something: nothing of it is applied,
     * the app on this device must be updated.
     */
    data class TooNew(val format: Int, val since: Int) : SyncDecoded

    /** A message of a version too old for this one: the app on the other device must be updated. */
    data class TooOld(val format: Int) : SyncDecoded

    /** A kind of message added by a newer version, that this one can leave out. */
    data class Unknown(val type: String, val format: Int) : SyncDecoded

    /** Not a message. */
    data class Malformed(val reason: String) : SyncDecoded
}
