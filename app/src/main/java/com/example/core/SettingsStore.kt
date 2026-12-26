package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "animora_settings")

enum class FreeImageEnginePreference(val label: String) {
    GEMINI_FREE("Gemini Free Image (API Key)"),
    POLLINATIONS_FREE("Pollinations Free (Tanpa Key)");

    companion object {
        fun fromRaw(raw: String): FreeImageEnginePreference =
            entries.firstOrNull { it.name == raw } ?: GEMINI_FREE
    }
}

data class StudioPreferences(
    val geminiApiKey: String = "",
    val preferredFreeImageEngine: FreeImageEnginePreference = FreeImageEnginePreference.GEMINI_FREE,
    val veoProxyUrl: String = "",
    val paidIntegrationsEnabled: Boolean = false,
    val requirePaidConfirmation: Boolean = true,
    val totalStoryRuns: Int = 0,
    val totalImageRuns: Int = 0,
    val totalVideoJobs: Int = 0,
    val estimatedSpendUsd: Double = 0.0,
    val storySceneCount: Int = 9,
    val storyMainCharacterCount: Int = 2,
    val storySupportingCharacterCount: Int = 0,
    val storyEnableSubtitles: Boolean = true,
    val storySceneDurationSeconds: Int = 6
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val GEMINI_API_KEY_ENC = stringPreferencesKey("gemini_api_key_enc")
        val PREFERRED_FREE_IMAGE_ENGINE = stringPreferencesKey("preferred_free_image_engine")
        val VEO_PROXY_URL = stringPreferencesKey("veo_proxy_url")
        val PAID_INTEGRATIONS_ENABLED = booleanPreferencesKey("paid_integrations_enabled")
        val REQUIRE_PAID_CONFIRM = booleanPreferencesKey("require_paid_confirm")
        val TOTAL_STORY_RUNS = intPreferencesKey("total_story_runs")
        val TOTAL_IMAGE_RUNS = intPreferencesKey("total_image_runs")
        val TOTAL_VIDEO_JOBS = intPreferencesKey("total_video_jobs")
        val ESTIMATED_SPEND_USD = doublePreferencesKey("estimated_spend_usd")
        val STORY_SCENE_COUNT = intPreferencesKey("story_scene_count")
        val STORY_MAIN_CHARACTER_COUNT = intPreferencesKey("story_main_character_count")
        val STORY_SUPPORTING_CHARACTER_COUNT = intPreferencesKey("story_supporting_character_count")
        val STORY_ENABLE_SUBTITLES = booleanPreferencesKey("story_enable_subtitles")
        val STORY_SCENE_DURATION_SECONDS = intPreferencesKey("story_scene_duration_seconds")
    }

    val preferencesFlow: Flow<StudioPreferences> = context.studioDataStore.data.map { prefs ->
        val encryptedKey = prefs[Keys.GEMINI_API_KEY_ENC].orEmpty()
        StudioPreferences(
            geminiApiKey = KeystoreCrypto.decrypt(encryptedKey),
            preferredFreeImageEngine = FreeImageEnginePreference.fromRaw(
                prefs[Keys.PREFERRED_FREE_IMAGE_ENGINE].orEmpty()
            ),
            veoProxyUrl = prefs[Keys.VEO_PROXY_URL].orEmpty(),
            paidIntegrationsEnabled = prefs[Keys.PAID_INTEGRATIONS_ENABLED] ?: false,
            requirePaidConfirmation = prefs[Keys.REQUIRE_PAID_CONFIRM] ?: true,
            totalStoryRuns = prefs[Keys.TOTAL_STORY_RUNS] ?: 0,
            totalImageRuns = prefs[Keys.TOTAL_IMAGE_RUNS] ?: 0,
            totalVideoJobs = prefs[Keys.TOTAL_VIDEO_JOBS] ?: 0,
            estimatedSpendUsd = prefs[Keys.ESTIMATED_SPEND_USD] ?: 0.0,
            storySceneCount = (prefs[Keys.STORY_SCENE_COUNT] ?: 9).coerceIn(1, 10),
            storyMainCharacterCount = (prefs[Keys.STORY_MAIN_CHARACTER_COUNT] ?: 2).coerceIn(1, 10),
            storySupportingCharacterCount = (prefs[Keys.STORY_SUPPORTING_CHARACTER_COUNT] ?: 0).coerceIn(0, 10),
            storyEnableSubtitles = prefs[Keys.STORY_ENABLE_SUBTITLES] ?: true,
            storySceneDurationSeconds = (prefs[Keys.STORY_SCENE_DURATION_SECONDS] ?: 6).let {
                when (it) {
                    4, 6, 8 -> it
                    else -> 6
                }
            }
        )
    }

    suspend fun saveGeminiApiKey(rawKey: String) {
        val cleaned = rawKey.trim()
        val encrypted = if (cleaned.isEmpty()) "" else KeystoreCrypto.encrypt(cleaned)
        context.studioDataStore.edit { prefs ->
            prefs[Keys.GEMINI_API_KEY_ENC] = encrypted
        }
    }

    suspend fun setPreferredFreeImageEngine(engine: FreeImageEnginePreference) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.PREFERRED_FREE_IMAGE_ENGINE] = engine.name
        }
    }

    suspend fun saveVeoProxyUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        context.studioDataStore.edit { prefs ->
            prefs[Keys.VEO_PROXY_URL] = cleaned
        }
    }

    suspend fun setPaidIntegrationsEnabled(enabled: Boolean) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.PAID_INTEGRATIONS_ENABLED] = enabled
        }
    }

    suspend fun setRequirePaidConfirmation(required: Boolean) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.REQUIRE_PAID_CONFIRM] = required
        }
    }

    suspend fun recordStoryRun(costUsd: Double = 0.0) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.TOTAL_STORY_RUNS] = (prefs[Keys.TOTAL_STORY_RUNS] ?: 0) + 1
            if (costUsd > 0.0) {
                prefs[Keys.ESTIMATED_SPEND_USD] = (prefs[Keys.ESTIMATED_SPEND_USD] ?: 0.0) + costUsd
            }
        }
    }

    suspend fun recordImageRun(costUsd: Double) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.TOTAL_IMAGE_RUNS] = (prefs[Keys.TOTAL_IMAGE_RUNS] ?: 0) + 1
            if (costUsd > 0.0) {
                prefs[Keys.ESTIMATED_SPEND_USD] = (prefs[Keys.ESTIMATED_SPEND_USD] ?: 0.0) + costUsd
            }
        }
    }

    suspend fun recordVideoJob(costUsd: Double) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.TOTAL_VIDEO_JOBS] = (prefs[Keys.TOTAL_VIDEO_JOBS] ?: 0) + 1
            if (costUsd > 0.0) {
                prefs[Keys.ESTIMATED_SPEND_USD] = (prefs[Keys.ESTIMATED_SPEND_USD] ?: 0.0) + costUsd
            }
        }
    }

    suspend fun saveStoryConfig(
        sceneCount: Int,
        mainCharacterCount: Int,
        supportingCharacterCount: Int,
        enableSubtitles: Boolean? = null,
        sceneDurationSeconds: Int? = null
    ) {
        context.studioDataStore.edit { prefs ->
            prefs[Keys.STORY_SCENE_COUNT] = sceneCount.coerceIn(1, 10)
            prefs[Keys.STORY_MAIN_CHARACTER_COUNT] = mainCharacterCount.coerceIn(1, 10)
            prefs[Keys.STORY_SUPPORTING_CHARACTER_COUNT] = supportingCharacterCount.coerceIn(0, 10)
            if (enableSubtitles != null) {
                prefs[Keys.STORY_ENABLE_SUBTITLES] = enableSubtitles
            }
            if (sceneDurationSeconds != null) {
                prefs[Keys.STORY_SCENE_DURATION_SECONDS] = when (sceneDurationSeconds) {
                    4, 6, 8 -> sceneDurationSeconds
                    else -> 6
                }
            }
        }
    }
}
