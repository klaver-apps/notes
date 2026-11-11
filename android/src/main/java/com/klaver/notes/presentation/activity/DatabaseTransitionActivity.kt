package com.klaver.notes.presentation.activity

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.klaver.commons.extensions.applyArdoiseThemeOverlays
import com.klaver.notes.NotesApplication
import com.klaver.notes.R
import com.klaver.notes.data.NotesDatabase
import com.klaver.notes.data.NotesDatabase.Companion.DATABASE_NAME
import com.klaver.notes.databinding.ActivityDatabaseTransitionBinding
import com.klaver.notes.presentation.activity.main.MainActivity
import com.klaver.notes.presentation.showToast
import com.klaver.notes.presentation.viewmodel.preference.BiometricLock
import com.klaver.notes.presentation.viewmodel.preference.NotesPreferences
import com.klaver.notes.utils.backup.FILE_TIMESTAMP_FORMAT
import com.klaver.notes.utils.backup.copyDatabase
import com.klaver.notes.utils.copyToLarge
import com.klaver.notes.utils.getExternalBackupsDirectory
import com.klaver.notes.utils.log
import com.klaver.notes.utils.migrateAllAttachments
import com.klaver.notes.utils.renameAtomicallyTo
import com.klaver.notes.utils.security.DecryptionException
import com.klaver.notes.utils.security.EncryptionException
import com.klaver.notes.utils.security.decryptDatabase
import com.klaver.notes.utils.security.encryptDatabase
import com.klaver.notes.utils.security.isEncryptedDatabase
import com.klaver.notes.utils.security.isUnencryptedDatabase
import com.klaver.notes.utils.showErrorDialog
import com.klaver.notes.utils.sync
import java.io.File
import java.util.Date
import javax.crypto.Cipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject

class DatabaseTransitionActivity : AppCompatActivity() {

    private val preferences: NotesPreferences by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Pas de BaseSimpleActivity ici (écran de transition de la base) : surcouches Ardoise à la
        // main
        applyArdoiseThemeOverlays()
        super.onCreate(savedInstanceState)
        WindowCompat.enableEdgeToEdge(window)
        val notesApplication = application as NotesApplication

        val binding = ActivityDatabaseTransitionBinding.inflate(layoutInflater)
        setContentView(binding.root)
        if (savedInstanceState != null) return

        val actionName = intent.getStringExtra(EXTRA_ACTION)
        val action =
            actionName?.let { DatabaseAction.valueOf(it) } ?: DatabaseAction.ENABLE_DATA_IN_PUBLIC

        val enableBiometricLock =
            if (intent.hasExtra(EXTRA_ENABLE_BIOMETRIC_LOCK)) {
                intent.getBooleanExtra(EXTRA_ENABLE_BIOMETRIC_LOCK, false)
            } else {
                action == DatabaseAction.ENABLE_BIOMETRIC_LOCK
            }

        val encryptDatabase =
            if (intent.hasExtra(EXTRA_ENCRYPT_DATABASE)) {
                intent.getBooleanExtra(EXTRA_ENCRYPT_DATABASE, false)
            } else {
                action == DatabaseAction.ENABLE_BIOMETRIC_LOCK
            }

        val cipher = pendingCipher
        pendingCipher = null

        val messageResId =
            when (action) {
                DatabaseAction.ENABLE_DATA_IN_PUBLIC -> R.string.moving_database_to_external
                DatabaseAction.DISABLE_DATA_IN_PUBLIC -> R.string.moving_database_to_internal
                DatabaseAction.ENABLE_BIOMETRIC_LOCK,
                DatabaseAction.DISABLE_BIOMETRIC_LOCK -> {
                    if (encryptDatabase) R.string.encrypting_database_biometric
                    else R.string.decrypting_database_biometric
                }
            }
        binding.TransitionText.setText(messageResId)

        lifecycleScope.launch {
            try {
                when (action) {
                    DatabaseAction.ENABLE_DATA_IN_PUBLIC ->
                        enableDataInPublic(notesApplication, preferences)
                    DatabaseAction.DISABLE_DATA_IN_PUBLIC ->
                        disableDataInPublic(notesApplication, preferences)
                    DatabaseAction.ENABLE_BIOMETRIC_LOCK,
                    DatabaseAction.DISABLE_BIOMETRIC_LOCK -> {
                        if (encryptDatabase) {
                            requireNotNull(cipher) { "Missing cipher for biometric encryption" }
                            enableBiometricsEncryption(notesApplication, preferences, cipher)
                        } else {
                            if (preferences.biometricLockEncryptsDb.value) {
                                disableBiometricsEncryption(
                                    notesApplication,
                                    preferences,
                                    cipher,
                                    keepBiometricLockEnabled = enableBiometricLock,
                                )
                            } else {
                                preferences.biometricLockEncryptsDb.save(false)
                                preferences.biometricLock.save(
                                    if (enableBiometricLock) BiometricLock.ENABLED
                                    else BiometricLock.DISABLED
                                )
                            }
                        }
                        notesApplication.locked.value = false
                        showToast(
                            if (enableBiometricLock && !encryptDatabase)
                                R.string.biometrics_decrypted_success
                            else if (enableBiometricLock) R.string.biometrics_setup_success
                            else R.string.biometrics_disable_success
                        )
                    }
                }
                launchMainActivity()
            } catch (e: Exception) {
                notesApplication.log(TAG, throwable = e)
                when (e) {
                    is EncryptionException -> {
                        val dialog =
                            showErrorDialog(
                                e,
                                R.string.biometrics_setup_failure,
                                getString(R.string.biometrics_setup_failure_encrypt),
                            )
                        dialog?.setOnDismissListener { launchMainActivity() }
                    }
                    is DecryptionException -> {
                        val dialog =
                            showErrorDialog(
                                e,
                                R.string.biometrics_setup_failure,
                                getString(R.string.biometrics_setup_failure_decrypt),
                            )
                        dialog?.setOnDismissListener { launchMainActivity() }
                    }
                    else -> {
                        val dialog =
                            showErrorDialog(
                                e,
                                R.string.error_title,
                                e.message ?: "Database migration failed",
                            )
                        dialog?.setOnDismissListener { launchMainActivity() }
                    }
                }
            }
        }
    }

    private fun launchMainActivity() {
        val intent =
            Intent(this, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_FRAGMENT_TO_OPEN, R.id.Settings)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        startActivity(intent)
        finish()
    }

    companion object {
        private const val TAG = "DatabaseTransitionActivity"
        const val EXTRA_ACTION = "notallyx.intent.extra.DATABASE_ACTION"
        const val EXTRA_ENABLE_BIOMETRIC_LOCK = "notallyx.intent.extra.ENABLE_BIOMETRIC_LOCK"
        const val EXTRA_ENCRYPT_DATABASE = "notallyx.intent.extra.ENCRYPT_DATABASE"
        private var pendingCipher: Cipher? = null

        fun start(
            context: Context,
            enableBiometricLock: Boolean,
            encryptDatabase: Boolean,
            cipher: Cipher? = null,
        ) {
            pendingCipher = cipher
            val action =
                if (enableBiometricLock) DatabaseAction.ENABLE_BIOMETRIC_LOCK
                else DatabaseAction.DISABLE_BIOMETRIC_LOCK
            val intent =
                Intent(context, DatabaseTransitionActivity::class.java).apply {
                    putExtra(EXTRA_ACTION, action.name)
                    putExtra(EXTRA_ENABLE_BIOMETRIC_LOCK, enableBiometricLock)
                    putExtra(EXTRA_ENCRYPT_DATABASE, encryptDatabase)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
            context.startActivity(intent)
        }

        /**
         * Suffixes of the working copies of the encryption flows: at their end, only these are
         * removed, not the copy of a backup running at the same time.
         */
        private const val ENCRYPT_COPY_SUFFIX = "-encrypt"
        private const val ENCRYPT_BACKUP_SUFFIX = "-encrypt-backup"
        private const val DECRYPT_COPY_SUFFIX = "-decrypt"
        private const val DECRYPT_BACKUP_SUFFIX = "-decrypt-backup"
        private val ENCRYPT_SUFFIXES = listOf(ENCRYPT_COPY_SUFFIX, ENCRYPT_BACKUP_SUFFIX)
        private val DECRYPT_SUFFIXES = listOf(DECRYPT_COPY_SUFFIX, DECRYPT_BACKUP_SUFFIX)

        fun start(context: Context, action: DatabaseAction, cipher: Cipher? = null) {
            pendingCipher = cipher
            val intent =
                Intent(context, DatabaseTransitionActivity::class.java).apply {
                    putExtra(EXTRA_ACTION, action.name)
                    if (action == DatabaseAction.ENABLE_BIOMETRIC_LOCK) {
                        putExtra(EXTRA_ENABLE_BIOMETRIC_LOCK, true)
                        putExtra(EXTRA_ENCRYPT_DATABASE, true)
                    } else if (action == DatabaseAction.DISABLE_BIOMETRIC_LOCK) {
                        putExtra(EXTRA_ENABLE_BIOMETRIC_LOCK, false)
                        putExtra(EXTRA_ENCRYPT_DATABASE, false)
                    }
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
            context.startActivity(intent)
        }

        suspend fun enableDataInPublic(
            app: Application,
            preferences: NotesPreferences,
            callback: (() -> Unit)? = null,
        ) {
            val database = NotesDatabase.getDatabase(app)
            withContext(Dispatchers.IO) {
                NotesDatabase.startReplacement()
                try {
                    database.value!!.checkpoint()
                    NotesDatabase.clearInstance()
                    val targetDirectory = NotesDatabase.getExternalDatabaseFile(app).parentFile
                    NotesDatabase.getExternalDatabaseFiles(app).forEach { it.delete() }
                    val internalDatabaseFiles = NotesDatabase.getInternalDatabaseFiles(app)
                    internalDatabaseFiles.forEach {
                        it.copyToLarge(File(targetDirectory, it.name), overwrite = true)
                    }
                    val notesDatabase =
                        NotesDatabase.getFreshDatabase(
                            app,
                            true,
                            preferences.biometricLock.value,
                        )
                    val ping =
                        try {
                            notesDatabase.ping()
                        } catch (e: Exception) {
                            throw RuntimeException(
                                "Moving internal '${internalDatabaseFiles.map { it.name }}' to public '$targetDirectory' folder failed",
                                e,
                            )
                        }
                    if (!ping) {
                        throw RuntimeException(
                            "Moving internal '${internalDatabaseFiles.map { it.name }}' to public '$targetDirectory' folder failed"
                        )
                    }
                    app.migrateAllAttachments(toPrivate = false)
                } catch (e: Exception) {
                    NotesDatabase.postNewInstance(app, dataInPublic = false)
                    throw e
                }
            }
            NotesDatabase.postNewInstance(app, dataInPublic = true)
            preferences.dataInPublicFolder.save(true)
            callback?.invoke()
        }

        suspend fun disableDataInPublic(
            app: Application,
            preferences: NotesPreferences,
            callback: (() -> Unit)? = null,
        ) {
            val database = NotesDatabase.getDatabase(app)
            withContext(Dispatchers.IO) {
                NotesDatabase.startReplacement()
                try {
                    database.value!!.checkpoint()
                    NotesDatabase.clearInstance()
                    val targetDirectory = NotesDatabase.getInternalDatabaseFile(app).parentFile
                    NotesDatabase.getInternalDatabaseFiles(app).forEach { it.delete() }
                    val externalDatabaseFiles = NotesDatabase.getExternalDatabaseFiles(app)
                    externalDatabaseFiles.forEach {
                        it.copyToLarge(File(targetDirectory, it.name), overwrite = true)
                    }
                    val notesDatabase =
                        NotesDatabase.getFreshDatabase(
                            app,
                            false,
                            preferences.biometricLock.value,
                        )
                    val ping =
                        try {
                            notesDatabase.ping()
                        } catch (e: Exception) {
                            throw RuntimeException(
                                "Moving public '${externalDatabaseFiles.map { it.name }}' to internal '$targetDirectory' folder failed",
                                e,
                            )
                        }
                    if (!ping) {
                        throw RuntimeException(
                            "Moving public '${externalDatabaseFiles.map { it.name }}' to internal '$targetDirectory' folder failed"
                        )
                    }
                    app.migrateAllAttachments(toPrivate = true)
                } catch (e: Exception) {
                    NotesDatabase.postNewInstance(app, dataInPublic = true)
                    throw e
                }
            }
            NotesDatabase.postNewInstance(app, dataInPublic = false)
            preferences.dataInPublicFolder.save(false)
            callback?.invoke()
        }

        /**
         * Replaces the current database by [newDatabase] in one step: it is copied next to it,
         * written to the storage, then renamed over it. Killed at any moment, the database is the
         * former one or the new one, whole, never missing. The WAL files of the former one
         * (checkpointed and closed) are deleted first: left, they would be read with the new one.
         */
        private fun replaceDatabase(
            app: Application,
            newDatabase: File,
            deleteSource: Boolean = true,
        ): File {
            val dbFile = NotesDatabase.getCurrentDatabaseFile(app)
            val replacement =
                File(dbFile.parentFile, "${dbFile.name}${NotesDatabase.REPLACEMENT_SUFFIX}")
            newDatabase.copyToLarge(replacement, overwrite = true)
            replacement.sync()
            NotesDatabase.getCurrentDatabaseFiles(app)
                .filter { it != dbFile }
                .forEach { it.delete() }
            replacement.renameAtomicallyTo(dbFile)
            if (deleteSource) {
                newDatabase.delete()
            }
            return dbFile
        }

        suspend fun enableBiometricsEncryption(
            app: Application,
            preferences: NotesPreferences,
            cipher: Cipher,
        ) {
            val passphrase = preferences.databaseEncryptionKey.init(cipher)
            withContext(Dispatchers.IO) {
                preferences.iv.save(cipher.iv)
                val previousFallbackKey = preferences.fallbackDatabaseEncryptionKey.value
                // Before the database is replaced: once encrypted, it opens with these keys even
                // if the app is killed before the end, see NotesDatabase.setupEncryption
                preferences.fallbackDatabaseEncryptionKey.save(passphrase)
                NotesDatabase.startReplacement()
                try {
                    val (_, dbFileCopy) = app.copyDatabase(suffix = ENCRYPT_COPY_SUFFIX)
                    val (_, dbFileBackup) = app.copyDatabase(suffix = ENCRYPT_BACKUP_SUFFIX)
                    NotesDatabase.clearInstance()
                    encryptDatabase(app, dbFileCopy, passphrase)
                    val originalDbFile = replaceDatabase(app, dbFileCopy)
                    if (originalDbFile.isUnencryptedDatabase(app)) {
                        replaceDatabase(app, dbFileBackup, deleteSource = false)
                        val externalBackupFile =
                            File(
                                app.getExternalBackupsDirectory(),
                                "${DATABASE_NAME}_Backup_before_encryption_${FILE_TIMESTAMP_FORMAT.format(
                                    Date()
                                )}",
                            )
                        dbFileBackup.copyToLarge(
                            externalBackupFile,
                            overwrite = true,
                            deleteSourceFile = true,
                        )
                        throw EncryptionException(
                            "Encrypt succeeded but overwritten database is not encrypted, restored unencrypted database and created additional backup at ${externalBackupFile.absolutePath}"
                        )
                    }
                    // A plain copy of the notes: not left in the cache
                    dbFileBackup.delete()
                } catch (e: Exception) {
                    preferences.fallbackDatabaseEncryptionKey.save(previousFallbackKey)
                    NotesDatabase.postNewInstance(app, biometricLock = BiometricLock.DISABLED)
                    NotesDatabase.removeLeftoverCopies(app, preferences, ENCRYPT_SUFFIXES)
                    throw e
                }
                preferences.biometricLock.save(BiometricLock.ENABLED)
                preferences.biometricLockEncryptsDb.save(true)
                // The working copies, plain copies of the notes for some (killed before, they are
                // deleted on the next start)
                NotesDatabase.removeLeftoverCopies(app, preferences, ENCRYPT_SUFFIXES)
            }
            NotesDatabase.postNewInstance(app, biometricLock = BiometricLock.ENABLED)
        }

        suspend fun disableBiometricsEncryption(
            app: Application,
            preferences: NotesPreferences,
            cipher: Cipher? = null,
            keepBiometricLockEnabled: Boolean = false,
            callback: (() -> Unit)? = null,
        ) {
            val targetLockState =
                if (keepBiometricLockEnabled) BiometricLock.ENABLED else BiometricLock.DISABLED
            if (!preferences.biometricLockEncryptsDb.value) {
                NotesDatabase.postNewInstance(app, biometricLock = targetLockState)
                preferences.biometricLock.save(targetLockState)
                preferences.biometricLockEncryptsDb.save(false)
                callback?.invoke()
                return
            }
            val encryptedPassphrase = preferences.databaseEncryptionKey.value
            val passphrase =
                cipher?.doFinal(encryptedPassphrase)
                    ?: preferences.fallbackDatabaseEncryptionKey.value!!
            withContext(Dispatchers.IO) {
                NotesDatabase.startReplacement()
                try {
                    val (_, dbFileCopy) =
                        app.copyDatabase(decrypt = false, suffix = DECRYPT_COPY_SUFFIX)
                    val (_, dbFileBackup) =
                        app.copyDatabase(decrypt = false, suffix = DECRYPT_BACKUP_SUFFIX)
                    NotesDatabase.clearInstance()
                    decryptDatabase(app, dbFileCopy, passphrase)
                    val originalDbFile = replaceDatabase(app, dbFileCopy)
                    if (originalDbFile.isEncryptedDatabase(app)) {
                        replaceDatabase(app, dbFileBackup, deleteSource = false)
                        val externalBackupFile =
                            File(
                                app.getExternalBackupsDirectory(),
                                "${DATABASE_NAME}_Backup_before_decryption_${FILE_TIMESTAMP_FORMAT.format(
                                    Date()
                                )}",
                            )
                        dbFileBackup.copyToLarge(
                            externalBackupFile,
                            overwrite = true,
                            deleteSourceFile = true,
                        )
                        throw DecryptionException(
                            "Decrypt succeeded but overwritten database is still encrypted, restored encrypted database and created additional backup at ${externalBackupFile.absolutePath}"
                        )
                    }
                    dbFileBackup.delete()
                } catch (e: Exception) {
                    NotesDatabase.postNewInstance(app, biometricLock = BiometricLock.ENABLED)
                    NotesDatabase.removeLeftoverCopies(app, preferences, DECRYPT_SUFFIXES)
                    throw e
                }
                preferences.biometricLock.save(targetLockState)
                preferences.biometricLockEncryptsDb.save(false)
                NotesDatabase.removeLeftoverCopies(app, preferences, DECRYPT_SUFFIXES)
            }
            NotesDatabase.postNewInstance(app, biometricLock = targetLockState)
            callback?.invoke()
        }
    }
}

enum class DatabaseAction {
    ENABLE_DATA_IN_PUBLIC,
    DISABLE_DATA_IN_PUBLIC,
    ENABLE_BIOMETRIC_LOCK,
    DISABLE_BIOMETRIC_LOCK,
}
