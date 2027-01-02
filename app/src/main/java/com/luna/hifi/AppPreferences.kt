package com.luna.hifi

import android.content.Context

/** Persisted choices from the approved product brief. */
class AppPreferences(context: Context) {
    enum class Quality { ASK_EACH_TIME, FLAC_WHEN_AVAILABLE, SOURCE_BEST_AVAILABLE }
    enum class AccountMode { LOCAL_ONLY, CLOUD_SYNC, HYBRID }

    private val prefsContext = context.applicationContext
    private val prefs = context.getSharedPreferences("luna_preferences", Context.MODE_PRIVATE).also {
        if (!it.contains("account")) it.edit().putString("account", AccountMode.HYBRID.name).apply()
    }

    private fun save(key: String, value: String) {
        prefs.edit().putString(key, value).putLong("last_local_change", System.currentTimeMillis()).apply()
    }
    private fun save(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).putLong("last_local_change", System.currentTimeMillis()).apply()
    }

    var quality: Quality
        get() = runCatching { Quality.valueOf(prefs.getString("quality", Quality.ASK_EACH_TIME.name)!!) }
            .getOrDefault(Quality.ASK_EACH_TIME)
        set(value) = save("quality", value.name)

    var accountMode: AccountMode
        get() = runCatching { AccountMode.valueOf(prefs.getString("account", AccountMode.HYBRID.name)!!) }
            .getOrDefault(AccountMode.HYBRID)
        set(value) = save("account", value.name)

    var translationEnabled: Boolean
        get() = prefs.getBoolean("translation", false)
        set(value) = save("translation", value)

    // Порядок списка — настройка вида, а не аккаунта: пишем без last_local_change, чтобы не трогать синхронизацию.
    var librarySort: TrackSort
        get() = runCatching { TrackSort.valueOf(prefs.getString("library_sort", TrackSort.TITLE.name)!!) }
            .getOrDefault(TrackSort.TITLE)
        set(value) = prefs.edit().putString("library_sort", value.name).apply()

    var librarySortDescending: Boolean
        get() = prefs.getBoolean("library_sort_desc", false)
        set(value) = prefs.edit().putBoolean("library_sort_desc", value).apply()

    var spectrumEnabled: Boolean
        get() = prefs.getBoolean("spectrum", true)
        set(value) = save("spectrum", value)

    var audioLabEnabled: Boolean
        get() = prefs.getBoolean("audio_lab", true)
        set(value) = save("audio_lab", value)

    /** Ключ, который пользователь ввёл сам в настройках (может быть пустым). */
    var customJamendoClientId: String
        get() = prefs.getString("jamendo_client_id", "").orEmpty()
        set(value) { prefs.edit().putString("jamendo_client_id", value.trim()).apply() }

    /** Итоговый ключ для запросов: свой, а если пусто, то вшитый при сборке. */
    var jamendoClientId: String
        get() = customJamendoClientId.ifBlank { BuildConfig.JAMENDO_CLIENT_ID }
        set(value) { customJamendoClientId = value }

    /** Personal AcoustID user key; encrypted locally with Android Keystore and never cloud-synced. */
    var acoustIdUserKey: String
        get() = SecureLocalSecret.read(prefsContext, "acoustid_user_key")
        set(value) = SecureLocalSecret.write(prefsContext, "acoustid_user_key", value)

    /** Глубокий чёрный фон для AMOLED-экранов. Только этот телефон, в облако не уходит. */
    var amoledBlack: Boolean
        get() = prefs.getBoolean("amoled_black", false)
        set(value) { prefs.edit().putBoolean("amoled_black", value).apply() }

    /**
     * Оформление лирики (панель «Оформление текста» в плеере). Хранится только на этом телефоне:
     * не попадает в облачную синхронизацию и не трогает last_local_change.
     */
    var lyricStyle: LyricStyle
        get() {
            val defaults = LyricStyle()
            return LyricStyle(
                sizeSp = prefs.getFloat("lyric_size_sp", defaults.sizeSp),
                weight = prefs.getInt("lyric_weight", defaults.weight),
                lineHeight = prefs.getFloat("lyric_line_height", defaults.lineHeight),
                letterSpacingEm = prefs.getFloat("lyric_letter_spacing_em", defaults.letterSpacingEm),
                align = runCatching { LyricAlign.valueOf(prefs.getString("lyric_align", defaults.align.name)!!) }
                    .getOrDefault(defaults.align),
                colorArgb = prefs.getInt("lyric_color", defaults.colorArgb)
            ).coerced()
        }
        set(value) {
            val style = value.coerced()
            prefs.edit()
                .putFloat("lyric_size_sp", style.sizeSp)
                .putInt("lyric_weight", style.weight)
                .putFloat("lyric_line_height", style.lineHeight)
                .putFloat("lyric_letter_spacing_em", style.letterSpacingEm)
                .putString("lyric_align", style.align.name)
                .putInt("lyric_color", style.colorArgb)
                .apply()
        }

    var localProfileName: String
        get() = prefs.getString("profile_name", "Локальный профиль").orEmpty()
        set(value) = save("profile_name", value.trim().ifBlank { "Локальный профиль" })

    var includeJamendo: Boolean
        get() = prefs.getBoolean("source_jamendo", true)
        set(value) = save("source_jamendo", value)

    var includeInternetArchive: Boolean
        get() = prefs.getBoolean("source_archive", true)
        set(value) = save("source_archive", value)

    var includeWikimedia: Boolean
        get() = prefs.getBoolean("source_wikimedia", true)
        set(value) = save("source_wikimedia", value)

    var includeAudius: Boolean
        get() = prefs.getBoolean("source_audius", true)
        set(value) = save("source_audius", value)

    var includeCcMixter: Boolean
        get() = prefs.getBoolean("source_ccmixter", true)
        set(value) = save("source_ccmixter", value)

    val lastLocalChange: Long
        get() = prefs.getLong("last_local_change", 0L)

    /** Records that the cloud copy now matches this device, so the next sync does not re-download it. */
    fun markSynced(timestamp: Long) {
        prefs.edit().putLong("last_local_change", timestamp).apply()
    }

    /** Applies one remote snapshot and marks its timestamp as the latest synced version. */
    fun applyCloudSnapshot(json: org.json.JSONObject, cloudUpdatedAt: Long) {
        prefs.edit()
            .putString("profile_name", json.optString("profile_name", localProfileName))
            .putString("quality", json.optString("quality", quality.name))
            .putBoolean("audio_lab", json.optBoolean("audio_lab_enabled", audioLabEnabled))
            .putBoolean("source_jamendo", json.optBoolean("include_jamendo", includeJamendo))
            .putBoolean("source_archive", json.optBoolean("include_archive", includeInternetArchive))
            .putBoolean("source_wikimedia", json.optBoolean("include_wikimedia", includeWikimedia))
            .putBoolean("source_audius", json.optBoolean("include_audius", includeAudius))
            .putBoolean("source_ccmixter", json.optBoolean("include_ccmixter", includeCcMixter))
            .putLong("last_local_change", cloudUpdatedAt)
            .apply()
    }

    fun toCloudSnapshot(userId: String, updatedAt: Long): org.json.JSONObject = org.json.JSONObject()
        .put("user_id", userId)
        .put("profile_name", localProfileName)
        .put("quality", quality.name)
        .put("audio_lab_enabled", audioLabEnabled)
        .put("include_jamendo", includeJamendo)
        .put("include_archive", includeInternetArchive)
        .put("include_wikimedia", includeWikimedia)
        .put("include_audius", includeAudius)
        .put("include_ccmixter", includeCcMixter)
        .put("updated_at", updatedAt)
}
