package de.frelina.vorrat.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import de.frelina.vorrat.domain.ExpiryLogic
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

data class ReminderSettings(
    val enabled: Boolean = true,
    val hour: Int = 9,
    val minute: Int = 0,
    val leadDays: Int = ExpiryLogic.DEFAULT_LEAD_DAYS,
)

/** Verlauf/Benachrichtigungen im Haushalt (pro Gerät). */
data class HouseholdSettings(
    /** Name, unter dem dieses Handy im Verlauf erscheint (z. B. "Frank"); leer = ohne Namen. */
    val myName: String = "",
    /** Wird etwas aufgebraucht, die andere Person automatisch benachrichtigen ("Milch ist alle"). */
    val notifyWhenEmpty: Boolean = true,
    /** Hinweise der anderen Person als Benachrichtigung anzeigen. */
    val receiveNotices: Boolean = true,
)

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val reminderSettings: Flow<ReminderSettings> = dataStore.data.map { p ->
        ReminderSettings(
            enabled = p[ENABLED] ?: true,
            hour = p[HOUR] ?: 9,
            minute = p[MINUTE] ?: 0,
            leadDays = p[LEAD_DAYS] ?: ExpiryLogic.DEFAULT_LEAD_DAYS,
        )
    }

    suspend fun current(): ReminderSettings = reminderSettings.first()

    val householdSettings: Flow<HouseholdSettings> = dataStore.data.map { p ->
        HouseholdSettings(
            myName = p[MY_NAME].orEmpty(),
            notifyWhenEmpty = p[NOTIFY_EMPTY] ?: true,
            receiveNotices = p[RECEIVE_NOTICES] ?: true,
        )
    }

    suspend fun currentHousehold(): HouseholdSettings = householdSettings.first()

    /** Einkaufsliste nach Abteilungen gruppieren (pro Gerät, Standard: an). */
    val groupShoppingByDepartment: Flow<Boolean> = dataStore.data.map { p -> p[SHOPPING_BY_DEPARTMENT] ?: true }

    suspend fun setGroupShoppingByDepartment(enabled: Boolean) = dataStore.edit { it[SHOPPING_BY_DEPARTMENT] = enabled }

    /** Winter-Design: Palette, Deko und Animationen (pro Gerät, Standard: an). */
    val winterTheme: Flow<Boolean> = dataStore.data.map { p -> p[WINTER_THEME] ?: true }

    suspend fun setWinterTheme(enabled: Boolean) = dataStore.edit { it[WINTER_THEME] = enabled }

    /** Im Scanner-Modus "+ Bestand" gewählter Ort für neue Artikel (pro Gerät); null = kein Ort. */
    val scanLocationId: Flow<String?> = dataStore.data.map { p -> p[SCAN_LOCATION] }

    /** Setzt den Ort; bei einem anderen Ort werden Ebene und Fach zurückgesetzt. */
    suspend fun setScanLocationId(id: String?) = dataStore.edit {
        if (it[SCAN_LOCATION] != id) {
            it.remove(SCAN_LEVEL)
            it.remove(SCAN_SHELF)
        }
        if (id == null) it.remove(SCAN_LOCATION) else it[SCAN_LOCATION] = id
    }

    /** Im Scanner-Modus "+ Bestand" gewählte Ebene (pro Gerät, gehört zum gewählten Ort); null = keine. */
    val scanLevel: Flow<Int?> = dataStore.data.map { p -> p[SCAN_LEVEL] }

    suspend fun setScanLevel(level: Int?) = dataStore.edit {
        if (level == null) it.remove(SCAN_LEVEL) else it[SCAN_LEVEL] = level
    }

    /** Im Scanner-Modus "+ Bestand" gewähltes Fach (pro Gerät, gehört zum gewählten Ort); null = keins. */
    val scanShelf: Flow<Int?> = dataStore.data.map { p -> p[SCAN_SHELF] }

    suspend fun setScanShelf(shelf: Int?) = dataStore.edit {
        if (shelf == null) it.remove(SCAN_SHELF) else it[SCAN_SHELF] = shelf
    }

    /**
     * API-Key für das Auslesen von Rezeptfotos mit Claude (nur auf diesem Gerät, nie synchronisiert oder im Backup);
     * leer = aus, dann liest die Texterkennung auf dem Handy.
     */
    val claudeApiKey: Flow<String> = dataStore.data.map { p -> p[CLAUDE_API_KEY].orEmpty() }

    suspend fun currentClaudeApiKey(): String = claudeApiKey.first()

    suspend fun setClaudeApiKey(key: String) = dataStore.edit {
        val clean = key.trim()
        if (clean.isEmpty()) it.remove(CLAUDE_API_KEY) else it[CLAUDE_API_KEY] = clean
    }

    suspend fun setMyName(name: String) = dataStore.edit { it[MY_NAME] = name.trim().take(40) }

    suspend fun setNotifyWhenEmpty(enabled: Boolean) = dataStore.edit { it[NOTIFY_EMPTY] = enabled }

    suspend fun setReceiveNotices(enabled: Boolean) = dataStore.edit { it[RECEIVE_NOTICES] = enabled }

    /** Zeitpunkt (ms) des neuesten bereits gezeigten Hinweises; null = noch nie geprüft. */
    suspend fun noticesSeenUntil(): Long? = dataStore.data.first()[NOTICES_SEEN_UNTIL]

    suspend fun setNoticesSeenUntil(value: Long) = dataStore.edit { it[NOTICES_SEEN_UNTIL] = value }

    suspend fun setEnabled(enabled: Boolean) = dataStore.edit { it[ENABLED] = enabled }

    suspend fun setTime(hour: Int, minute: Int) = dataStore.edit {
        it[HOUR] = hour.coerceIn(0, 23)
        it[MINUTE] = minute.coerceIn(0, 59)
    }

    suspend fun setLeadDays(days: Int) = dataStore.edit { it[LEAD_DAYS] = days.coerceIn(0, 60) }

    suspend fun lastNotifiedDate(): LocalDate? =
        dataStore.data.first()[LAST_NOTIFIED]?.let(LocalDate::ofEpochDay)

    /** Produkte, für die das Nachladen der OFF-Kategorie-Tags schon versucht wurde (nur dieses Gerät). */
    suspend fun categoryTagsTried(): Set<String> = dataStore.data.first()[CATEGORY_TAGS_TRIED].orEmpty()

    suspend fun addCategoryTagsTried(ids: Collection<String>) {
        if (ids.isEmpty()) return
        dataStore.edit { it[CATEGORY_TAGS_TRIED] = it[CATEGORY_TAGS_TRIED].orEmpty() + ids }
    }

    suspend fun setLastNotifiedDate(date: LocalDate) =
        dataStore.edit { it[LAST_NOTIFIED] = date.toEpochDay() }

    private companion object {
        val CATEGORY_TAGS_TRIED = androidx.datastore.preferences.core.stringSetPreferencesKey("category_tags_tried")
        val ENABLED = booleanPreferencesKey("reminders_enabled")
        val HOUR = intPreferencesKey("reminder_hour")
        val MINUTE = intPreferencesKey("reminder_minute")
        val LEAD_DAYS = intPreferencesKey("reminder_lead_days")
        val LAST_NOTIFIED = longPreferencesKey("reminder_last_notified")
        val MY_NAME = androidx.datastore.preferences.core.stringPreferencesKey("household_my_name")
        val NOTIFY_EMPTY = booleanPreferencesKey("household_notify_empty")
        val RECEIVE_NOTICES = booleanPreferencesKey("household_receive_notices")
        val NOTICES_SEEN_UNTIL = longPreferencesKey("household_notices_seen_until")
        val SCAN_LOCATION = androidx.datastore.preferences.core.stringPreferencesKey("scan_purchase_location")
        val SCAN_LEVEL = intPreferencesKey("scan_purchase_level")
        val SCAN_SHELF = intPreferencesKey("scan_purchase_shelf")
        val SHOPPING_BY_DEPARTMENT = booleanPreferencesKey("shopping_by_department")
        val WINTER_THEME = booleanPreferencesKey("winter_theme")
        val CLAUDE_API_KEY = androidx.datastore.preferences.core.stringPreferencesKey("claude_api_key")
    }
}
