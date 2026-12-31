package cc.vmukha.cfolio.auth

import android.util.Base64
import cc.vmukha.cfolio.data.ApiFactory
import cc.vmukha.cfolio.data.CfolioApi
import cc.vmukha.cfolio.data.LoginRequest
import cc.vmukha.cfolio.data.SettingsStore
import cc.vmukha.cfolio.data.User
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.crypto.Cipher

@Serializable
private data class StoredCredentials(val username: String, val password: String)

/** Токен хранится только в памяти; JWT живёт 24 ч, при истечении — повторный вход по биометрии. */
class AuthRepository(private val settings: SettingsStore) {
    @Volatile var token: String? = null
        private set
    @Volatile var user: User? = null
        private set
    private var api: CfolioApi? = null
    @Volatile var baseUrl: String? = null
        private set

    fun api(): CfolioApi = api ?: error("not logged in")

    suspend fun login(serverUrl: String, username: String, password: String): User {
        val base = ApiFactory.normalizeBaseUrl(serverUrl)
        val client = ApiFactory.create(base) { token }
        val resp = client.login(LoginRequest(username.trim(), password))
        token = resp.token
        user = resp.user
        api = client
        baseUrl = base
        settings.saveLogin(base, username.trim())
        return resp.user
    }

    fun logout() { token = null; user = null; api = null; baseUrl = null }

    /** Шифрует логин/пароль cipher-ом, разблокированным биометрией, и сохраняет. */
    suspend fun enableBiometric(cipher: Cipher, username: String, password: String) {
        val plain = Json.encodeToString(StoredCredentials(username.trim(), password)).toByteArray()
        val enc = cipher.doFinal(plain)
        settings.saveBiometric(
            Base64.encodeToString(enc, Base64.NO_WRAP),
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP),
        )
    }

    /** Расшифровывает сохранённые учётные данные и входит. */
    suspend fun loginWithBiometric(cipher: Cipher): User {
        val s = settings.load()
        val blob = Base64.decode(s.encryptedCredentials ?: error("нет данных"), Base64.NO_WRAP)
        val creds = Json.decodeFromString<StoredCredentials>(String(cipher.doFinal(blob)))
        return login(s.serverUrl, creds.username, creds.password)
    }

    suspend fun biometricEnabled(): Boolean = settings.load().let { it.biometricEnabled && it.encryptedCredentials != null }

    suspend fun disableBiometric() {
        settings.clearBiometric()
        CryptoManager.deleteKey()
    }
}
