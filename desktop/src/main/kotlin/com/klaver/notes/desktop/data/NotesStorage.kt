package com.klaver.notes.desktop.data

import com.klaver.notes.desktop.backup.BackupPasswordStore
import com.klaver.notes.desktop.backup.SealedBackupPassword
import com.klaver.notes.desktop.isDefaultDataDirectory
import com.klaver.notes.desktop.prepareDataDirectory
import com.klaver.notes.shared.transport.IdentityStore
import com.klaver.notes.shared.transport.Pkcs12IdentityStore
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException

/** Another running app uses this data folder already. */
class DataDirectoryInUseException(dataDir: File) :
    IOException("Another instance of the app uses this data folder: ${dataDir.path}")

/**
 * Everything the app keeps in its data folder, opened together: the key ([KeyVault]), the encrypted
 * database ([database]) and the encrypted files of the attachments ([attachments]).
 *
 * ```
 * <data folder>/
 *   key.json       where the key is kept (the wallet of the desktop, or master.key)
 *   master.key     the key, when it is kept in a file (rw-------)
 *   notes.db       the database (+ notes.db-wal, notes.db-shm while it is open)
 *   notes.lock     held while the app runs: one app per data folder
 *   attachments/   the files of the attachments
 *   sync/          identity of this computer and paired devices (sous-étape 05)
 * ```
 *
 * Nothing here is ever deleted because it can't be read: a database that the key doesn't open, or a
 * key that can't be found, is an error told to the caller, and the files stay as they are.
 */
class NotesStorage
private constructor(
    val dataDir: File,
    val database: NotesDatabase,
    val attachments: AttachmentStore,
    private val key: MasterKey,
    /** Where the key of this data folder is kept. */
    val keyPlace: KeyPlace,
    /** Whether the key was made by this opening (first launch with this data folder). */
    val keyCreated: Boolean,
    /** Why the wallet of the desktop was given up for a file when the key was made, if it was. */
    val walletFailure: IOException?,
    /** Whether the key was moved from its file to the wallet at this opening (sous-étape 21). */
    val keyMovedToWallet: Boolean,
    private val lockFile: RandomAccessFile,
    private val lock: FileLock,
) : AutoCloseable {

    /** The text of the pages of the documents, for the search. */
    val pageTexts = PageTexts(database, attachments)

    /** What is written of the pages of the documents. */
    val documents = DocumentPages(database, attachments, pageTexts)

    /**
     * Where the private key of this computer for the synchronisation is kept (`sync/identity.p12`):
     * the file of the sous-étape 05, now closed by a password derived from the key of the data. An
     * identity written before with the fixed password is read and written again with the new one.
     */
    fun identityStore(): IdentityStore =
        Pkcs12IdentityStore(File(dataDir, IDENTITY_FILE), key.identityPassword())

    /**
     * Where the password of the backups is kept (sous-étape 15): a file of the data folder,
     * encrypted with a key derived from the key of the data.
     */
    fun backupPassword(): BackupPasswordStore =
        SealedBackupPassword(File(dataDir, SealedBackupPassword.FILE), key.backupPasswordKey())

    override fun close() {
        try {
            database.close()
        } finally {
            try {
                lock.release()
            } catch (_: IOException) {
                // Released with the file
            }
            lockFile.close()
        }
    }

    companion object {
        const val LOCK_FILE = "notes.lock"
        private const val IDENTITY_FILE = "sync/identity.p12"

        /**
         * Opens the data folder [dataDir], making what is missing (the first time: the key, then an
         * empty database).
         *
         * @param isUserDataDir whether [dataDir] is the data folder of the user and not one given
         *   for a trial: only then is the wallet of the desktop used by default
         * @throws DataDirectoryInUseException if another app has it open
         * @throws KeyUnavailableException if the key can't be had (wallet not opened, key gone)
         * @throws DatabaseUnreadableException if the key doesn't open the database
         * @throws DatabaseTooNewException if a newer version of the app wrote the database
         */
        fun open(
            dataDir: File,
            keyStore: KeyStorePreference = KeyStorePreference.AUTO,
            isUserDataDir: Boolean = isUserDataDirectory(dataDir),
            clock: () -> Long = System::currentTimeMillis,
        ): NotesStorage =
            open(dataDir, clock) { hasData ->
                KeyVault(dataDir, keyStore, isUserDataDir).open(hasData)
            }

        internal fun open(
            dataDir: File,
            clock: () -> Long = System::currentTimeMillis,
            openKey: (hasData: Boolean) -> KeyVault.Opened,
        ): NotesStorage {
            // The user's only (rwx------) when the app makes it; see prepareDataDirectory
            prepareDataDirectory(dataDir)
            val lockFile = RandomAccessFile(File(dataDir, LOCK_FILE), "rw")
            val lock =
                try {
                    lockFile.channel.tryLock()
                } catch (_: OverlappingFileLockException) {
                    // Held by this very process
                    null
                }
            if (lock == null) {
                lockFile.close()
                throw DataDirectoryInUseException(dataDir)
            }
            try {
                val databaseFile = File(dataDir, NotesDatabase.FILE)
                val opened = openKey(databaseFile.isFile && databaseFile.length() > 0)
                val database = NotesDatabase.open(databaseFile, opened.key.databaseKey(), clock)
                val attachments =
                    AttachmentStore(
                        File(dataDir, AttachmentStore.FOLDER),
                        opened.key.attachmentsKey(),
                        database,
                    )
                return NotesStorage(
                    dataDir,
                    database,
                    attachments,
                    opened.key,
                    opened.place,
                    opened.created,
                    opened.walletFailure,
                    opened.movedToWallet,
                    lockFile,
                    lock,
                )
            } catch (e: Throwable) {
                lock.release()
                lockFile.close()
                throw e
            }
        }

        /** The file that marks a data folder as one of a trial ([isTrialDirectory]). */
        const val TRIAL_MARK = ".notes-trial"

        /**
         * Whether [dataDir] is a folder of a trial: it holds the mark [TRIAL_MARK] (written by the
         * option `--trial`, by the scripts and the tests) and is not the folder of the user. Only
         * there does `--control` take the commands of the trials (`data dump`, `pairing open`,
         * `note create`…) and `--sample-data` write its notes.
         *
         * Where the folder is says nothing (sous-étape 23): real notes kept in a folder given by
         * `--data-dir` or `NOTES_DATA_DIR` are the data of a user as much as those of the default
         * folder, and are never open to these commands.
         */
        fun isTrialDirectory(
            dataDir: File,
            environment: Map<String, String> = System.getenv(),
            userHome: String = System.getProperty("user.home"),
        ): Boolean =
            File(dataDir, TRIAL_MARK).isFile && !isUserDataDirectory(dataDir, environment, userHome)

        /**
         * Marks [dataDir] as a folder of a trial (`--trial`): a folder that holds no data yet (it
         * is made if needed), or one marked already. Never the folder of the user, never a folder
         * that already holds a database without the mark: real notes don't become those of a trial.
         *
         * @return `false` if it is refused
         */
        fun markTrialDirectory(
            dataDir: File,
            environment: Map<String, String> = System.getenv(),
            userHome: String = System.getProperty("user.home"),
        ): Boolean {
            if (isUserDataDirectory(dataDir, environment, userHome)) return false
            val mark = File(dataDir, TRIAL_MARK)
            if (mark.isFile) return true
            if (File(dataDir, NotesDatabase.FILE).exists()) return false
            return try {
                prepareDataDirectory(dataDir, environment, userHome)
                mark.writeText(
                    "Dossier d'essai de Notes : les commandes d'essai de --control y sont acceptées.\n"
                )
                true
            } catch (_: IOException) {
                false
            }
        }

        /**
         * Whether [dataDir] is where the app keeps the data of the user when nothing else is asked
         * (`$XDG_DATA_HOME/com.klaver.notes`), as opposed to a folder given by `--data-dir` or
         * `NOTES_DATA_DIR`. Only says where the key is kept by default (the wallet of the desktop
         * for this folder, a file elsewhere: a trial never touches the wallet); what a trial may do
         * is told by [isTrialDirectory].
         */
        fun isUserDataDirectory(
            dataDir: File,
            environment: Map<String, String> = System.getenv(),
            userHome: String = System.getProperty("user.home"),
        ): Boolean = isDefaultDataDirectory(dataDir, environment, userHome)
    }
}
