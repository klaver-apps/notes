package com.klaver.notes.data.model

import com.klaver.notes.presentation.view.note.listitem.areAllChecked
import com.klaver.notes.utils.uniqueCurrentMillis

operator fun ListItem.plus(list: List<ListItem>): List<ListItem> {
    return mutableListOf(this) + list
}

fun ListItem.findChild(childId: Int): ListItem? {
    return this.children.find { child -> child.id == childId }
}

/**
 * Checks or unchecks this item, and its subtasks with [checkChildren].
 *
 * Checking keeps when the item was started ([ListItem.startedTimestamp]). Unchecked with its box
 * ([inProgress]), the item is in progress again, since then, or since now if it was not started.
 * Unchecked otherwise ("Uncheck all", a task unchecked because of one of its subtasks), it is not
 * started; the subtasks unchecked with it never are.
 */
fun ListItem.check(checked: Boolean, checkChildren: Boolean = true, inProgress: Boolean = false) {
    if (checked) {
        this.checked = true
        checkedTimestamp = uniqueCurrentMillis()
    } else {
        uncheck(inProgress)
    }
    if (checkChildren) {
        this.children.forEach { child ->
            if (checked) {
                child.checked = true
                child.checkedTimestamp = checkedTimestamp
            } else {
                child.uncheck(inProgress = false)
            }
        }
    }
}

/**
 * Unchecks this item alone: in progress with [inProgress] (unchecked with its box, since when it
 * was started or else since now), else not started.
 */
fun ListItem.uncheck(inProgress: Boolean) {
    checked = false
    checkedTimestamp = null
    startedTimestamp = if (inProgress) startedTimestamp ?: System.currentTimeMillis() else null
}

/**
 * The gesture "in progress" (long press on the box): not started → in progress since now, in
 * progress → not started, checked → not started (unchecked, its subtasks too, see [check]).
 */
fun ListItem.cycleInProgress() {
    when {
        checked -> check(false, checkChildren = true, inProgress = false)
        startedTimestamp == null -> startedTimestamp = System.currentTimeMillis()
        else -> startedTimestamp = null
    }
}

fun ListItem.shouldParentBeUnchecked(): Boolean {
    return children.isNotEmpty() && !children.areAllChecked() && checked
}
