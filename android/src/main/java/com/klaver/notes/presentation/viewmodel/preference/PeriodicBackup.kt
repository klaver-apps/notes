package com.klaver.notes.presentation.viewmodel.preference

import android.content.SharedPreferences
import android.content.SharedPreferences.Editor
import com.klaver.notes.presentation.viewmodel.preference.PeriodicBackup.Companion.boundMaxBackups
import com.klaver.notes.presentation.viewmodel.preference.PeriodicBackup.Companion.boundPeriodInDays

class PeriodicBackupsPreference(sharedPreferences: SharedPreferences) :
    BasePreference<PeriodicBackup>(sharedPreferences, PeriodicBackup()) {

    override fun getValue(sharedPreferences: SharedPreferences): PeriodicBackup {
        // Out of the bounds only when imported by an older version
        val periodInDays =
            sharedPreferences.getInt(BACKUP_PERIOD_DAYS_KEY, defaultValue.periodInDays)
        val maxBackups = sharedPreferences.getInt(BACKUP_MAX_KEY, defaultValue.maxBackups)
        return PeriodicBackup(boundPeriodInDays(periodInDays), boundMaxBackups(maxBackups))
    }

    override val storedTypes
        get() = mapOf(BACKUP_PERIOD_DAYS_KEY to StoredType.INT, BACKUP_MAX_KEY to StoredType.INT)

    override fun bound(key: String, value: Any): Any =
        when (key) {
            BACKUP_PERIOD_DAYS_KEY -> boundPeriodInDays(value as Int)
            BACKUP_MAX_KEY -> boundMaxBackups(value as Int)
            else -> value
        }

    override fun Editor.put(value: PeriodicBackup) {
        putInt(BACKUP_PERIOD_DAYS_KEY, value.periodInDays)
        putInt(BACKUP_MAX_KEY, value.maxBackups)
    }

    companion object {
        const val BACKUP_PERIOD_DAYS_KEY = "autoBackupPeriodDays"
        const val BACKUP_MAX_KEY = "maxBackups"
    }
}

data class PeriodicBackup(val periodInDays: Int = 1, val maxBackups: Int = 3) {
    companion object {

        const val BACKUP_PERIOD_DAYS_MIN = 1
        const val BACKUP_PERIOD_DAYS_MAX = 31

        const val BACKUP_MAX_MIN = 1
        const val BACKUP_MAX_MAX = 10

        /** 0 (or less) disables the periodic backups. */
        fun boundPeriodInDays(periodInDays: Int) =
            if (periodInDays < BACKUP_PERIOD_DAYS_MIN) 0
            else periodInDays.coerceAtMost(BACKUP_PERIOD_DAYS_MAX)

        /**
         * Never less than 1: the rotation would delete every backup, the one it has just written
         * included (0), or fail (less than 0).
         */
        fun boundMaxBackups(maxBackups: Int) = maxBackups.coerceIn(BACKUP_MAX_MIN, BACKUP_MAX_MAX)
    }
}
