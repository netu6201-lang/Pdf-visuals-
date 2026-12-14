package com.example.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.archiveSettingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "visual_archive_settings"
)

enum class BridgeProtocol(val label: String, val description: String) {
    C3PO_QUEUE(
        label = "C-3PO MCP Queue",
        description = "Pure C-3PO local queue (127.0.0.1:8787) — sends prev/current/next page + image snapshot to C-3PO & syncs rich 3D analysis back."
    ),
    OPENCODE_CUSTOM(
        label = "Custom REST Bridge",
        description = "Direct synchronous HTTP bridge (/health, /models, /analyze, /ask)"
    ),
    OPENAI_COMPATIBLE(
        label = "OpenAI-Compatible Local",
        description = "Standard local HTTP API (/v1/models, /v1/chat/completions)"
    )
}

data class BridgeSettings(
    val endpointUrl: String = "http://127.0.0.1:8787",
    val protocol: BridgeProtocol = BridgeProtocol.C3PO_QUEUE,
    val authToken: String = "",
    val selectedModel: String = "c3po-deep-vision",
    val timeoutSeconds: Int = 240,
    val enableStreaming: Boolean = false,
    val useMockProvider: Boolean = false,
    val darkTheme: Boolean = true,
    val bridgeConfigured: Boolean = true
) {
    val hasAuthToken: Boolean get() = authToken.isNotBlank()
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val ENDPOINT_URL = stringPreferencesKey("bridge_endpoint_url")
        val PROTOCOL = stringPreferencesKey("bridge_protocol")
        val ENCRYPTED_TOKEN = stringPreferencesKey("bridge_encrypted_token")
        val SELECTED_MODEL = stringPreferencesKey("bridge_selected_model")
        val TIMEOUT_SECONDS = intPreferencesKey("bridge_timeout_seconds")
        val ENABLE_STREAMING = booleanPreferencesKey("bridge_enable_streaming")
        val USE_MOCK_PROVIDER = booleanPreferencesKey("use_mock_provider")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val BRIDGE_CONFIGURED = booleanPreferencesKey("bridge_configured")
    }

    val settingsFlow: Flow<BridgeSettings> = context.archiveSettingsStore.data.map { prefs ->
        val protocol = runCatching {
            BridgeProtocol.valueOf(prefs[Keys.PROTOCOL] ?: BridgeProtocol.C3PO_QUEUE.name)
        }.getOrDefault(BridgeProtocol.C3PO_QUEUE)

        BridgeSettings(
            endpointUrl = prefs[Keys.ENDPOINT_URL] ?: "http://127.0.0.1:8787",
            protocol = protocol,
            authToken = CryptoVault.decrypt(prefs[Keys.ENCRYPTED_TOKEN].orEmpty()),
            selectedModel = prefs[Keys.SELECTED_MODEL]?.ifBlank { "c3po-deep-vision" } ?: "c3po-deep-vision",
            timeoutSeconds = (prefs[Keys.TIMEOUT_SECONDS] ?: 240).coerceIn(15, 300),
            enableStreaming = prefs[Keys.ENABLE_STREAMING] ?: false,
            useMockProvider = prefs[Keys.USE_MOCK_PROVIDER] ?: false,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            bridgeConfigured = prefs[Keys.BRIDGE_CONFIGURED] ?: true
        )
    }

    suspend fun saveBridgeSettings(
        endpointUrl: String,
        protocol: BridgeProtocol,
        authToken: String,
        selectedModel: String,
        timeoutSeconds: Int,
        enableStreaming: Boolean,
        useMockProvider: Boolean,
        markConfigured: Boolean = true
    ) {
        val sanitizedUrl = endpointUrl.trim().trimEnd('/')
        val encrypted = CryptoVault.encrypt(authToken.trim())
        context.archiveSettingsStore.edit { prefs ->
            prefs[Keys.ENDPOINT_URL] = sanitizedUrl.ifBlank { "http://127.0.0.1:8787" }
            prefs[Keys.PROTOCOL] = protocol.name
            prefs[Keys.ENCRYPTED_TOKEN] = encrypted
            prefs[Keys.SELECTED_MODEL] = selectedModel.trim().ifBlank { "c3po-deep-vision" }
            prefs[Keys.TIMEOUT_SECONDS] = timeoutSeconds.coerceIn(15, 300)
            prefs[Keys.ENABLE_STREAMING] = enableStreaming
            prefs[Keys.USE_MOCK_PROVIDER] = useMockProvider
            if (markConfigured) {
                prefs[Keys.BRIDGE_CONFIGURED] = true
            }
        }
    }

    suspend fun setSelectedModel(modelId: String) {
        context.archiveSettingsStore.edit { prefs ->
            prefs[Keys.SELECTED_MODEL] = modelId.trim()
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.archiveSettingsStore.edit { prefs ->
            prefs[Keys.DARK_THEME] = enabled
        }
    }

    suspend fun setUseMockProvider(enabled: Boolean) {
        context.archiveSettingsStore.edit { prefs ->
            prefs[Keys.USE_MOCK_PROVIDER] = enabled
            if (enabled) prefs[Keys.BRIDGE_CONFIGURED] = true
        }
    }
}
