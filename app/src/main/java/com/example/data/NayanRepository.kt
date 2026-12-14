package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nayanDataStore: DataStore<Preferences> by preferencesDataStore(name = "nayan_prefs")

data class NayanSettings(
    val setupCompleted: Boolean = false,
    val offlineModelReady: Boolean = true,
    val spokenGuidanceEnabled: Boolean = true,
    val speechRate: Float = 1.0f,
    val eyebrowEnabled: Boolean = true,
    val eyebrowSensitivity: Int = 3,
    val mouthEnabled: Boolean = true,
    val mouthSensitivity: Int = 4,
    val headTurnEnabled: Boolean = true,
    val headTurnSensitivity: Int = 2,
    val caregiverName: String = "Primary Caregiver",
    val caregiverPhone: String = "+15550199",
    val autoShareLocationOnSos: Boolean = true
)

class NayanPreferencesRepository(private val context: Context) {
    private object Keys {
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
        val OFFLINE_MODEL_READY = booleanPreferencesKey("offline_model_ready")
        val SPOKEN_GUIDANCE = booleanPreferencesKey("spoken_guidance")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val EYEBROW_ENABLED = booleanPreferencesKey("eyebrow_enabled")
        val EYEBROW_SENSITIVITY = intPreferencesKey("eyebrow_sensitivity")
        val MOUTH_ENABLED = booleanPreferencesKey("mouth_enabled")
        val MOUTH_SENSITIVITY = intPreferencesKey("mouth_sensitivity")
        val HEAD_TURN_ENABLED = booleanPreferencesKey("head_turn_enabled")
        val HEAD_TURN_SENSITIVITY = intPreferencesKey("head_turn_sensitivity")
        val CAREGIVER_NAME = stringPreferencesKey("caregiver_name")
        val CAREGIVER_PHONE = stringPreferencesKey("caregiver_phone")
        val AUTO_SHARE_LOCATION_ON_SOS = booleanPreferencesKey("auto_share_location_on_sos")
    }

    val settingsFlow: Flow<NayanSettings> = context.nayanDataStore.data.map { prefs ->
        NayanSettings(
            setupCompleted = prefs[Keys.SETUP_COMPLETED] ?: false,
            offlineModelReady = prefs[Keys.OFFLINE_MODEL_READY] ?: true,
            spokenGuidanceEnabled = prefs[Keys.SPOKEN_GUIDANCE] ?: true,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            eyebrowEnabled = prefs[Keys.EYEBROW_ENABLED] ?: true,
            eyebrowSensitivity = prefs[Keys.EYEBROW_SENSITIVITY] ?: 3,
            mouthEnabled = prefs[Keys.MOUTH_ENABLED] ?: true,
            mouthSensitivity = prefs[Keys.MOUTH_SENSITIVITY] ?: 4,
            headTurnEnabled = prefs[Keys.HEAD_TURN_ENABLED] ?: true,
            headTurnSensitivity = prefs[Keys.HEAD_TURN_SENSITIVITY] ?: 2,
            caregiverName = prefs[Keys.CAREGIVER_NAME] ?: "Primary Caregiver",
            caregiverPhone = prefs[Keys.CAREGIVER_PHONE] ?: "+15550199",
            autoShareLocationOnSos = prefs[Keys.AUTO_SHARE_LOCATION_ON_SOS] ?: true
        )
    }

    suspend fun setSetupCompleted(completed: Boolean) {
        context.nayanDataStore.edit { it[Keys.SETUP_COMPLETED] = completed }
    }

    suspend fun setOfflineModelReady(ready: Boolean) {
        context.nayanDataStore.edit { it[Keys.OFFLINE_MODEL_READY] = ready }
    }

    suspend fun setSpokenGuidance(enabled: Boolean) {
        context.nayanDataStore.edit { it[Keys.SPOKEN_GUIDANCE] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.nayanDataStore.edit { it[Keys.SPEECH_RATE] = rate }
    }

    suspend fun updateGestureSettings(
        eyebrowEnabled: Boolean,
        eyebrowSensitivity: Int,
        mouthEnabled: Boolean,
        mouthSensitivity: Int,
        headTurnEnabled: Boolean,
        headTurnSensitivity: Int
    ) {
        context.nayanDataStore.edit {
            it[Keys.EYEBROW_ENABLED] = eyebrowEnabled
            it[Keys.EYEBROW_SENSITIVITY] = eyebrowSensitivity.coerceIn(1, 5)
            it[Keys.MOUTH_ENABLED] = mouthEnabled
            it[Keys.MOUTH_SENSITIVITY] = mouthSensitivity.coerceIn(1, 5)
            it[Keys.HEAD_TURN_ENABLED] = headTurnEnabled
            it[Keys.HEAD_TURN_SENSITIVITY] = headTurnSensitivity.coerceIn(1, 5)
        }
    }

    suspend fun updateCaregiverContact(
        name: String,
        phone: String,
        autoShareLocation: Boolean
    ) {
        context.nayanDataStore.edit {
            it[Keys.CAREGIVER_NAME] = name.trim().ifBlank { "Primary Caregiver" }
            it[Keys.CAREGIVER_PHONE] = phone.trim()
            it[Keys.AUTO_SHARE_LOCATION_ON_SOS] = autoShareLocation
        }
    }
}

class NayanRepository(
    private val database: NayanDatabase,
    private val preferences: NayanPreferencesRepository
) {
    val savedItems: Flow<List<SavedItemEntity>> = database.savedItemDao().observeAllItems()
    val activityLogs: Flow<List<ActivityLogEntity>> = database.activityLogDao().observeRecentLogs()
    val settings: Flow<NayanSettings> = preferences.settingsFlow

    suspend fun ensureSeeded() = database.seedInitialDataIfEmpty()

    suspend fun saveItem(item: SavedItemEntity): Long {
        val now = System.currentTimeMillis()
        val id = if (item.id == 0L) {
            database.savedItemDao().insertItem(item.copy(updatedAt = now))
        } else {
            database.savedItemDao().updateItem(item.copy(updatedAt = now))
            item.id
        }
        logActivity(
            title = if (item.id == 0L) "Added ${item.name}" else "Updated ${item.name}",
            subtitle = item.note,
            category = "caregiver"
        )
        return id
    }

    suspend fun getItemById(id: Long): SavedItemEntity? = database.savedItemDao().getItemById(id)

    suspend fun getAllItemsSync(): List<SavedItemEntity> = database.savedItemDao().getAllItemsSync()

    suspend fun toggleTakenDay(item: SavedItemEntity, dayIndex: Int) {
        val bit = 1 shl dayIndex
        val newMask = item.takenDaysMask xor bit
        val markedTaken = (newMask and bit) != 0
        database.savedItemDao().updateItem(
            item.copy(takenDaysMask = newMask, updatedAt = System.currentTimeMillis())
        )
        val dayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        val dayLabel = dayNames.getOrElse(dayIndex) { "Day" }
        logActivity(
            title = "${item.name} — $dayLabel",
            subtitle = if (markedTaken) "Marked as taken" else "Cleared reminder check",
            category = "memory"
        )
    }

    suspend fun markDayTaken(item: SavedItemEntity, dayIndex: Int) {
        val bit = 1 shl dayIndex
        if ((item.takenDaysMask and bit) != 0) return
        val newMask = item.takenDaysMask or bit
        database.savedItemDao().updateItem(
            item.copy(takenDaysMask = newMask, updatedAt = System.currentTimeMillis())
        )
        val dayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        val dayLabel = dayNames.getOrElse(dayIndex) { "Day" }
        logActivity(
            title = "${item.name} — $dayLabel",
            subtitle = "Marked as taken from reminder",
            category = "memory"
        )
    }

    suspend fun deleteItem(id: Long) {
        database.savedItemDao().deleteItemById(id)
    }

    suspend fun logActivity(title: String, subtitle: String, category: String) {
        database.activityLogDao().insertLog(
            ActivityLogEntity(
                title = title,
                subtitle = subtitle,
                category = category,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun setSetupCompleted(completed: Boolean) = preferences.setSetupCompleted(completed)
    suspend fun setOfflineModelReady(ready: Boolean) = preferences.setOfflineModelReady(ready)
    suspend fun setSpokenGuidance(enabled: Boolean) = preferences.setSpokenGuidance(enabled)
    suspend fun setSpeechRate(rate: Float) = preferences.setSpeechRate(rate)
    suspend fun updateGestureSettings(
        eyebrowEnabled: Boolean,
        eyebrowSensitivity: Int,
        mouthEnabled: Boolean,
        mouthSensitivity: Int,
        headTurnEnabled: Boolean,
        headTurnSensitivity: Int
    ) = preferences.updateGestureSettings(
        eyebrowEnabled = eyebrowEnabled,
        eyebrowSensitivity = eyebrowSensitivity,
        mouthEnabled = mouthEnabled,
        mouthSensitivity = mouthSensitivity,
        headTurnEnabled = headTurnEnabled,
        headTurnSensitivity = headTurnSensitivity
    )

    suspend fun updateCaregiverContact(
        name: String,
        phone: String,
        autoShareLocation: Boolean
    ) = preferences.updateCaregiverContact(
        name = name,
        phone = phone,
        autoShareLocation = autoShareLocation
    )
}
