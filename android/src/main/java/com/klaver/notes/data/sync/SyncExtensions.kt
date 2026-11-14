package com.klaver.notes.data.sync

import androidx.room.withTransaction
import com.klaver.notes.data.NotesDatabase

/**
 * Applies the changes received from the device [origin] (its identity for the synchronisation, any
 * text that is not empty): all of [block] in one transaction, in which every change of a note or of
 * a label, made with any DAO, is stamped as received from [origin] instead of made on this device.
 *
 * Such a change still gets a new revision (a third device gets it too), but
 * [SyncDao.getNoteChangesSince] and the like leave it out when asked for what [origin] doesn't have
 * (`exceptOrigin`): it is not sent back to where it comes from. A change made on this device
 * afterwards is stamped as local again.
 *
 * If [block] throws, nothing is applied.
 */
suspend fun <T> NotesDatabase.applyRemoteChanges(origin: String, block: suspend () -> T): T {
    require(origin.isNotEmpty()) { "The origin of the changes is empty" }
    val dao = getSyncDao()
    return withTransaction {
        dao.setRemoteOrigin(origin)
        try {
            block()
        } finally {
            dao.setRemoteOrigin(null)
        }
    }
}

/**
 * Checks that every note and every label has an identity, that those that are gone left a trace,
 * and that no two notes share a revision, and repairs what is missing ([SyncTracking.heal]).
 * Nothing to repair as long as the triggers of the tracking are in the database, which they always
 * are, but in a database migrated by a version of before the sous-étape 26: its notes of before the
 * tracking all have the same revision, and those that were never sent are sent once each has its
 * own. To call before a synchronisation ([AndroidSyncStore.prepare]).
 */
suspend fun NotesDatabase.repairSyncTracking() {
    withTransaction { SyncTracking.heal(openHelper.writableDatabase) }
}
