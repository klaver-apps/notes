package com.klaver.notes.data.model

import com.klaver.notes.shared.model.shownInProgressSince as shownSince

data class ListItem(
    var body: String,
    var checked: Boolean,
    var isChild: Boolean,
    var order: Int?,
    var children: MutableList<ListItem>,
    var id: Int = -1,
    var checkedTimestamp: Long? = null,
    /** Whether the subtasks of this task are folded under it, kept with the note. */
    var collapsed: Boolean = false,
    /**
     * When it was started (milliseconds), `null` if it was not, `0` at an unknown time (imported
     * text): see [com.klaver.notes.shared.model.NoteItem.startedTimestamp]. Kept with the note,
     * also once checked ([inProgress]).
     */
    var startedTimestamp: Long? = null,
) : Cloneable {

    /** Started and not checked. */
    val inProgress: Boolean
        get() = startedTimestamp != null && !checked

    /**
     * Since when it is shown in progress, `null` if it is not: a task not checked also while one of
     * its subtasks is in progress, see [shownSince].
     */
    val shownInProgressSince: Long?
        get() =
            shownSince(
                checked,
                startedTimestamp,
                if (isChild) emptyList()
                else children.filter { it.inProgress }.map { it.startedTimestamp!! },
            )

    public override fun clone(): Any {
        // Deep clone!
        return ListItem(
            body,
            checked,
            isChild,
            order,
            children.map { it.clone() as ListItem }.toMutableList(),
            id,
            checkedTimestamp,
            collapsed,
            startedTimestamp,
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other !is ListItem) {
            return false
        }
        return (this.body == other.body &&
            this.order == other.order &&
            this.checked == other.checked &&
            this.isChild == other.isChild &&
            this.checkedTimestamp == other.checkedTimestamp &&
            this.collapsed == other.collapsed &&
            this.startedTimestamp == other.startedTimestamp)
    }

    val itemCount: Int
        get() = children.size + 1

    fun isChildOf(other: ListItem): Boolean {
        return !other.isChild && other.children.any { it.id == id }
    }

    override fun toString(): String {
        return "${if (isChild) " >" else ""}${if (checked) "x" else if (inProgress) "~" else ""} ${body}${
            if (children.isNotEmpty()) "(${
                children.map { it.body }.joinToString(",")
            })" else ""
        }"
    }
}
