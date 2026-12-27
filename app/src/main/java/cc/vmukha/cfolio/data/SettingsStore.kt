package cc.vmukha.cfolio.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

data class Settings(
    val serverUrl: String,
    val username: String,
    val biometricEnabled: Boolean,
    val encryptedCredentials: String?,
    val credentialsIv: String?,
)

/** Хранит только несекретные настройки и зашифрованный ключом Keystore блоб с учётными данными. */
class SettingsStore(private val context: Context) {
    private object K {
        val server = stringPreferencesKey("server_url")
        val user = stringPreferencesKey("username")
        val bio = booleanPreferencesKey("biometric_enabled")
        val blob = stringPreferencesKey("enc_credentials")
        val iv = stringPreferencesKey("enc_iv")
    }

    suspend fun load(): Settings = context.dataStore.data.map {
        Settings(
            serverUrl = it[K.server] ?: DEFAULT_SERVER,
            username = it[K.user] ?: "",
            biometricEnabled = it[K.bio] ?: false,
            encryptedCredentials = it[K.blob],
            credentialsIv = it[K.iv],
        )
    }.first()

    suspend fun saveLogin(serverUrl: String, username: String) {
        context.dataStore.edit { it[K.server] = serverUrl; it[K.user] = username }
    }

    suspend fun saveBiometric(blob: String, iv: String) {
        context.dataStore.edit { it[K.blob] = blob; it[K.iv] = iv; it[K.bio] = true }
    }

    suspend fun clearBiometric() {
        context.dataStore.edit { it.remove(K.blob); it.remove(K.iv); it[K.bio] = false }
    }

    companion object { const val DEFAULT_SERVER = "https://cfolio.vmukha.cc" }
}
