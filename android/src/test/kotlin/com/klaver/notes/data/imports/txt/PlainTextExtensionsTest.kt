package com.klaver.notes.data.imports.txt

import junit.framework.TestCase.assertNotNull
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.groups.Tuple
import org.junit.Test

class PlainTextExtensionsTest {

    @Test
    fun `extractListItems Notes syntax`() {
        val text =
            """
            [ ] 🧪 10:00 AM - Chemistry Lab
            [✓] 📖 1:00 PM - History Lecture
            [✓] 🏋️ 5:00 PM - Gym Session
            """
                .trimIndent()

        val syntax = text.findListSyntaxRegex()
        assertNotNull(syntax)
        val items = text.extractListItems(syntax!!)
        assertThat(items)
            .hasSize(3)
            .extracting("body", "checked")
            .containsExactly(
                Tuple("🧪 10:00 AM - Chemistry Lab", false),
                Tuple("📖 1:00 PM - History Lecture", true),
                Tuple("🏋️ 5:00 PM - Gym Session", true),
            )
    }

    @Test
    fun `extractListItems Markdown syntax`() {
        val text =
            """
            - [ ] 🧪 10:00 AM - Chemistry Lab
            - [x] 📖 1:00 PM - History Lecture
            - [X] 🏋️ 5:00 PM - Gym Session
            """
                .trimIndent()

        val syntax = text.findListSyntaxRegex()
        assertNotNull(syntax)
        val items = text.extractListItems(syntax!!)
        assertThat(items)
            .hasSize(3)
            .extracting("body", "checked")
            .containsExactly(
                Tuple("🧪 10:00 AM - Chemistry Lab", false),
                Tuple("📖 1:00 PM - History Lecture", true),
                Tuple("🏋️ 5:00 PM - Gym Session", true),
            )
    }

    @Test
    fun `extractListItems in progress, as Obsidian writes it`() {
        val text =
            """
            - [/] Paint the fence
            - [~] Fix the bike
            - [ ] Water the plants
            - [x] Call the bank
            """
                .trimIndent()

        val items = text.extractListItems(text.findListSyntaxRegex()!!)
        assertThat(items)
            .extracting("body", "checked", "startedTimestamp", "inProgress")
            .containsExactly(
                Tuple("Paint the fence", false, 0L, true),
                Tuple("Fix the bike", false, 0L, true),
                Tuple("Water the plants", false, null, false),
                Tuple("Call the bank", true, null, false),
            )
    }

    @Test
    fun `extractListItems isChild indentation`() {
        val text =
            """
            - [ ] Monday:
               - [ ] 🧪 10:00 AM - Chemistry Lab
               - [x] 📖 1:00 PM - History Lecture
               - [X] 🏋️ 5:00 PM - Gym Session
            """
                .trimIndent()

        val syntax = text.findListSyntaxRegex()
        assertNotNull(syntax)
        val items = text.extractListItems(syntax!!)
        assertThat(items)
            .hasSize(4)
            .extracting("body", "isChild")
            .containsExactly(
                Tuple("Monday:", false),
                Tuple("🧪 10:00 AM - Chemistry Lab", true),
                Tuple("📖 1:00 PM - History Lecture", true),
                Tuple("🏋️ 5:00 PM - Gym Session", true),
            )
    }

    @Test
    fun `extractListItems with checkContains`() {
        val text =
            """
            Monday:
            - 🧪 10:00 AM - Chemistry Lab
            - 📖 1:00 PM - History Lecture
            - 🏋️ 5:00 PM - Gym Session
            """
                .trimIndent()

        val syntax = text.findListSyntaxRegex(checkContains = true)
        assertNotNull(syntax)
        val items = text.extractListItems(syntax!!)
        assertThat(items)
            .hasSize(4)
            .extracting("body")
            .containsExactly(
                "Monday:",
                "🧪 10:00 AM - Chemistry Lab",
                "📖 1:00 PM - History Lecture",
                "🏋️ 5:00 PM - Gym Session",
            )
    }

    @Test
    fun `extractListItems with plainNewLineAllowed`() {
        val text =
            """
            🧪 10:00 AM - Chemistry Lab
            📖 1:00 PM - History Lecture
            🏋️ 5:00 PM - Gym Session
            """
                .trimIndent()

        val syntax = text.findListSyntaxRegex(plainNewLineAllowed = true)
        assertNotNull(syntax)
        val items = text.extractListItems(syntax!!)
        assertThat(items)
            .hasSize(3)
            .extracting("body")
            .containsExactly(
                "🧪 10:00 AM - Chemistry Lab",
                "📖 1:00 PM - History Lecture",
                "🏋️ 5:00 PM - Gym Session",
            )
    }

    // BUG-5-01, BUG-5-02: the same parsing serves the conversion into a list and the lines pasted
    // in an item

    @Test
    fun `extractListItems keeps whole the lines without a list marker`() {
        val text =
            "- [ ] Pain\nXavier rappelle\n[note] lue\n-Men\nx2 boîtes\n\nLait\n" +
                "\t- [x] Beurre\n* Café\n- [X]\n[✓] Thé\nA\u2028B"

        val syntax = text.findListSyntaxRegex(checkContains = true, plainNewLineAllowed = true)
        assertNotNull(syntax)
        val items = text.extractListItems(syntax!!)
        assertThat(items)
            .extracting("body", "checked", "isChild")
            .containsExactly(
                Tuple("Pain", false, false),
                Tuple("Xavier rappelle", false, false),
                Tuple("[note] lue", false, false),
                Tuple("-Men", false, false),
                Tuple("x2 boîtes", false, false),
                Tuple("Lait", false, false),
                Tuple("Beurre", true, true),
                Tuple("Café", false, false),
                Tuple("Thé", true, false),
                Tuple("A\u2028B", false, false),
            )
        assertThat(items.map { it.order }).isEqualTo((0 until 10).toList())
    }

    // BUG-6-09: only whole markers make a list, as for each line (BUG-5-01)

    @Test
    fun `findListSyntaxRegex finds a list only from whole markers`() {
        val lists =
            listOf(
                "- Pain\n- Lait",
                "* Pain\n\n[ ] Lait\n\t- [x] Beurre\n",
                "[✓] Thé",
                "-\tPain",
                "- [X]\n- [ ] Lait",
            )
        val notLists =
            listOf(
                "-5 °C ce matin\n\nIl neige.",
                "**Important** : dentiste\nÀ 10 h",
                "---\ntitle: Courses\n---\n- [ ] Pain",
                "- Pain\nÀ acheter samedi",
                "*\u2028",
                "[x]\u0085",
                "[note] lue",
                "",
                "\n\n",
            )
        assertThat(lists.filter { it.findListSyntaxRegex() == null }).isEmpty()
        assertThat(notLists.filter { it.findListSyntaxRegex() != null }).isEmpty()
        // The conversion of a note and the paste: one line with a marker anywhere is enough
        assertThat("Courses\n- Pain".findListSyntaxRegex(checkContains = true)).isNotNull()
        assertThat("Pain - beurre".findListSyntaxRegex(checkContains = true)).isNull()
        assertThat("-5 °C".findListSyntaxRegex(checkContains = true)).isNull()
        assertThat("Pain\rLait".findListSyntaxRegex(plainNewLineAllowed = true)).isNotNull()
    }
}
