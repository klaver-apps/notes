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
 * Checking keeps when the item was started ([ListItem.startedTimestamp]). Unchecked, by its box or
 * otherwise ("Uncheck all", a task unchecked because of one of its subtasks), it is to do, its
 * subtasks unchecked with it too (`listes-en-cours-plan.md`, decision of 2026-12-11).
 */
fun ListItem.check(checked: Boolean, checkChildren: Boolean = true) {
    if (checked) {
        this.checked = true
        checkedTimestamp = uniqueCurrentMillis()
    } else {
        uncheck()
    }
    if (checkChildren) {
        this.children.forEach { child ->
            if (checked) {
                child.checked = true
                child.checkedTimestamp = checkedTimestamp
            } else {
                child.uncheck()
            }
        }
    }
}

/** Unchecks this item alone: to do (not started). */
fun ListItem.uncheck() {
    checked = false
    checkedTimestamp = null
    startedTimestamp = null
}

/**
 * The gesture "in progress" (long press on the box): not started → in progress since now, in
 * progress → not started, checked → not started (unchecked, its subtasks too, see [check]).
 */
fun ListItem.cycleInProgress() {
    when {
        checked -> check(false, checkChildren = true)
        startedTimestamp == null -> startedTimestamp = System.currentTimeMillis()
        else -> startedTimestamp = null
    }
}

fun ListItem.shouldParentBeUnchecked(): Boolean {
    return children.isNotEmpty() && !children.areAllChecked() && checked
}
