package com.klaver.notes.data.model

enum class Type {
    NOTE,
    LIST,
    /** A document: a text as a [NOTE], and pages ([BaseNote.pages]). */
    DOCUMENT;

    companion object {
        fun valueOfOrDefault(value: String) =
            try {
                Type.valueOf(value)
            } catch (e: Exception) {
                NOTE
            }
    }
}
