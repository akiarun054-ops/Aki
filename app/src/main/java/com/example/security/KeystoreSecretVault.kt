package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.cineForgePrefs: DataStore<Preferences> by preferencesDataStore(name = "cineforge_settings")

/**
 * Hardware-backed Android Keystore AES-256-GCM vault for bring-your-own API keys.
 * Keys are encrypted at rest and never written to logs or transmitted except to the user's chosen provider.
 */
class KeystoreSecretVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _configuredProviders = MutableStateFlow(loadConfiguredProviderIds())
    val configuredProviders: StateFlow<Set<String>> = _configuredProviders.asStateFlow()

    fun saveKey(providerId: String, rawApiKey: String) {
        val trimmed = rawApiKey.trim()
        if (trimmed.isEmpty()) {
            deleteKey(providerId)
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(trimmed.toByteArray(StandardCharsets.UTF_8))
        val payload = "${Base64.encodeToString(iv, Base64.NO_WRAP)}:${Base64.encodeToString(ciphertext, Base64.NO_WRAP)}"
        val last4 = trimmed.takeLast(4)
        prefs.edit()
            .putString(keyPref(providerId), payload)
            .putString(maskPref(providerId), "••••••••$last4")
            .apply()
        _configuredProviders.value = loadConfiguredProviderIds()
    }

    fun getKey(providerId: String): String? {
        val payload = prefs.getString(keyPref(providerId), null) ?: return null
        val parts = payload.split(":")
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        }.getOrNull()
    }

    fun hasKey(providerId: String): Boolean = prefs.contains(keyPref(providerId))

    fun getMaskedPreview(providerId: String): String? = prefs.getString(maskPref(providerId), null)

    fun deleteKey(providerId: String) {
        prefs.edit()
            .remove(keyPref(providerId))
            .remove(maskPref(providerId))
            .apply()
        _configuredProviders.value = loadConfiguredProviderIds()
    }

    private fun loadConfiguredProviderIds(): Set<String> {
        return prefs.all.keys
            .filter { it.startsWith(KEY_PREFIX) }
            .map { it.removePrefix(KEY_PREFIX) }
            .toSet()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun keyPref(providerId: String) = "$KEY_PREFIX$providerId"
    private fun maskPref(providerId: String) = "mask_$providerId"

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "cineforge_provider_vault_aes256"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "cineforge_encrypted_vault"
        private const val KEY_PREFIX = "enc_key_"
    }
}

/**
 * Strictly in-memory session-only face consent registry.
 * Never persisted to Room, DataStore, or disk per safety & privacy spec.
 */
class FaceConsentSessionStore {
    private val _consentedUris = MutableStateFlow<Set<String>>(emptySet())
    val consentedUris: StateFlow<Set<String>> = _consentedUris.asStateFlow()

    fun setConsent(mediaUri: String, granted: Boolean) {
        _consentedUris.value = if (granted) {
            _consentedUris.value + mediaUri
        } else {
            _consentedUris.value - mediaUri
        }
    }

    fun hasConsent(mediaUri: String): Boolean = _consentedUris.value.contains(mediaUri)

    fun clearSession() {
        _consentedUris.value = emptySet()
    }
}

data class NleKeymap(
    val playPause: String = "Space",
    val shuttleReverse: String = "J",
    val shuttleStop: String = "K",
    val shuttleForward: String = "L",
    val razorSplit: String = "C",
    val selectTool: String = "V",
    val rippleDelete: String = "X",
    val undo: String = "Ctrl+Z",
    val redo: String = "Ctrl+Shift+Z"
)

data class AppPreferences(
    val localServerUrl: String = "http://10.0.2.2:8188",
    val cacheLimitMb: Int = 512,
    val proxyPreviewEnabled: Boolean = true,
    val safeAreaGuidesEnabled: Boolean = false,
    val telemetryOptIn: Boolean = false,
    val defaultVisibleAiLabel: Boolean = true,
    val keymap: NleKeymap = NleKeymap()
)

class AppSettingsStore(private val context: Context) {
    private object Keys {
        val LOCAL_SERVER_URL = stringPreferencesKey("local_server_url")
        val CACHE_LIMIT_MB = intPreferencesKey("cache_limit_mb")
        val PROXY_PREVIEW = booleanPreferencesKey("proxy_preview")
        val SAFE_GUIDES = booleanPreferencesKey("safe_guides")
        val TELEMETRY_OPT_IN = booleanPreferencesKey("telemetry_opt_in")
        val VISIBLE_AI_LABEL = booleanPreferencesKey("visible_ai_label")
        val KEY_PLAY_PAUSE = stringPreferencesKey("key_play_pause")
        val KEY_SPLIT = stringPreferencesKey("key_split")
        val KEY_SELECT = stringPreferencesKey("key_select")
        val KEY_RIPPLE = stringPreferencesKey("key_ripple")
    }

    val preferences: Flow<AppPreferences> = context.cineForgePrefs.data.map { prefs ->
        AppPreferences(
            localServerUrl = prefs[Keys.LOCAL_SERVER_URL] ?: "http://10.0.2.2:8188",
            cacheLimitMb = prefs[Keys.CACHE_LIMIT_MB] ?: 512,
            proxyPreviewEnabled = prefs[Keys.PROXY_PREVIEW] ?: true,
            safeAreaGuidesEnabled = prefs[Keys.SAFE_GUIDES] ?: false,
            telemetryOptIn = prefs[Keys.TELEMETRY_OPT_IN] ?: false,
            defaultVisibleAiLabel = prefs[Keys.VISIBLE_AI_LABEL] ?: true,
            keymap = NleKeymap(
                playPause = prefs[Keys.KEY_PLAY_PAUSE] ?: "Space",
                razorSplit = prefs[Keys.KEY_SPLIT] ?: "C",
                selectTool = prefs[Keys.KEY_SELECT] ?: "V",
                rippleDelete = prefs[Keys.KEY_RIPPLE] ?: "X"
            )
        )
    }

    suspend fun setLocalServerUrl(url: String) {
        context.cineForgePrefs.edit { it[Keys.LOCAL_SERVER_URL] = url.trim() }
    }

    suspend fun setCacheLimitMb(mb: Int) {
        context.cineForgePrefs.edit { it[Keys.CACHE_LIMIT_MB] = mb.coerceIn(64, 8192) }
    }

    suspend fun setProxyPreview(enabled: Boolean) {
        context.cineForgePrefs.edit { it[Keys.PROXY_PREVIEW] = enabled }
    }

    suspend fun setSafeGuides(enabled: Boolean) {
        context.cineForgePrefs.edit { it[Keys.SAFE_GUIDES] = enabled }
    }

    suspend fun setTelemetryOptIn(enabled: Boolean) {
        context.cineForgePrefs.edit { it[Keys.TELEMETRY_OPT_IN] = enabled }
    }

    suspend fun setDefaultVisibleAiLabel(enabled: Boolean) {
        context.cineForgePrefs.edit { it[Keys.VISIBLE_AI_LABEL] = enabled }
    }

    suspend fun updateKeymap(playPause: String, split: String, select: String, ripple: String) {
        context.cineForgePrefs.edit {
            it[Keys.KEY_PLAY_PAUSE] = playPause.trim().ifBlank { "Space" }
            it[Keys.KEY_SPLIT] = split.trim().ifBlank { "C" }
            it[Keys.KEY_SELECT] = select.trim().ifBlank { "V" }
            it[Keys.KEY_RIPPLE] = ripple.trim().ifBlank { "X" }
        }
    }
}
