package com.klaver.notes.shared.merge

import com.klaver.notes.shared.sync.SyncLabel

/**
 * The labels of a device as it sends them ([com.klaver.notes.shared.sync.SyncLabels]).
 *
 * @property deleted the identities of the labels it deleted
 */
data class LabelSet(val labels: List<SyncLabel>, val deleted: Set<String> = emptySet())

/**
 * The result of [mergeLabels].
 *
 * To apply on a device, in one transaction: rename the labels in its notes ([localRenames]), then
 * make its labels those of [labels] (text, order and identity; a label of the device whose identity
 * is not in [labels] any more is removed).
 *
 * @property labels the labels after the merge, the same on both devices; to keep as the base of the
 *   next merge with this device
 * @property localRenames for the notes of this device: the text of a label that changes, to its new
 *   text, or to `null` if the label is gone. All at once: two labels can swap their texts
 * @property remoteRenames same for the notes of the other device, those it sends in this session:
 *   to apply to them before they are merged or written
 *   ([com.klaver.notes.shared.model.withLabelsRenamed])
 * @property baseRenames same for the notes kept as bases for this device
 * @property changesLocal whether [labels] is not what this device has
 * @property changesRemote whether [labels] is not what the other device has: if it doesn't merge
 *   the labels itself, it must get them
 */
data class LabelMerge(
    val labels: List<SyncLabel>,
    val localRenames: Map<String, String?>,
    val remoteRenames: Map<String, String?>,
    val baseRenames: Map<String, String?>,
    val changesLocal: Boolean,
    val changesRemote: Boolean,
)

/**
 * Merges the labels of two devices. A label is followed by its identity, its text can change:
 * - a label **renamed** on one device is renamed on the other (and in its notes); renamed on both,
 *   it takes one of the two texts, the same on both devices (the first in alphabetical order: the
 *   labels have no date);
 * - a label **deleted** on one device is deleted on the other, even renamed there;
 * - a label **created** on one device is created on the other;
 * - two labels that end up with **the same text** (created on each device, or one renamed to the
 *   text of another) become one label, with one identity: the one both devices knew, else the first
 *   in alphabetical order.
 *
 * The result is the same whichever device computes it.
 *
 * @param base [LabelMerge.labels] of the last merge with this device, `null` the first time (or if
 *   the database of one of the devices was made anew)
 */
fun mergeLabels(base: List<SyncLabel>?, local: LabelSet, remote: LabelSet): LabelMerge {
    val inBase = base.orEmpty().associateBy { it.id }
    val inLocal = local.labels.associateBy { it.id }
    val inRemote = remote.labels.associateBy { it.id }

    // Each label by its identity
    val merged = LinkedHashMap<String, SyncLabel>()
    for (id in (inBase.keys + inLocal.keys + inRemote.keys).sorted()) {
        val o = inBase[id]
        val l = inLocal[id]
        val r = inRemote[id]
        val label =
            when {
                l != null && r != null ->
                    SyncLabel(
                        id,
                        threeWay(o?.value, l.value, r.value, o != null) { x, y -> minOf(x, y) },
                        threeWay(o?.order, l.order, r.order, o != null) { x, y -> maxOf(x, y) },
                    )
                // Deleted on the other device, or new on this one
                l != null -> l.takeUnless { o != null || id in remote.deleted }
                r != null -> r.takeUnless { o != null || id in local.deleted }
                else -> null
            }
        if (label != null) merged[id] = label
    }

    // Labels of the same text are one label
    val replacedBy = HashMap<String, String>()
    val labels = ArrayList<SyncLabel>()
    for ((_, same) in merged.values.groupBy { it.value }) {
        val kept = same.minWith(compareBy({ it.id !in inBase }, { it.id }))
        for (label in same) if (label.id != kept.id) replacedBy[label.id] = kept.id
        labels.add(kept.copy(order = same.maxOf { it.order }))
    }
    labels.sortWith(compareByDescending<SyncLabel> { it.order }.thenBy { it.value })

    val texts = labels.associate { it.id to it.value }
    fun renames(of: Collection<SyncLabel>): Map<String, String?> {
        val renames = LinkedHashMap<String, String?>()
        for (label in of) {
            val text = texts[replacedBy[label.id] ?: label.id]
            if (text != label.value) renames[label.value] = text
        }
        return renames
    }
    fun differs(from: Collection<SyncLabel>) = from.toSet() != labels.toSet()
    return LabelMerge(
        labels = labels,
        localRenames = renames(local.labels),
        remoteRenames = renames(remote.labels),
        baseRenames = renames(base.orEmpty()),
        changesLocal = differs(local.labels),
        changesRemote = differs(remote.labels),
    )
}
