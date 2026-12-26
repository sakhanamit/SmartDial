package com.smartdial.app.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.smartdial.app.domain.model.AnnouncementLanguage
import com.smartdial.app.domain.model.CallButtonLayout
import com.smartdial.app.domain.model.ThemeStyle
import com.smartdial.app.domain.model.TrayBlurMode
import com.smartdial.app.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "smartdial_preferences")

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val BUTTON_LAYOUT = stringPreferencesKey("button_layout")
        val TRAY_BLUR_MODE = stringPreferencesKey("tray_blur_mode")
        val AUTO_BLOCK_SPAM = booleanPreferencesKey("auto_block_spam")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val DTMF_TONES = booleanPreferencesKey("dtmf_tones")
        val GOOGLE_PHOTOS_AUTO_SYNC = booleanPreferencesKey("google_photos_auto_sync")
        val GOOGLE_PHOTOS_WIFI_ONLY = booleanPreferencesKey("google_photos_wifi_only")
        val ANNOUNCE_CALLER_NAME = booleanPreferencesKey("announce_caller_name")
        val ANNOUNCEMENT_LANGUAGE = stringPreferencesKey("announcement_language")
        val ANNOUNCE_SPAM_WARNINGS = booleanPreferencesKey("announce_spam_warnings")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val CALL_LOG_CLEARED_AT_MILLIS = longPreferencesKey("call_log_cleared_at_millis")
        val CUSTOM_BLOCKED_PREFIXES = stringPreferencesKey("custom_blocked_prefixes")
        val COMMUNITY_BLOCKLIST_ENABLED = booleanPreferencesKey("community_blocklist_enabled")
        val BLOCKLIST_LAST_UPDATED_MILLIS = longPreferencesKey("blocklist_last_updated_millis")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            themeStyle = prefs[Keys.THEME_STYLE]?.let {
                runCatching { ThemeStyle.valueOf(it) }.getOrNull()
            } ?: ThemeStyle.LIGHT,
            buttonLayout = prefs[Keys.BUTTON_LAYOUT]?.let {
                runCatching { CallButtonLayout.valueOf(it) }.getOrNull()
            } ?: CallButtonLayout.SIDE_BY_SIDE,
            trayBlurMode = prefs[Keys.TRAY_BLUR_MODE]?.let {
                runCatching { TrayBlurMode.valueOf(it) }.getOrNull()
            } ?: TrayBlurMode.TRAY_ONLY,
            autoBlockSpam = prefs[Keys.AUTO_BLOCK_SPAM] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            dtmfTones = prefs[Keys.DTMF_TONES] ?: true,
            googlePhotosAutoSync = prefs[Keys.GOOGLE_PHOTOS_AUTO_SYNC] ?: true,
            googlePhotosWifiOnly = prefs[Keys.GOOGLE_PHOTOS_WIFI_ONLY] ?: true,
            announceCallerName = prefs[Keys.ANNOUNCE_CALLER_NAME] ?: true,
            announcementLanguage = prefs[Keys.ANNOUNCEMENT_LANGUAGE]?.let {
                runCatching { AnnouncementLanguage.valueOf(it) }.getOrNull()
            } ?: AnnouncementLanguage.HINDI,
            announceSpamWarnings = prefs[Keys.ANNOUNCE_SPAM_WARNINGS] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            callLogClearedAtMillis = prefs[Keys.CALL_LOG_CLEARED_AT_MILLIS] ?: 0L,
            customBlockedPrefixes = prefs[Keys.CUSTOM_BLOCKED_PREFIXES]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet(),
            communityBlocklistEnabled = prefs[Keys.COMMUNITY_BLOCKLIST_ENABLED] ?: true,
            blocklistLastUpdatedMillis = prefs[Keys.BLOCKLIST_LAST_UPDATED_MILLIS] ?: 0L
        )
    }

    suspend fun setThemeStyle(style: ThemeStyle) {
        context.dataStore.edit { it[Keys.THEME_STYLE] = style.name }
    }

    suspend fun setButtonLayout(layout: CallButtonLayout) {
        context.dataStore.edit { it[Keys.BUTTON_LAYOUT] = layout.name }
    }

    suspend fun setTrayBlurMode(mode: TrayBlurMode) {
        context.dataStore.edit { it[Keys.TRAY_BLUR_MODE] = mode.name }
    }

    suspend fun setAutoBlockSpam(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_BLOCK_SPAM] = enabled }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setDtmfTones(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DTMF_TONES] = enabled }
    }

    suspend fun setGooglePhotosAutoSync(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GOOGLE_PHOTOS_AUTO_SYNC] = enabled }
    }

    suspend fun setGooglePhotosWifiOnly(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GOOGLE_PHOTOS_WIFI_ONLY] = enabled }
    }

    suspend fun setAnnounceCallerName(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ANNOUNCE_CALLER_NAME] = enabled }
    }

    suspend fun setAnnouncementLanguage(language: AnnouncementLanguage) {
        context.dataStore.edit { it[Keys.ANNOUNCEMENT_LANGUAGE] = language.name }
    }

    suspend fun setAnnounceSpamWarnings(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ANNOUNCE_SPAM_WARNINGS] = enabled }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setCallLogClearedAtMillis(millis: Long) {
        context.dataStore.edit { it[Keys.CALL_LOG_CLEARED_AT_MILLIS] = millis }
    }

    suspend fun addBlockedPrefix(prefix: String) {
        val clean = prefix.filter { it.isDigit() }
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_BLOCKED_PREFIXES]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableSet()
                ?: mutableSetOf()
            current.add(clean)
            prefs[Keys.CUSTOM_BLOCKED_PREFIXES] = current.sorted().joinToString(",")
        }
    }

    suspend fun removeBlockedPrefix(prefix: String) {
        val clean = prefix.filter { it.isDigit() }
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_BLOCKED_PREFIXES]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && it != clean }
                ?.toSet()
                ?: emptySet()
            prefs[Keys.CUSTOM_BLOCKED_PREFIXES] = current.sorted().joinToString(",")
        }
    }

    suspend fun setCommunityBlocklistEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.COMMUNITY_BLOCKLIST_ENABLED] = enabled }
    }

    suspend fun setBlocklistLastUpdatedMillis(millis: Long) {
        context.dataStore.edit { it[Keys.BLOCKLIST_LAST_UPDATED_MILLIS] = millis }
    }
}
