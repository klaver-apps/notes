package com.klaver.notes.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.room.Database
import androidx.room.DatabaseConfiguration
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteDatabase
import com.klaver.notes.NotesApplication.Companion.isTestRunner
import com.klaver.notes.data.dao.BaseNoteDao
import com.klaver.notes.data.dao.CommonDao
import com.klaver.notes.data.dao.LabelDao
import com.klaver.notes.data.model.BaseNote
import com.klaver.notes.data.model.Converters
import com.klaver.notes.data.model.Label
import com.klaver.notes.data.sync.AttachmentHash
import com.klaver.notes.data.sync.DeletedLabel
import com.klaver.notes.data.sync.DeletedNote
import com.klaver.notes.data.sync.LabelSync
import com.klaver.notes.data.sync.NoteSync
import com.klaver.notes.data.sync.PageTextIndex
import com.klaver.notes.data.sync.PendingAttachment
import com.klaver.notes.data.sync.SyncDao
import com.klaver.notes.data.sync.SyncDevice
import com.klaver.notes.data.sync.SyncNoteBase
import com.klaver.notes.data.sync.SyncState
import com.klaver.notes.data.sync.SyncTracking
import com.klaver.notes.presentation.viewmodel.preference.BiometricLock
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.utils.getExternalMediaDirectory
import com.klaver.notes.utils.log
import com.klaver.notes.utils.security.getInitializedCipherForDecryption
import com.klaver.notes.utils.security.isEncryptedDatabase
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@TypeConverters(Converters::class)
@Database(
    entities =
        [
            BaseNote::class,
            Label::class,
            NoteSync::class,
            DeletedNote::class,
            LabelSync::class,
            DeletedLabel::class,
            SyncState::class,
            AttachmentHash::class,
            SyncDevice::class,
            SyncNoteBase::class,
            PendingAttachment::class,
            PageTextIndex::class,
        ],
    version = 16,
)
abstract class NotesDatabase : RoomDatabase() {

    abstract fun getLabelDao(): LabelDao

    abstract fun getCommonDao(): CommonDao

    abstract fun getBaseNoteDao(): BaseNoteDao

    abstract fun getSyncDao(): SyncDao

    /**
     * Every database of the app tracks its changes ([SyncTracking]), however it is built (the app,
     * a test with its own builder): the tracking is installed when the database is opened.
     */
    // DatabaseConfiguration.copy is restricted to the library, and the only way to add a callback
    // to a database whatever its builder
    @SuppressLint("RestrictedApi")
    override fun init(configuration: DatabaseConfiguration) {
        super.init(
            configuration.copy(
                callbacks = configuration.callbacks.orEmpty() + SyncTracking.callback
            )
        )
    }

    fun checkpoint() {
        getBaseNoteDao().query(SimpleSQLiteQuery("pragma wal_checkpoint(FULL)"))
    }

    fun ping() = getBaseNoteDao().query(SimpleSQLiteQuery("SELECT 1")) == 1

    companion object {

        const val DATABASE_NAME = "NotallyDatabase"

        val instance: StateFlow<NotesDatabase?>
            field = MutableStateFlow(null)
        @Volatile private var replacementInProgress = false

        fun getCurrentDatabaseFile(context: ContextWrapper): File {
            return if (NotesPreferences.getInstance(context).dataInPublicFolder.value) {
                getExternalDatabaseFile(context)
            } else {
                getInternalDatabaseFile(context)
            }
        }

        fun getCurrentDatabaseFiles(context: ContextWrapper): List<File> {
            return if (NotesPreferences.getInstance(context).dataInPublicFolder.value) {
                getExternalDatabaseFiles(context)
            } else {
                getInternalDatabaseFiles(context)
            }
        }

        fun getExternalDatabaseFile(context: ContextWrapper): File {
            return File(context.getExternalMediaDirectory(), DATABASE_NAME)
        }

        fun getExternalDatabaseFiles(context: ContextWrapper): List<File> {
            val directory = context.getExternalMediaDirectory()
            return listOf(
                    File(directory, DATABASE_NAME),
                    File(directory, "$DATABASE_NAME-shm"),
                    File(directory, "$DATABASE_NAME-wal"),
                    File(directory, "$DATABASE_NAME-journal"),
                )
                .filter { it.exists() }
        }

        fun getInternalDatabaseFile(context: Context): File {
            return context.getDatabasePath(DATABASE_NAME)
        }

        fun getInternalDatabaseFiles(context: ContextWrapper): List<File> {
            val directory = context.getDatabasePath(DATABASE_NAME).parentFile
            return listOf(
                    File(directory, DATABASE_NAME),
                    File(directory, "$DATABASE_NAME-shm"),
                    File(directory, "$DATABASE_NAME-wal"),
                )
                .filter { it.exists() }
        }

        private fun getCurrentDatabaseName(
            context: ContextWrapper,
            dataInPublicFolder: Boolean,
        ): String {
            return if (dataInPublicFolder) {
                getExternalDatabaseFile(context).absolutePath
            } else {
                DATABASE_NAME
            }
        }

        fun getDatabase(context: ContextWrapper): StateFlow<NotesDatabase?> {
            if (instance.value == null && !replacementInProgress) {
                synchronized(this) {
                    if (instance.value == null) {
                        if (isTestRunner()) {
                            instance.value = getTestDatabase(context)
                        } else {
                            val preferences = NotesPreferences.getInstance(context)
                            removeLeftoverCopies(context, preferences)
                            instance.value = createInstance(context, preferences)
                        }
                    }
                }
            }
            return instance
        }

        /**
         * Deletes the working copies of the database that an operation leaves when the app is
         * killed during it: the copies of the cache (encryption, decryption, backups, import), many
         * of them plain copies of every note even when the database is encrypted, and the
         * replacement written next to the database. Called before the database is first opened, and
         * at the end of the encryption flows.
         *
         * Only when the database is usable (see [isUsableDatabase]): else a copy may be the only
         * version of the notes left, and they are all kept.
         *
         * @param suffixes at the end of a flow, only the copies of the cache whose name ends with
         *   one of these suffixes (those of the flow, see
         *   [com.klaver.notes.utils.backup.copyDatabase]): the copy of a backup or of an export
         *   running at the same time must be kept. `null` (start of the app, no operation running
         *   yet) for every copy.
         */
        fun removeLeftoverCopies(
            context: ContextWrapper,
            preferences: NotesPreferences,
            suffixes: Collection<String>? = null,
        ) {
            try {
                val databaseFiles =
                    listOfNotNull(
                        getInternalDatabaseFile(context),
                        try {
                            getExternalDatabaseFile(context)
                        } catch (_: IllegalArgumentException) {
                            null // No public folder
                        },
                    )
                val leftovers =
                    context.cacheDir
                        .listFiles { file ->
                            file.isFile &&
                                // The temporary files of SQLCipherUtils (encrypt, decrypt in
                                // place), only used by the encryption flows: plain copies for some
                                (file.name.startsWith(SQLCIPHER_UTILS_TEMP_PREFIX) ||
                                    (file.name.startsWith(DATABASE_NAME) &&
                                        (suffixes == null ||
                                            suffixes.any { file.name.endsWith(it) })))
                        }
                        .orEmpty()
                        .toList() +
                        databaseFiles
                            .map { File(it.parentFile, "${it.name}$REPLACEMENT_SUFFIX") }
                            .filter { it.exists() }
                if (leftovers.isEmpty()) {
                    return
                }
                if (!isUsableDatabase(context, preferences, getCurrentDatabaseFile(context))) {
                    context.log(
                        DATABASE_NAME,
                        "Database not usable, keeping the copies ${leftovers.map { it.name }}",
                    )
                    return
                }
                leftovers.forEach { file ->
                    context.log(DATABASE_NAME, "Deleting the leftover copy '${file.name}'")
                    file.delete()
                }
            } catch (e: Exception) {
                // Never prevents the database from opening
                context.log(DATABASE_NAME, "Removing leftover copies failed", throwable = e)
            }
        }

        /**
         * Whether [file] holds the notes: an encrypted database with the keys to open it, or a
         * plain database that opens.
         */
        private fun isUsableDatabase(
            context: ContextWrapper,
            preferences: NotesPreferences,
            file: File,
        ): Boolean {
            if (!file.isFile) return false
            return if (file.isEncryptedDatabase(context)) {
                (preferences.iv.value != null &&
                    preferences.databaseEncryptionKey.value.isNotEmpty()) ||
                    preferences.fallbackDatabaseEncryptionKey.value?.isNotEmpty() == true
            } else {
                try {
                    SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
                        .use { db ->
                            db.rawQuery("SELECT COUNT(*) FROM sqlite_master", null).use {
                                it.moveToFirst()
                            }
                        }
                } catch (_: SQLiteException) {
                    false
                }
            }
        }

        /** Suffix of the copy written next to the database before it is replaced. */
        const val REPLACEMENT_SUFFIX = "-replacement"

        fun clearInstance() {
            synchronized(this) {
                instance.value?.let { database ->
                    instance.value = null
                    if (database.isOpen) {
                        database.close()
                    }
                }
            }
        }

        /** See [com.klaver.notes.utils.security.SQLCipherUtils.encrypt]. */
        private const val SQLCIPHER_UTILS_TEMP_PREFIX = "sqlcipherutils"

        fun startReplacement() {
            replacementInProgress = true
        }

        fun endReplacement() {
            replacementInProgress = false
        }

        fun isBeingReplaced() = replacementInProgress

        private var testInstance: NotesDatabase? = null

        private fun getTestDatabase(context: ContextWrapper): NotesDatabase {
            // (closed by a test that cleared the instance an editor had taken, [clearInstance]:
            // made again, or every test after it failed with "Database is closed")
            return testInstance?.takeIf { it.isOpen }
                ?: synchronized(this) {
                    testInstance?.takeIf { it.isOpen }
                        ?: Room.inMemoryDatabaseBuilder(context, NotesDatabase::class.java)
                            .openHelperFactory(TextBindingOpenHelperFactory())
                            .allowMainThreadQueries()
                            .build()
                            .also { database ->
                                // Opened at once: a Room database is not open before its first
                                // query, and one taken by the app but not used yet was made
                                // again, the app and the test then each having their own (21b)
                                database.openHelper.writableDatabase
                                testInstance = database
                            }
                }
        }

        fun getFreshDatabase(
            context: ContextWrapper,
            dataInPublic: Boolean,
            biometricLock: BiometricLock,
        ): NotesDatabase {
            return if (isTestRunner()) {
                getTestDatabase(context)
            } else {
                createInstance(
                    context,
                    NotesPreferences.getInstance(context),
                    dataInPublic = dataInPublic,
                    biometricLock = biometricLock,
                )
            }
        }

        private fun createInstance(
            context: ContextWrapper,
            preferences: NotesPreferences,
            dataInPublic: Boolean = preferences.dataInPublicFolder.value,
            biometricLock: BiometricLock = preferences.biometricLock.value,
        ): NotesDatabase {
            Log.d(
                DATABASE_NAME,
                "Creating database instance with dataInPublic: '$dataInPublic' and biometric lock: '$biometricLock' (experimental encryption: ${preferences.biometricLockEncryptsDb.value})",
            )
            clearInstance()
            val instanceBuilder =
                builder(context, dataInPublic)
                    .openHelperFactory(BackupOpenHelperFactory(context))
                    .setupEncryption(context, preferences, biometricLock)
            return instanceBuilder.build()
        }

        internal fun builder(
            context: ContextWrapper,
            dataInPublic: Boolean,
        ): Builder<NotesDatabase> =
            Room.databaseBuilder(
                    context,
                    NotesDatabase::class.java,
                    getCurrentDatabaseName(context, dataInPublic),
                )
                // The oldest database the app updates is the version 15 (the one of the oldest
                // version installed, 22b of archive/document-scanning): the migrations of before
                // are
                // gone. An older one fails to open, saying which migration is missing, and is kept
                // as it is: never a destructive migration
                .addMigrations(Migration16)

        @VisibleForTesting
        internal fun Builder<NotesDatabase>.setupEncryption(
            context: ContextWrapper,
            preferences: NotesPreferences,
            biometricLock: BiometricLock = preferences.biometricLock.value,
        ): Builder<NotesDatabase> {
            return this.apply {
                if (shouldDecrypt(context, preferences, biometricLock)) {
                    initializeDecryption(context, preferences, this)
                }
            }
        }

        /**
         * Whether the database must be opened decrypted. The state of its file decides, not the
         * preferences: the app can be killed while the database is encrypted or decrypted, before
         * the preferences are saved. An encrypted database opened as a plain one would be seen as
         * corrupted, and deleted. The preferences are repaired to match the file.
         */
        @VisibleForTesting
        internal fun shouldDecrypt(
            context: ContextWrapper,
            preferences: NotesPreferences,
            biometricLock: BiometricLock = preferences.biometricLock.value,
        ): Boolean {
            val encrypted = getCurrentDatabaseFile(context).isEncryptedDatabase(context)
            val saidEncrypted = preferences.biometricLockEncryptsDb.value
            val hasKey =
                preferences.iv.value != null && preferences.databaseEncryptionKey.value.isNotEmpty()
            return when {
                encrypted &&
                    (saidEncrypted || biometricLock == BiometricLock.ENABLED || hasKey) -> {
                    if (!saidEncrypted) {
                        context.log(
                            DATABASE_NAME,
                            "Database is encrypted, its encryption was interrupted: enabling encryption",
                        )
                        preferences.biometricLockEncryptsDb.save(true)
                        preferences.biometricLock.save(BiometricLock.ENABLED)
                    }
                    true
                }
                !encrypted && saidEncrypted -> {
                    context.log(
                        DATABASE_NAME,
                        "Database is not encrypted even though biometric lock is enabled, disabling biometric lock",
                    )
                    preferences.biometricLock.save(BiometricLock.DISABLED)
                    preferences.biometricLockEncryptsDb.save(false)
                    false
                }
                else -> false
            }
        }

        private fun initializeDecryption(
            context: ContextWrapper,
            preferences: NotesPreferences,
            instanceBuilder: Builder<NotesDatabase>,
        ) {
            System.loadLibrary("sqlcipher")
            val initializationVector =
                requireNotNull(preferences.iv.value) {
                    "IV cannot be null when initializing database decryption"
                }
            val cipher = getInitializedCipherForDecryption(iv = initializationVector)
            val encryptedPassphrase = preferences.databaseEncryptionKey.value
            val passphrase = cipher.doFinal(encryptedPassphrase)
            val factory = BackupOpenHelperFactory(context, SupportOpenHelperFactory(passphrase))
            instanceBuilder.openHelperFactory(factory)
        }

        fun postNewInstance(
            context: ContextWrapper,
            dataInPublic: Boolean? = null,
            biometricLock: BiometricLock? = null,
        ) {
            val preferences = NotesPreferences.getInstance(context)
            val notesDatabase =
                getFreshDatabase(
                    context,
                    dataInPublic ?: preferences.dataInPublicFolder.value,
                    biometricLock ?: preferences.biometricLock.value,
                )
            postInstance(notesDatabase)
        }

        fun postInstance(notesDatabase: NotesDatabase) {
            synchronized(this) {
                instance.value = notesDatabase
                replacementInProgress = false
            }
        }

        /**
         * The documents ([BaseNote.pages], none before; [PageTextIndex], empty), and how far this
         * phone sent to each paired device and saw of it ([SyncDevice.sentRevision],
         * [SyncDevice.seenRevision], unknown until the next synchronisation). It only adds: no row
         * of the notes, of the labels or of the devices is written again. A column is only added if
         * missing: run again (the version set back), it keeps what is there. The triggers of the
         * tracking are made again when the database is opened, with the new column of the notes.
         */
        object Migration16 : Migration(15, 16) {

            override fun migrate(db: SupportSQLiteDatabase) {
                db.addColumnIfMissing("BaseNote", "pages", "TEXT NOT NULL DEFAULT '[]'")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `PageTextIndex` (`name` TEXT NOT NULL, `page` INTEGER NOT NULL, `text` TEXT NOT NULL, PRIMARY KEY(`name`, `page`))"
                )
                db.addColumnIfMissing("SyncDevice", "sentRevision", "INTEGER")
                db.addColumnIfMissing("SyncDevice", "seenRevision", "INTEGER")
            }
        }

        private fun SupportSQLiteDatabase.addColumnIfMissing(
            table: String,
            column: String,
            definition: String,
        ) {
            val hasColumn =
                query("PRAGMA table_info(`$table`)").use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    generateSequence { if (cursor.moveToNext()) cursor else null }
                        .any { it.getString(nameIndex) == column }
                }
            if (!hasColumn) execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $definition")
        }
    }
}
