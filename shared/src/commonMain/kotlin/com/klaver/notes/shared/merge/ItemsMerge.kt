package com.klaver.notes.shared.merge

import com.klaver.notes.shared.model.NoteItem
import com.klaver.notes.shared.model.normalized

/** @property conflicts how many items both versions rewrote, each in its own way */
internal class ItemsMerge(val items: List<NoteItem>, val conflicts: Int)

private const val NONE = -1

/**
 * Merges two versions of the items of a list that both come from [base] (`null`: no known base, the
 * result has the items of both).
 *
 * The items have no identity: those of a version are first recognised among those of the base, by
 * their text (wherever they moved), then by a text that still starts or ends as it did, then by
 * their place for those whose text changed otherwise. Then, for each item:
 * - what one version changed (text, checked, folded, started, task or subtask, the task it belongs
 *   to) is kept; when both started it at different times, the earliest one is kept; the text is
 *   merged as any text ([mergeText]);
 * - if both rewrote it in ways that can't be merged, both texts are kept, as two items
 *   ([OnConflict.KEEP_BOTH]), or the first one only and the conflict is counted
 *   ([OnConflict.TAKE_FIRST]);
 * - an item removed by one version is removed, unless the other one rewrote it;
 * - an item added by a version is added, once if both added the same;
 * - a subtask follows its task; a task removed by one version stays if the other one gave it a
 *   subtask or rewrote one;
 * - the order of the tasks, and of the subtasks in each task, is merged by [mergeOrder].
 */
internal fun mergeItems(
    base: List<NoteItem>?,
    first: List<NoteItem>,
    second: List<NoteItem>,
    onConflict: OnConflict,
): ItemsMerge {
    val o = Version(base.orEmpty().normalized())
    val a = Version(first.normalized())
    val b = Version(second.normalized())
    val hasBase = base != null

    // Identities: the index in the base for its items, then one for each new item
    for (index in o.items.indices) o.ids[index] = index
    a.identify(o)
    b.identify(o)
    var nextId = o.items.size
    val addedByFirst = ArrayList<Int>()
    for (index in a.items.indices) {
        if (a.ids[index] == NONE) {
            a.ids[index] = nextId++
            addedByFirst.add(index)
        }
    }
    // The same item added by both is one item, also when one of them went on writing it
    val addedBySecond = b.items.indices.filter { b.ids[it] == NONE }
    for (exact in listOf(true, false)) {
        for (index in addedBySecond) {
            if (b.ids[index] != NONE) continue
            val body = b.items[index].body
            val same =
                addedByFirst.firstOrNull {
                    val other = a.items[it].body
                    if (exact) other == body else extends(other, body)
                } ?: continue
            b.ids[index] = a.ids[same]
            addedByFirst.remove(same)
        }
    }
    for (index in addedBySecond) if (b.ids[index] == NONE) b.ids[index] = nextId++
    o.index()
    a.index()
    b.index()

    // Which items stay
    val kept = LinkedHashSet<Int>()
    for (id in 0 until nextId) {
        val inBase = o.item(id)
        val inFirst = a.item(id)
        val inSecond = b.item(id)
        val stays =
            when {
                inFirst != null && inSecond != null -> true
                inFirst != null -> inBase == null || inFirst.body != inBase.body
                inSecond != null -> inBase == null || inSecond.body != inBase.body
                else -> false
            }
        if (stays) kept.add(id)
    }

    // The task of each subtask
    val parents = HashMap<Int, Int>()
    fun parentOf(id: Int): Int {
        val inFirst = a.item(id)
        val inSecond = b.item(id)
        return when {
            inFirst != null && inSecond != null ->
                threeWay(
                    o.parent(id),
                    a.parent(id)!!,
                    b.parent(id)!!,
                    hasBase && o.item(id) != null,
                )
            inFirst != null -> a.parent(id)!!
            else -> b.parent(id)!!
        }
    }
    val toVisit = ArrayDeque(kept)
    while (toVisit.isNotEmpty()) {
        val id = toVisit.removeFirst()
        val parent = parentOf(id)
        parents[id] = parent
        // A subtask that stays keeps its task
        if (parent != NONE && kept.add(parent)) toVisit.add(parent)
    }
    // Two items made each the subtask of the other: the first one stays a task
    for (id in kept) {
        val seen = HashSet<Int>()
        var current = id
        while (current != NONE && seen.add(current)) current = parents.getValue(current)
        if (current != NONE) parents[id] = NONE
    }

    // The items themselves
    var conflicts = 0
    val merged = HashMap<Int, NoteItem>()
    val twins = HashMap<Int, NoteItem>()
    for (id in kept) {
        val inBase = o.item(id)
        val inFirst = a.item(id)
        val inSecond = b.item(id)
        if (inFirst == null || inSecond == null) {
            merged[id] = (inFirst ?: inSecond)!!
            continue
        }
        val known = hasBase && inBase != null
        var body = inFirst.body
        if (inFirst.body != inSecond.body) {
            val text =
                mergeText(
                    inBase?.body.takeIf { known },
                    inFirst.body,
                    inSecond.body,
                    OnConflict.TAKE_FIRST,
                )
            if (text.conflicts == 0) {
                body = text.text
            } else {
                // Two versions of the item, each one as it is in its version. A text that holds
                // the other one, or a list that has both items already, is the result of an
                // earlier merge of the two: it stays as it is.
                when {
                    inSecond.body in inFirst.body -> merged[id] = inFirst
                    inFirst.body in inSecond.body -> merged[id] = inSecond
                    a.items.any { it !== inFirst && it.body == inSecond.body } ->
                        merged[id] = inFirst
                    b.items.any { it !== inSecond && it.body == inFirst.body } ->
                        merged[id] = inSecond
                    else -> {
                        conflicts++
                        merged[id] = inFirst
                        if (onConflict == OnConflict.KEEP_BOTH) twins[id] = inSecond
                    }
                }
                continue
            }
        }
        val checked = threeWay(inBase?.checked, inFirst.checked, inSecond.checked, known)
        val checkedTimestamp =
            when {
                !checked -> null
                inFirst.checked && inSecond.checked ->
                    threeWay(
                        inBase?.checkedTimestamp,
                        inFirst.checkedTimestamp,
                        inSecond.checkedTimestamp,
                        known && inBase!!.checked,
                    ) { x, y ->
                        if (x == null || y == null) x ?: y else maxOf(x, y)
                    }
                inFirst.checked -> inFirst.checkedTimestamp
                else -> inSecond.checkedTimestamp
            }
        merged[id] =
            NoteItem(
                body = body,
                checked = checked,
                checkedTimestamp = checkedTimestamp,
                collapsed =
                    threeWay(inBase?.collapsed, inFirst.collapsed, inSecond.collapsed, known),
                startedTimestamp =
                    threeWay(
                        inBase?.startedTimestamp,
                        inFirst.startedTimestamp,
                        inSecond.startedTimestamp,
                        known,
                    ) { x, y ->
                        if (x == null || y == null) x ?: y else minOf(x, y)
                    },
            )
    }

    // The order: the tasks, then the subtasks of each task
    fun children(version: Version, parent: Int): List<Int> =
        version.children(parent).filter { it in kept && parents[it] == parent }
    fun order(parent: Int): List<Int> {
        val members = kept.filterTo(LinkedHashSet()) { parents[it] == parent }
        if (members.isEmpty()) return emptyList()
        val inBase = if (hasBase) children(o, parent) else null
        return mergeOrder(inBase, children(a, parent), children(b, parent), members)
    }
    val items = ArrayList<NoteItem>()
    fun addSubtask(id: Int) {
        items.add(merged.getValue(id).copy(isChild = true, collapsed = false))
        twins[id]?.let { items.add(it.copy(isChild = true, collapsed = false)) }
        // A subtask of a subtask (an item added to a task that became a subtask): of the task
        order(id).forEach { addSubtask(it) }
    }
    for (id in order(NONE)) {
        val task = merged.getValue(id)
        val start = items.size
        items.add(task.copy(isChild = false))
        order(id).forEach { addSubtask(it) }
        // A checked task has only checked subtasks: one added unchecked to it unchecks it, back
        // to not started
        if (task.checked && (start + 1 until items.size).any { !items[it].checked }) {
            items[start] =
                items[start].copy(checked = false, checkedTimestamp = null, startedTimestamp = null)
        }
        twins[id]?.let { items.add(it.copy(isChild = false, collapsed = false)) }
    }
    return ItemsMerge(items, conflicts)
}

/** [first] if it is what [second] is too, else the one that is not what [base] was. */
internal fun <T> threeWay(
    base: T?,
    first: T,
    second: T,
    hasBase: Boolean,
    conflict: (T, T) -> T = { x, _ -> x },
): T =
    when {
        first == second -> first
        hasBase && first == base -> second
        hasBase && second == base -> first
        else -> conflict(first, second)
    }

/** The items of a version of a list, and the identity given to each. */
private class Version(val items: List<NoteItem>) {
    val ids = IntArray(items.size) { NONE }
    private val indexes = HashMap<Int, Int>()

    /** To call once [ids] are given. */
    fun index() {
        for (index in items.indices) indexes[ids[index]] = index
    }

    fun item(id: Int): NoteItem? = indexes[id]?.let { items[it] }

    /** The identity of the task of the item [id], [NONE] for a task, `null` if not in the list. */
    fun parent(id: Int): Int? {
        var index = indexes[id] ?: return null
        if (!items[index].isChild) return NONE
        while (index > 0 && items[index].isChild) index--
        return ids[index]
    }

    /** The subtasks of the task [parent] in order, the tasks for [NONE]. */
    fun children(parent: Int): List<Int> {
        if (parent == NONE) return items.indices.filter { !items[it].isChild }.map { ids[it] }
        val start = indexes[parent] ?: return emptyList()
        if (items[start].isChild) return emptyList()
        val children = ArrayList<Int>()
        var index = start + 1
        while (index < items.size && items[index].isChild) children.add(ids[index++])
        return children
    }

    /** Gives each item the identity of the item of [base] it is, [NONE] to the new ones. */
    fun identify(base: Version) {
        val taken = BooleanArray(base.items.size)
        // In place, text unchanged
        val inPlace = diff(base.items.map { it.body }, items.map { it.body })
        val baseOf = IntArray(items.size) { NONE }
        for (baseIndex in inPlace.indices) {
            if (inPlace[baseIndex] >= 0) {
                baseOf[inPlace[baseIndex]] = baseIndex
                taken[baseIndex] = true
            }
        }
        for (index in items.indices) ids[index] = baseOf[index]
        // Moved, text unchanged
        val free = HashMap<String, ArrayDeque<Int>>()
        for (baseIndex in base.items.indices) {
            if (!taken[baseIndex]) {
                free.getOrPut(base.items[baseIndex].body) { ArrayDeque() }.add(baseIndex)
            }
        }
        for (index in items.indices) {
            if (ids[index] != NONE) continue
            val baseIndex = free[items[index].body]?.removeFirstOrNull() ?: continue
            ids[index] = baseIndex
            taken[baseIndex] = true
        }
        // Text written further, wherever the item is: an item whose text starts or ends with the
        // text of one of the base, or the other way round
        for (index in items.indices) {
            if (ids[index] != NONE) continue
            val baseIndex =
                base.items.indices.firstOrNull {
                    !taken[it] && extends(base.items[it].body, items[index].body)
                } ?: continue
            ids[index] = baseIndex
            taken[baseIndex] = true
        }
        // Text changed otherwise: an item that is still where one of the base was, between the
        // same items, and whose text is close to its text
        var cursor = 0
        for (index in items.indices) {
            if (baseOf[index] != NONE) {
                cursor = baseOf[index] + 1
                continue
            }
            if (ids[index] != NONE) continue
            var before = base.items.size
            for (next in index + 1 until items.size) {
                if (baseOf[next] != NONE) {
                    before = baseOf[next]
                    break
                }
            }
            for (baseIndex in cursor until before) {
                if (!taken[baseIndex] && similar(base.items[baseIndex].body, items[index].body)) {
                    ids[index] = baseIndex
                    taken[baseIndex] = true
                    cursor = baseIndex + 1
                    break
                }
            }
        }
    }
}

/** Whether one of the texts starts or ends with the other one: the same text, written further. */
private fun extends(old: String, new: String): Boolean {
    val before = old.trim()
    val after = new.trim()
    return before.isNotEmpty() &&
        after.isNotEmpty() &&
        (after.startsWith(before) ||
            after.endsWith(before) ||
            before.startsWith(after) ||
            before.endsWith(after))
}
