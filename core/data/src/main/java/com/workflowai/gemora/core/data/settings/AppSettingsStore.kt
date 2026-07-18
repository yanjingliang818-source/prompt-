package com.workflowai.gemora.core.data.settings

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

private val Context.gemoraSettings: DataStore<Preferences> by preferencesDataStore("gemora-settings")

data class AppSettings(
    val endpoint: String = "https://api.deepseek.com",
    val defaultModel: String = "deepseek-v4-pro",
    val thinkingEnabled: Boolean = false,
    val temperature: Float = 0.7f,
    val topP: Float = 0.8f,
    val presencePenalty: Float = 0f,
    val frequencyPenalty: Float = 0f,
    val maxTokens: Int = 16_384,
    val memoryEnabled: Boolean = false,
    val memoryDepth: Int = 6,
    val detailsExpandedByDefault: Boolean = false,
    val reducedMotion: Boolean = false,
    val streamingEnabled: Boolean = true,
    val matrixSortField: MatrixSortField = MatrixSortField.RECENT_CHAT,
    val matrixSortDirection: MatrixSortDirection = MatrixSortDirection.NEWEST_FIRST,
    val legacyImportVersion: Int = 0,
)

enum class MatrixSortField { RECENT_CHAT, CREATED_AT }

enum class MatrixSortDirection { NEWEST_FIRST, OLDEST_FIRST }

class AppSettingsStore(private val dataStore: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.gemoraSettings)

    val settings: Flow<AppSettings> = dataStore.data.map(::toSettings)

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { preferences ->
            val updated = transform(toSettings(preferences))
            preferences[Keys.ENDPOINT] = updated.endpoint.trim().ifBlank { AppSettings().endpoint }
            preferences[Keys.DEFAULT_MODEL] = updated.defaultModel
            preferences[Keys.THINKING_ENABLED] = updated.thinkingEnabled
            preferences[Keys.TEMPERATURE] = updated.temperature.coerceIn(0f, 2f)
            preferences[Keys.TOP_P] = updated.topP.coerceIn(0f, 1f)
            preferences[Keys.PRESENCE_PENALTY] = updated.presencePenalty.coerceIn(-2f, 2f)
            preferences[Keys.FREQUENCY_PENALTY] = updated.frequencyPenalty.coerceIn(-2f, 2f)
            preferences[Keys.MAX_TOKENS] = updated.maxTokens.coerceIn(256, 65_536)
            preferences[Keys.MEMORY_ENABLED] = updated.memoryEnabled
            preferences[Keys.MEMORY_DEPTH] = updated.memoryDepth.coerceIn(0, 30)
            preferences[Keys.DETAILS_EXPANDED] = updated.detailsExpandedByDefault
            preferences[Keys.REDUCED_MOTION] = updated.reducedMotion
            preferences[Keys.STREAMING_ENABLED] = updated.streamingEnabled
            preferences[Keys.MATRIX_SORT_FIELD] = updated.matrixSortField.name
            preferences[Keys.MATRIX_SORT_DIRECTION] = updated.matrixSortDirection.name
            preferences[Keys.LEGACY_IMPORT_VERSION] = updated.legacyImportVersion.coerceAtLeast(0)
        }
    }

    suspend fun markLegacyImported(version: Int) = update {
        it.copy(legacyImportVersion = maxOf(it.legacyImportVersion, version))
    }

    private fun toSettings(preferences: Preferences): AppSettings = AppSettings(
        endpoint = preferences[Keys.ENDPOINT] ?: AppSettings().endpoint,
        defaultModel = preferences[Keys.DEFAULT_MODEL] ?: AppSettings().defaultModel,
        thinkingEnabled = preferences[Keys.THINKING_ENABLED] ?: false,
        temperature = (preferences[Keys.TEMPERATURE] ?: AppSettings().temperature).coerceIn(0f, 2f),
        topP = (preferences[Keys.TOP_P] ?: AppSettings().topP).coerceIn(0f, 1f),
        presencePenalty = (preferences[Keys.PRESENCE_PENALTY] ?: 0f).coerceIn(-2f, 2f),
        frequencyPenalty = (preferences[Keys.FREQUENCY_PENALTY] ?: 0f).coerceIn(-2f, 2f),
        maxTokens = (preferences[Keys.MAX_TOKENS] ?: AppSettings().maxTokens).coerceIn(256, 65_536),
        memoryEnabled = preferences[Keys.MEMORY_ENABLED] ?: AppSettings().memoryEnabled,
        memoryDepth = (preferences[Keys.MEMORY_DEPTH] ?: AppSettings().memoryDepth).coerceIn(0, 30),
        detailsExpandedByDefault = preferences[Keys.DETAILS_EXPANDED] ?: false,
        reducedMotion = preferences[Keys.REDUCED_MOTION] ?: false,
        streamingEnabled = preferences[Keys.STREAMING_ENABLED] ?: true,
        matrixSortField = runCatching {
            MatrixSortField.valueOf(preferences[Keys.MATRIX_SORT_FIELD] ?: MatrixSortField.RECENT_CHAT.name)
        }.getOrDefault(MatrixSortField.RECENT_CHAT),
        matrixSortDirection = runCatching {
            MatrixSortDirection.valueOf(preferences[Keys.MATRIX_SORT_DIRECTION] ?: MatrixSortDirection.NEWEST_FIRST.name)
        }.getOrDefault(MatrixSortDirection.NEWEST_FIRST),
        legacyImportVersion = preferences[Keys.LEGACY_IMPORT_VERSION] ?: 0,
    )

    private object Keys {
        val ENDPOINT = stringPreferencesKey("endpoint")
        val DEFAULT_MODEL = stringPreferencesKey("default_model")
        val THINKING_ENABLED = booleanPreferencesKey("thinking_enabled")
        val TEMPERATURE = floatPreferencesKey("temperature")
        val TOP_P = floatPreferencesKey("top_p")
        val PRESENCE_PENALTY = floatPreferencesKey("presence_penalty")
        val FREQUENCY_PENALTY = floatPreferencesKey("frequency_penalty")
        val MAX_TOKENS = intPreferencesKey("max_tokens")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val MEMORY_DEPTH = intPreferencesKey("memory_depth")
        val DETAILS_EXPANDED = booleanPreferencesKey("details_expanded")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
        val STREAMING_ENABLED = booleanPreferencesKey("streaming_enabled")
        val MATRIX_SORT_FIELD = stringPreferencesKey("matrix_sort_field")
        val MATRIX_SORT_DIRECTION = stringPreferencesKey("matrix_sort_direction")
        val LEGACY_IMPORT_VERSION = intPreferencesKey("legacy_import_version")
    }
}
