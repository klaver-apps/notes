package com.klaver.notes.shared.model

/**
 * The predefined colours of a note. A note keeps the light value ([light]) in [Note.color], on
 * every device and in every theme; the dark variant ([dark]) is only chosen when the note is drawn.
 * The same values as `Color` of the Android app (checked by a test of the module android).
 */
enum class NoteColor(val light: String, val dark: String) {
    DEFAULT(Note.COLOR_DEFAULT, Note.COLOR_DEFAULT),
    CORAL("#FAAFA9", "#5C2B29"),
    ORANGE("#FFCC80", "#5E4419"),
    SAND("#FFF8B9", "#5A4F2C"),
    STORM("#AFCCDC", "#2A4152"),
    FOG("#D3E4EC", "#2E3C44"),
    SAGE("#B4DED4", "#244640"),
    MINT("#E2F6D3", "#33452A"),
    DUSK("#D3BFDB", "#41334D"),
    FLOWER("#F8BBD0", "#5A2A44"),
    BLOSSOM("#F5E2DC", "#4A3833"),
    CLAY("#E9E3D3", "#3F3A2F");

    companion object {
        /** The predefined colour kept as [color] in a note, `null` for a custom colour. */
        fun of(color: String): NoteColor? = entries.find {
            it.light.equals(color, ignoreCase = true)
        }
    }
}
