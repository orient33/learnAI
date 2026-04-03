package com.example.learnai.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

object SettingsKeys {
    val host = stringPreferencesKey("host")
    val port = intPreferencesKey("port")
    val drawerWidthDp = intPreferencesKey("drawerWidthDp")
    val autoSpeak = intPreferencesKey("autoSpeak") // 1=true, 0=false

    // SAF Uri to the GGUF model (e.g. in Downloads/temp/llama-3.2-1b-instruct-q4_k_m.gguf)
    val localGgufModelUri = stringPreferencesKey("localGgufModelUri")

    // Copied absolute path under app-private storage, used by native code.
    val localGgufCopiedPath = stringPreferencesKey("localGgufCopiedPath")
}

data class AppSettings(
    val host: String,
    val port: Int,
    val drawerWidthDp: Int,
    val autoSpeak: Boolean,
    val localGgufModelUri: String?,
    val localGgufCopiedPath: String?,
) {
    val baseUrl: String get() = "http://${host.trim()}:${port}"
}

class SettingsStore(private val context: Context) {
    suspend fun current(): AppSettings {
        return settingsFlow.first()
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val host = prefs[SettingsKeys.host] ?: "127.0.0.1"
        val port = prefs[SettingsKeys.port] ?: 8000
        val drawerWidthDp = prefs[SettingsKeys.drawerWidthDp] ?: 320
        val autoSpeak = (prefs[SettingsKeys.autoSpeak] ?: 1) == 1
        val localGgufModelUri = prefs[SettingsKeys.localGgufModelUri]
        val localGgufCopiedPath = prefs[SettingsKeys.localGgufCopiedPath]
        AppSettings(
            host = host,
            port = port,
            drawerWidthDp = drawerWidthDp,
            autoSpeak = autoSpeak,
            localGgufModelUri = localGgufModelUri,
            localGgufCopiedPath = localGgufCopiedPath,
        )
    }

    suspend fun setHostPort(host: String, port: Int) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.host] = host
            prefs[SettingsKeys.port] = port
        }
    }

    suspend fun setDrawerWidthDp(widthDp: Int) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.drawerWidthDp] = widthDp
        }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[SettingsKeys.autoSpeak] = if (enabled) 1 else 0
        }
    }

    suspend fun setLocalGgufModelUri(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri.isNullOrBlank()) {
                prefs.remove(SettingsKeys.localGgufModelUri)
            } else {
                prefs[SettingsKeys.localGgufModelUri] = uri
            }
        }
    }

    suspend fun setLocalGgufCopiedPath(path: String?) {
        context.dataStore.edit { prefs ->
            if (path.isNullOrBlank()) {
                prefs.remove(SettingsKeys.localGgufCopiedPath)
            } else {
                prefs[SettingsKeys.localGgufCopiedPath] = path
            }
        }
    }
}
