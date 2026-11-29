package com.luna.hifi

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URI
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Optional Supabase Auth + PostgREST adapter. Tokens are encrypted with an Android Keystore AES key. */
class SupabaseCloudSync(private val context: Context) {
    private val cloudPrefs = context.getSharedPreferences("luna_cloud", Context.MODE_PRIVATE)
    private val securePrefs = context.getSharedPreferences("luna_secure_session", Context.MODE_PRIVATE)

    data class Account(val userId: String, val email: String?)

    fun saveProject(url: String, anonKey: String) {
        val normalized = url.trim().trimEnd('/')
        val parsed = runCatching { URI(normalized) }.getOrNull()
        require(
            parsed != null && parsed.scheme?.equals("https", ignoreCase = true) == true &&
                !parsed.host.isNullOrBlank() && parsed.rawUserInfo == null &&
                parsed.rawQuery == null && parsed.rawFragment == null &&
                (parsed.rawPath.isNullOrEmpty() || parsed.rawPath == "/")
        ) { "Укажи HTTPS URL проекта Supabase без пути, параметров и логина/пароля." }
        require(anonKey.isNotBlank() && !anonKey.contains('\n') && !anonKey.contains('\r')) {
            "Вставь корректный Supabase publishable / anon key."
        }
        cloudPrefs.edit().putString("url", normalized).putString("anon_key", anonKey.trim()).apply()
    }

    fun projectUrl(): String = cloudPrefs.getString("url", "").orEmpty()
    fun anonKey(): String = cloudPrefs.getString("anon_key", "").orEmpty()
    fun account(): Account? = runCatching {
        val json = readSession() ?: return null
        Account(json.getString("user_id"), json.optString("email").takeIf { it.isNotBlank() })
    }.getOrNull()

    fun signOut(): String {
        val session = readSession()
        val remoteRevoked = if (session != null && projectUrl().startsWith("https://") && anonKey().isNotBlank()) {
            runCatching {
                request("POST", "/auth/v1/logout?scope=local", null, useUserToken = true, sessionOverride = session)
            }.isSuccess
        } else false
        securePrefs.edit().remove("session").apply()
        return if (remoteRevoked) "Выход выполнен, токен сессии отозван на сервере."
        else "Локальная облачная сессия удалена. Серверный выход не удалось подтвердить."
    }

    fun signIn(email: String, password: String) {
        require(email.contains('@')) { "Проверь адрес электронной почты." }
        require(password.length >= 6) { "Пароль должен содержать не менее 6 символов." }
        val body = JSONObject().put("email", email.trim()).put("password", password)
        val json = JSONObject(request("POST", "/auth/v1/token?grant_type=password", body, useUserToken = false))
        persistSession(json, email.trim())
    }

    fun signUp(email: String, password: String) {
        require(email.contains('@')) { "Проверь адрес электронной почты." }
        require(password.length >= 8) { "Для регистрации используй пароль не короче 8 символов." }
        val body = JSONObject().put("email", email.trim()).put("password", password)
        val json = JSONObject(request("POST", "/auth/v1/signup", body, useUserToken = false))
        if (json.has("access_token")) {
            persistSession(json, email.trim())
        } else {
            throw IllegalStateException("Аккаунт создан. Подтверди почту по письму от Supabase, затем войди в LUNA.")
        }
    }

    fun sync(preferences: AppPreferences): String {
        val session = validSession()
        val userId = session.getString("user_id")
        val query = "/rest/v1/luna_user_settings?select=*&user_id=eq.${enc(userId)}"
        val remoteArray = JSONArray(request("GET", query, null, useUserToken = true, sessionOverride = session))
        val now = System.currentTimeMillis()
        if (remoteArray.length() == 0) {
            push(preferences, userId, maxOf(now, preferences.lastLocalChange), session)
            return "Настройки загружены в облако."
        }

        val remote = remoteArray.getJSONObject(0)
        val remoteTime = remote.optLong("updated_at", 0L)
        if (preferences.lastLocalChange > remoteTime) {
            push(preferences, userId, maxOf(now, preferences.lastLocalChange), session)
            return "Облачная копия обновлена настройками этого устройства."
        }
        preferences.applyCloudSnapshot(remote, remoteTime)
        return "Настройки загружены из облака на это устройство."
    }

    private fun push(preferences: AppPreferences, userId: String, updatedAt: Long, session: JSONObject) {
        val body = preferences.toCloudSnapshot(userId, updatedAt)
        request(
            "POST",
            "/rest/v1/luna_user_settings?on_conflict=user_id",
            body,
            useUserToken = true,
            sessionOverride = session,
            extraHeaders = mapOf("Prefer" to "resolution=merge-duplicates,return=minimal")
        )
        preferences.markSynced(updatedAt)
    }

    private fun validSession(): JSONObject {
        val session = readSession() ?: error("Сначала войди в облачный аккаунт.")
        val expiry = session.optLong("expires_at", 0L)
        if (expiry > System.currentTimeMillis() / 1000L + 60L) return session
        val refreshToken = session.optString("refresh_token")
        if (refreshToken.isBlank()) error("Сессия истекла. Войди заново.")
        val refreshed = JSONObject(request(
            "POST",
            "/auth/v1/token?grant_type=refresh_token",
            JSONObject().put("refresh_token", refreshToken),
            useUserToken = false
        ))
        persistSession(refreshed, session.optString("email"))
        return readSession() ?: error("Не удалось обновить облачную сессию.")
    }

    private fun persistSession(response: JSONObject, email: String) {
        val user = response.optJSONObject("user") ?: error("Сервер не вернул данные пользователя.")
        val access = response.optString("access_token")
        val refresh = response.optString("refresh_token")
        require(access.isNotBlank() && refresh.isNotBlank()) {
            "Сервер не выдал сессию. Возможно, нужно подтвердить email или проверить настройки Auth."
        }
        val expiresAt = response.optLong("expires_at", System.currentTimeMillis() / 1000L + response.optLong("expires_in", 3600L))
        val session = JSONObject()
            .put("user_id", user.getString("id"))
            .put("email", user.optString("email", email))
            .put("access_token", access)
            .put("refresh_token", refresh)
            .put("expires_at", expiresAt)
        writeSession(session)
    }

    private fun request(
        method: String,
        path: String,
        body: JSONObject?,
        useUserToken: Boolean,
        sessionOverride: JSONObject? = null,
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val base = projectUrl()
        val key = anonKey()
        require(base.startsWith("https://") && key.isNotBlank()) {
            "Сначала укажи HTTPS URL и anon/publishable key проекта Supabase в настройках."
        }
        val connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 18_000
            setRequestProperty("apikey", key)
            val session = sessionOverride ?: if (useUserToken) readSession() else null
            session?.optString("access_token")?.takeIf { it.isNotBlank() }?.let {
                setRequestProperty("Authorization", "Bearer $it")
            }
            setRequestProperty("Accept", "application/json")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            extraHeaders.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        return try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) throw IllegalStateException(extractError(raw, status))
            raw
        } finally {
            connection.disconnect()
        }
    }

    private fun extractError(raw: String, status: Int): String {
        val message = runCatching {
            val json = JSONObject(raw)
            json.optString("msg").ifBlank {
                json.optString("message").ifBlank { json.optString("error_description").ifBlank { json.optString("error") } }
            }
        }.getOrDefault("")
        return "Supabase HTTP $status${if (message.isNotBlank()) ": $message" else ". Проверь URL, ключ, таблицу и RLS."}"
    }

    private fun readSession(): JSONObject? = runCatching {
        val encoded = securePrefs.getString("session", null) ?: return null
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        require(packed.size > 12) { "Повреждена сессия" }
        val iv = packed.copyOfRange(0, 12)
        val encrypted = packed.copyOfRange(12, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        JSONObject(String(cipher.doFinal(encrypted), Charsets.UTF_8))
    }.getOrNull()

    private fun writeSession(json: JSONObject) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + encrypted
        securePrefs.edit().putString("session", Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    companion object { private const val KEY_ALIAS = "luna_cloud_session_key" }
}
