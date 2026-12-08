package com.klaver.notes.presentation.viewmodel.preference

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.klaver.commons.R as CommonsR
import com.klaver.notes.R
import com.klaver.notes.data.model.Folder
import com.klaver.notes.data.model.Type
import com.klaver.notes.presentation.format
import com.klaver.notes.presentation.view.note.listitem.adapter.CheckedListItemAdapter
import com.klaver.notes.presentation.view.note.listitem.sorting.ListItemCheckedTimestampSortCallback
import com.klaver.notes.presentation.view.note.listitem.sorting.ListItemParentSortCallback
import com.klaver.notes.scancore.ScanQuality
import com.klaver.notes.utils.deserializeEnums
import com.klaver.notes.utils.fromCamelCaseToEnumName
import com.klaver.notes.utils.serializeEnums
import com.klaver.notes.utils.toCamelCase
import com.klaver.notes.utils.toPreservedByteArray
import com.klaver.notes.utils.toPreservedString
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Cipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.scan
import org.json.JSONArray
import org.ocpsoft.prettytime.PrettyTime

/**
 * Every Preference can be observed as a [StateFlow].
 *
 * @param titleResId Optional string resource id, if preference can be set via the UI.
 */
abstract class BasePreference<T>(
    private val sharedPreferences: SharedPreferences,
    val defaultValue: T,
    val titleResId: Int? = null,
) {
    private var dataFlow: MutableStateFlow<T>? = null
    private var isCached = false
    private var cachedValue: T? = null

    val value: T
        get() {
            if (!isCached) {
                cachedValue = readValue()
                isCached = true
            }
            @Suppress("UNCHECKED_CAST")
            return cachedValue as T
        }

    protected abstract fun getValue(sharedPreferences: SharedPreferences): T

    /**
     * The keys of this setting in the [SharedPreferences], with the type each one is stored with:
     * an imported value is converted to it.
     */
    abstract val storedTypes: Map<String, StoredType>

    /**
     * [value] of the key [key] of this setting (converted to its [StoredType]), within the bounds
     * of this setting. An imported file can hold any value (edited by hand, from another app), and
     * a value out of the bounds is never offered by the settings screens.
     */
    open fun bound(key: String, value: Any): Any = value

    /**
     * The stored value, or [defaultValue] if it is stored with another type (imported by an older
     * version): such a value can't be read, and must not make the app fail at every start.
     */
    private fun readValue(): T =
        try {
            getValue(sharedPreferences)
        } catch (e: ClassCastException) {
            Log.w(TAG, "Setting ${storedTypes.keys} of another type, reading its default", e)
            defaultValue
        }

    val flow: StateFlow<T>
        get() {
            if (dataFlow == null) {
                dataFlow = MutableStateFlow(value)
            }
            return dataFlow!!.asStateFlow()
        }

    fun getData(): MutableStateFlow<T> {
        if (dataFlow == null) {
            dataFlow = MutableStateFlow(value)
        }
        return dataFlow!!
    }

    internal fun save(value: T) {
        sharedPreferences.edit(true) { put(value) }
        cachedValue = value
        isCached = true
        getData().value = value
    }

    protected abstract fun SharedPreferences.Editor.put(value: T)

    fun refresh() {
        isCached = false
        cachedValue = null
        getData().value = value
    }

    fun getFreshValue() = readValue()

    private companion object {
        const val TAG = "BasePreference"
    }
}

/** The type a setting is stored with in the [SharedPreferences]. */
enum class StoredType {
    BOOLEAN,
    INT,
    LONG,
    FLOAT,
    STRING,
    STRING_SET;

    /**
     * [value] read from a JSON file of settings, converted to this type, `null` if it can't be
     * without loss: JSON doesn't keep the type of a number (a small Long is read as an Int, an
     * integral Float as an Int), and a file edited by hand can have any value.
     */
    fun convert(value: Any?): Any? =
        when (this) {
            BOOLEAN -> value as? Boolean
            INT ->
                when (value) {
                    is Int -> value
                    is Long -> value.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
                    is Double -> value.takeIf { it == Math.rint(it) && it in INT_RANGE }?.toInt()
                    else -> null
                }
            LONG ->
                when (value) {
                    is Int -> value.toLong()
                    is Long -> value
                    is Double -> value.takeIf { it == Math.rint(it) && it in LONG_RANGE }?.toLong()
                    else -> null
                }
            FLOAT -> (value as? Number)?.toFloat()?.takeIf { it.isFinite() }
            STRING -> value as? String
            STRING_SET ->
                (value as? JSONArray)?.let { array ->
                    (0 until array.length())
                        .map { array.opt(it) }
                        .takeIf { items -> items.all { it is String } }
                        ?.map { it as String }
                        ?.toSet()
                }
        }

    private companion object {
        val INT_RANGE = Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble()
        val LONG_RANGE = -9.2e18..9.2e18
    }
}

/**
 * [read] from these settings, [defaultValue] if the value of [key] is stored with another type
 * (imported by an older version) and can't be read.
 */
inline fun <T> SharedPreferences.readOrDefault(
    key: String,
    defaultValue: T,
    read: SharedPreferences.() -> T,
): T =
    try {
        read()
    } catch (e: ClassCastException) {
        Log.w("BasePreference", "Setting '$key' of another type, reading its default", e)
        defaultValue
    }

fun <T> Flow<T>.withPrevious(): Flow<Pair<T?, T>> {
    return scan<T, Pair<T?, T>?>(null) { prev, current -> Pair(prev?.second, current) }
        .filterNotNull()
}

interface TextProvider {
    fun getText(context: Context): String
}

interface StaticTextProvider : TextProvider {
    val textResId: Int

    override fun getText(context: Context): String {
        return context.getString(textResId)
    }
}

class EnumPreference<T>(
    sharedPreferences: SharedPreferences,
    val key: String,
    defaultValue: T,
    private val enumClass: Class<T>,
    titleResId: Int? = null,
) : BasePreference<T>(sharedPreferences, defaultValue, titleResId)
    where T : Enum<T>, T : TextProvider {

    override fun getValue(sharedPreferences: SharedPreferences): T {
        val storedValue = sharedPreferences.getString(key, null)
        return try {
            storedValue?.let { java.lang.Enum.valueOf(enumClass, it.fromCamelCaseToEnumName()) }
                ?: defaultValue
        } catch (e: IllegalArgumentException) {
            defaultValue
        }
    }

    override val storedTypes
        get() = mapOf(key to StoredType.STRING)

    override fun SharedPreferences.Editor.put(value: T) {
        putString(key, value.name.toCamelCase())
    }
}

class StringSetPreference(
    private val key: String,
    sharedPreferences: SharedPreferences,
    defaultValue: Set<String>,
    titleResId: Int? = null,
) : BasePreference<Set<String>>(sharedPreferences, defaultValue, titleResId) {

    override fun getValue(sharedPreferences: SharedPreferences): Set<String> {
        return sharedPreferences.getStringSet(key, defaultValue)!!
    }

    override val storedTypes
        get() = mapOf(key to StoredType.STRING_SET)

    override fun SharedPreferences.Editor.put(value: Set<String>) {
        putStringSet(key, value)
    }
}

class EnumListPreference<T>(
    val key: String,
    sharedPreferences: SharedPreferences,
    private val enumClass: Class<T>,
    defaultValue: List<T>,
    titleResId: Int? = null,
) : BasePreference<List<T>>(sharedPreferences, defaultValue, titleResId) where T : Enum<T> {

    override fun getValue(sharedPreferences: SharedPreferences): List<T> {
        return sharedPreferences.getString(key, null)?.let { enumClass.deserializeEnums(it) }
            ?: defaultValue
    }

    override val storedTypes
        get() = mapOf(key to StoredType.STRING)

    override fun SharedPreferences.Editor.put(value: List<T>) {
        putString(key, value.serializeEnums())
    }
}

inline fun <reified T> createEnumListPreference(
    sharedPreferences: SharedPreferences,
    key: String,
    defaultValue: List<T>,
    titleResId: Int? = null,
): EnumListPreference<T> where T : Enum<T> {
    return EnumListPreference(key, sharedPreferences, T::class.java, defaultValue, titleResId)
}

inline fun <reified T> createEnumPreference(
    sharedPreferences: SharedPreferences,
    key: String,
    defaultValue: T,
    titleResId: Int? = null,
): EnumPreference<T> where T : Enum<T>, T : TextProvider {
    return EnumPreference(sharedPreferences, key, defaultValue, T::class.java, titleResId)
}

class IntPreference(
    val key: String,
    sharedPreferences: SharedPreferences,
    defaultValue: Int,
    val min: Int,
    val max: Int,
    titleResId: Int? = null,
) : BasePreference<Int>(sharedPreferences, defaultValue, titleResId) {

    override fun getValue(sharedPreferences: SharedPreferences): Int {
        // Out of the bounds only when imported by an older version
        return sharedPreferences.getInt(key, defaultValue).coerceIn(min, max)
    }

    override val storedTypes
        get() = mapOf(key to StoredType.INT)

    override fun bound(key: String, value: Any): Any = (value as Int).coerceIn(min, max)

    override fun SharedPreferences.Editor.put(value: Int) {
        putInt(key, value)
    }
}

class FloatPreference(
    val key: String,
    sharedPreferences: SharedPreferences,
    defaultValue: Float,
    val min: Float,
    val max: Float,
    titleResId: Int? = null,
) : BasePreference<Float>(sharedPreferences, defaultValue, titleResId) {

    override fun getValue(sharedPreferences: SharedPreferences): Float {
        // Out of the bounds only when imported by an older version
        return sharedPreferences.getFloat(key, defaultValue).coerceIn(min, max)
    }

    override val storedTypes
        get() = mapOf(key to StoredType.FLOAT)

    override fun bound(key: String, value: Any): Any = (value as Float).coerceIn(min, max)

    override fun SharedPreferences.Editor.put(value: Float) {
        putFloat(key, value)
    }
}

class LongPreference(val key: String, sharedPreferences: SharedPreferences, defaultValue: Long) :
    BasePreference<Long>(sharedPreferences, defaultValue) {

    override fun getValue(sharedPreferences: SharedPreferences): Long {
        return sharedPreferences.getLong(key, defaultValue)
    }

    override val storedTypes
        get() = mapOf(key to StoredType.LONG)

    override fun SharedPreferences.Editor.put(value: Long) {
        putLong(key, value)
    }
}

class StringPreference(
    private val key: String,
    sharedPreferences: SharedPreferences,
    defaultValue: String,
    titleResId: Int? = null,
) : BasePreference<String>(sharedPreferences, defaultValue, titleResId) {

    override fun getValue(sharedPreferences: SharedPreferences): String {
        return sharedPreferences.getString(key, defaultValue)!!
    }

    override val storedTypes
        get() = mapOf(key to StoredType.STRING)

    override fun SharedPreferences.Editor.put(value: String) {
        putString(key, value)
    }
}

class BooleanPreference(
    val key: String,
    sharedPreferences: SharedPreferences,
    defaultValue: Boolean,
    titleResId: Int? = null,
) : BasePreference<Boolean>(sharedPreferences, defaultValue, titleResId) {

    override fun getValue(sharedPreferences: SharedPreferences): Boolean {
        return sharedPreferences.getBoolean(key, defaultValue)
    }

    override val storedTypes
        get() = mapOf(key to StoredType.BOOLEAN)

    override fun SharedPreferences.Editor.put(value: Boolean) {
        putBoolean(key, value)
    }
}

class ByteArrayPreference(
    val key: String,
    sharedPreferences: SharedPreferences,
    defaultValue: ByteArray?,
    titleResId: Int? = null,
) : BasePreference<ByteArray?>(sharedPreferences, defaultValue, titleResId) {

    override fun getValue(sharedPreferences: SharedPreferences): ByteArray? {
        return sharedPreferences.getString(key, null)?.toPreservedByteArray ?: defaultValue
    }

    override val storedTypes
        get() = mapOf(key to StoredType.STRING)

    override fun SharedPreferences.Editor.put(value: ByteArray?) {
        putString(key, value?.toPreservedString)
    }
}

class EncryptedPassphrasePreference(
    val key: String,
    sharedPreferences: SharedPreferences,
    defaultValue: ByteArray,
    titleResId: Int? = null,
) : BasePreference<ByteArray>(sharedPreferences, defaultValue, titleResId) {

    override fun getValue(sharedPreferences: SharedPreferences): ByteArray {
        return sharedPreferences.getString(key, null)?.toPreservedByteArray ?: defaultValue
    }

    override val storedTypes
        get() = mapOf(key to StoredType.STRING)

    override fun SharedPreferences.Editor.put(value: ByteArray) {
        putString(key, value.toPreservedString)
    }

    fun init(cipher: Cipher): ByteArray {
        val random = SecureRandom.getInstanceStrong()
        val result = ByteArray(64)

        random.nextBytes(result)

        // filter out zero byte values, as SQLCipher does not like them
        while (result.contains(0)) {
            random.nextBytes(result)
        }

        val encryptedPassphrase = cipher.doFinal(result)
        save(encryptedPassphrase)
        return result
    }
}

enum class NotesView(override val textResId: Int) : StaticTextProvider {
    LIST(CommonsR.string.list),
    GRID(CommonsR.string.grid),
}

/**
 * The quality of the export of a document (D31, design M6 B2 and M8 A): Low, Balanced, High, each a
 * [ScanQuality] of the PDF and of the JPEG of its pages. Kept by
 * [NotesPreferences.documentExportQuality] as `low`, `balanced`, `high` (key
 * `documentExportQuality`, the one the PC reads too).
 *
 * @property summaryResId what it is for (dialog M8 A, menu M6 B2)
 * @property bytesPerPage about what a scanned page weighs in a PDF of this quality (measured on the
 *   Pixel 7, sous-étape 15), told by the dialog M8 A
 */
enum class DocumentExportQuality(
    override val textResId: Int,
    val summaryResId: Int,
    val scanQuality: ScanQuality,
    val bytesPerPage: Long,
) : StaticTextProvider {
    LOW(R.string.export_quality_low, R.string.export_quality_low_summary, ScanQuality.LOW, 200_000),
    BALANCED(
        R.string.export_quality_balanced,
        R.string.export_quality_balanced_summary,
        ScanQuality.BALANCED,
        400_000,
    ),
    HIGH(
        R.string.export_quality_high,
        R.string.export_quality_high_summary,
        ScanQuality.HIGH,
        800_000,
    ),
}

class ThreadLocalDateFormat(private val format: String, private val locale: Locale) {
    private val threadLocal =
        object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue(): SimpleDateFormat {
                return SimpleDateFormat(format, locale)
            }
        }

    fun format(date: Date): String {
        return threadLocal.get()!!.format(date)
    }

    fun toPattern(): String {
        return threadLocal.get()!!.toPattern()
    }
}

class ThreadLocalDateInstance(private val style: Int) {
    private val threadLocal =
        object : ThreadLocal<java.text.DateFormat>() {
            override fun initialValue(): java.text.DateFormat {
                return java.text.DateFormat.getDateInstance(style)
            }
        }

    fun format(date: Date): String {
        return threadLocal.get()!!.format(date)
    }
}

private fun oneDayAgo(): Date =
    java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }.time

private val ISO_DATE_FORMAT = ThreadLocalDateFormat("yyyy-MM-dd", Locale.US)
private val MM_DD_YY_FORMAT = ThreadLocalDateFormat("MM/dd/yy", Locale.US)
private val DD_MM_YY_FORMAT = ThreadLocalDateFormat("dd/MM/yy", Locale.UK)
private val DD_MM_YY_FORMAT_GER = ThreadLocalDateFormat("dd.MM.yy", Locale.GERMANY)
private val FULL_FORMAT = ThreadLocalDateInstance(java.text.DateFormat.FULL)
private val MEDIUM_FORMAT = ThreadLocalDateInstance(java.text.DateFormat.MEDIUM)

enum class DateFormat(val format: (Date) -> String, private val textHint: String = "") :
    TextProvider {
    NONE({ "" }),
    FULL(FULL_FORMAT::format),
    RELATIVE({ PrettyTime().format(it) }),
    DD_MM_YY_GER(DD_MM_YY_FORMAT_GER::format, " (${DD_MM_YY_FORMAT_GER.toPattern()})"),
    DD_MM_YY(DD_MM_YY_FORMAT::format, " (${DD_MM_YY_FORMAT.toPattern()})"),
    MM_DD_YY(MM_DD_YY_FORMAT::format, " (${MM_DD_YY_FORMAT.toPattern()})"),
    SHORT_ISO(ISO_DATE_FORMAT::format, " (${ISO_DATE_FORMAT.toPattern()})"),
    /** Short date in the format of the language of the device ("Nov 2, 2026"). */
    MEDIUM(MEDIUM_FORMAT::format);

    override fun getText(context: Context): String {
        return when (this) {
            NONE -> context.getString(CommonsR.string.none)
            else -> oneDayAgo().format(this, TimeFormat.NONE) + textHint
        }
    }
}

private val TWENTY_FOUR_H_FORMAT = ThreadLocalDateFormat("HH:mm", Locale.GERMANY)
private val AM_PM_FORMAT = ThreadLocalDateFormat("hh:mm a", Locale.US)

enum class TimeFormat(val format: (Date) -> String) : TextProvider {
    NONE({ "" }),
    TWENTY_FOUR_H(TWENTY_FOUR_H_FORMAT::format),
    AM_PM(AM_PM_FORMAT::format);

    override fun getText(context: Context): String {
        return when (this) {
            NONE -> context.getString(CommonsR.string.none)
            else -> oneDayAgo().format(dateFormat = DateFormat.NONE, timeFormat = this)
        }
    }
}

/** Time format of the device (12 or 24 hours): the app follows the system setting. */
fun Context.systemTimeFormat(): TimeFormat =
    if (android.text.format.DateFormat.is24HourFormat(this)) TimeFormat.TWENTY_FOUR_H
    else TimeFormat.AM_PM

typealias TextSizeSp = Float

val TextSizeSp.editBodySize: Float
    get() = this

val TextSizeSp.editTitleSize: Float
    get() = (this + 4)

val TextSizeSp.displayBodySize: Float
    get() = (this - 2)

val TextSizeSp.displaySmallerSize: Float
    get() = (this - 3)

val TextSizeSp.displayTitleSize: Float
    get() = this

/** Size of the secondary information (tags, metadata) displayed in note cards. */
val TextSizeSp.displayMetaSize: Float
    get() = (this - 4).coerceAtLeast(10f)

enum class ListItemSort(override val textResId: Int) : StaticTextProvider {
    NO_AUTO_SORT(R.string.no_auto_sort),
    AUTO_SORT_BY_CHECKED(R.string.auto_sort_by_checked),
    AUTO_SORT_BY_CHECKED_TIMESTAMP(R.string.auto_sort_by_checked_timestamp),
}

val ListItemSort.isAutoSortChecked
    get() =
        this in
            setOf(ListItemSort.AUTO_SORT_BY_CHECKED, ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP)

fun ListItemSort.callback(adapterChecked: CheckedListItemAdapter) =
    when (this) {
        ListItemSort.AUTO_SORT_BY_CHECKED_TIMESTAMP ->
            ListItemCheckedTimestampSortCallback(adapterChecked)
        else -> ListItemParentSortCallback(adapterChecked)
    }

enum class BiometricLock(override val textResId: Int) : StaticTextProvider {
    ENABLED(R.string.enabled),
    DISABLED(R.string.disabled);

    override fun getText(context: Context): String = context.getString(textResId)
}

enum class EditAction(override val textResId: Int, val drawableResId: Int) : StaticTextProvider {
    SEARCH(CommonsR.string.search, R.drawable.search),
    PIN(R.string.pin_note, R.drawable.pin),
    REMINDERS(R.string.reminders, R.drawable.notifications),
    LABELS(R.string.labels, R.drawable.label),
    CHANGE_COLOR(CommonsR.string.change_color, R.drawable.change_color),
    DUPLICATE(R.string.duplicate, R.drawable.content_copy),
    EXPORT(R.string.export, R.drawable.export),
    SHARE(CommonsR.string.share, R.drawable.share),
    /** Moves the note to the bin: "Move to bin" (A5 of 21f). */
    DELETE(R.string.move_to_bin, R.drawable.delete),
    ARCHIVE(R.string.archive, R.drawable.archive),
    CONVERT(R.string.convert_to_list_note, R.drawable.convert_to_text),
    DELETE_FOREVER(R.string.delete_forever, R.drawable.delete),
    RESTORE(R.string.restore, R.drawable.restore),
    PIN_TO_STATUS(R.string.pin_to_status_bar, R.drawable.pinboard),
    /**
     * Hides the note, or shows it again
     * ([HiddenNotes][com.klaver.notes.utils.security.HiddenNotes]).
     */
    HIDE(R.string.hide_note, R.drawable.visibility_off);

    fun getTitleAndIcon(
        pinned: Boolean,
        folder: Folder? = null,
        type: Type? = null,
        isPinnedToStatus: Boolean = false,
        hidden: Boolean = false,
    ): Pair<Int, Int> {
        val icon =
            when (this) {
                HIDE -> if (hidden) R.drawable.visibility else R.drawable.visibility_off
                PIN -> if (pinned) R.drawable.unpin else R.drawable.pin
                PIN_TO_STATUS ->
                    if (isPinnedToStatus) R.drawable.pinboard_filled else R.drawable.pinboard
                ARCHIVE ->
                    if (folder == Folder.ARCHIVED) R.drawable.unarchive else R.drawable.archive
                RESTORE ->
                    if (folder == Folder.ARCHIVED) R.drawable.unarchive else R.drawable.restore
                else -> drawableResId
            }
        val title =
            when (this) {
                PIN -> if (pinned) R.string.unpin else R.string.pin_note
                PIN_TO_STATUS ->
                    if (isPinnedToStatus) R.string.unpin_from_status_bar
                    else R.string.pin_to_status_bar
                ARCHIVE -> if (folder == Folder.ARCHIVED) R.string.unarchive else R.string.archive
                HIDE -> if (hidden) R.string.unhide_note else R.string.hide_note
                RESTORE -> if (folder == Folder.ARCHIVED) R.string.unarchive else R.string.restore
                CONVERT ->
                    if (type == Type.LIST) R.string.convert_to_text_note
                    else R.string.convert_to_list_note
                // "…": another screen or dialog follows
                LABELS -> R.string.action_labels
                REMINDERS -> R.string.action_reminder
                EXPORT -> R.string.action_export
                SHARE -> R.string.action_share
                DELETE_FOREVER -> R.string.action_delete_forever
                else -> textResId
            }
        return title to icon
    }
}

enum class EditListAction(override val textResId: Int, val drawableResId: Int) :
    StaticTextProvider {
    DELETE_CHECKED(R.string.delete_checked_items, R.drawable.delete_all),
    CHECK_ALL(R.string.check_all_items, CommonsR.drawable.ardoise_ic_check_box),
    UNCHECK_ALL(R.string.uncheck_all_items, CommonsR.drawable.ardoise_ic_check_box_outline_blank),
}

object Constants {
    const val PASSWORD_EMPTY = "None"
}
