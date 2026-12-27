package cc.vmukha.cfolio.ui.login

import android.security.keystore.KeyPermanentlyInvalidatedException
import android.util.Base64
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cc.vmukha.cfolio.CfolioApp
import cc.vmukha.cfolio.auth.BiometricAuth
import cc.vmukha.cfolio.auth.BiometricResult
import cc.vmukha.cfolio.auth.CryptoManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

data class LoginState(
    val loaded: Boolean = false,
    val server: String = "",
    val username: String = "",
    val password: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    val biometricSaved: Boolean = false,
    val offerBiometric: Boolean = false,
    val loggedIn: Boolean = false,
)

class LoginViewModel(private val app: CfolioApp) : ViewModel() {
    private val _state = MutableStateFlow(LoginState())
    val state: StateFlow<LoginState> = _state
    private var autoPromptShown = false

    init {
        viewModelScope.launch {
            val s = app.settings.load()
            _state.update {
                it.copy(loaded = true, server = s.serverUrl, username = s.username,
                    biometricSaved = s.biometricEnabled && s.encryptedCredentials != null)
            }
        }
    }

    fun onServer(v: String) = _state.update { it.copy(server = v, error = null) }
    fun onUsername(v: String) = _state.update { it.copy(username = v, error = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, error = null) }

    fun shouldAutoPrompt(): Boolean {
        val s = _state.value
        if (!s.loaded || !s.biometricSaved || autoPromptShown) return false
        autoPromptShown = true
        return true
    }

    fun loginWithPassword(activity: FragmentActivity) {
        val s = _state.value
        if (s.username.isBlank() || s.password.isEmpty()) {
            _state.update { it.copy(error = "Введите логин и пароль") }; return
        }
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try {
                app.auth.login(s.server, s.username, s.password)
                val offer = !s.biometricSaved && BiometricAuth.isAvailable(activity)
                _state.update { it.copy(busy = false, offerBiometric = offer, loggedIn = !offer) }
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = describe(e)) }
            }
        }
    }

    fun loginWithBiometric(activity: FragmentActivity) {
        viewModelScope.launch {
            val iv = app.settings.load().credentialsIv ?: return@launch
            val cipher = try {
                CryptoManager.decryptCipher(Base64.decode(iv, Base64.NO_WRAP))
            } catch (e: KeyPermanentlyInvalidatedException) {
                app.auth.disableBiometric()
                _state.update { it.copy(biometricSaved = false,
                    error = "Биометрия на устройстве изменилась. Войдите по паролю и включите её снова.") }
                return@launch
            }
            when (val r = BiometricAuth.authenticate(activity, cipher, "Вход в cfolio")) {
                is BiometricResult.Success -> {
                    _state.update { it.copy(busy = true, error = null) }
                    try {
                        app.auth.loginWithBiometric(r.cipher)
                        _state.update { it.copy(busy = false, loggedIn = true) }
                    } catch (e: HttpException) {
                        if (e.code() == 401) app.auth.disableBiometric()
                        _state.update { it.copy(busy = false, biometricSaved = e.code() != 401 && it.biometricSaved,
                            error = if (e.code() == 401) "Пароль изменился. Войдите по паролю." else describe(e)) }
                    } catch (e: Exception) {
                        _state.update { it.copy(busy = false, error = describe(e)) }
                    }
                }
                is BiometricResult.Error -> _state.update { it.copy(error = r.message) }
                BiometricResult.Cancelled -> Unit
            }
        }
    }

    fun enableBiometric(activity: FragmentActivity) {
        viewModelScope.launch {
            val s = _state.value
            when (val r = BiometricAuth.authenticate(activity, CryptoManager.encryptCipher(),
                "Включить вход по биометрии", "Подтвердите, чтобы сохранить данные входа")) {
                is BiometricResult.Success -> {
                    app.auth.enableBiometric(r.cipher, s.username, s.password)
                    _state.update { it.copy(offerBiometric = false, biometricSaved = true, password = "", loggedIn = true) }
                }
                else -> skipBiometric()
            }
        }
    }

    fun skipBiometric() = _state.update { it.copy(offerBiometric = false, password = "", loggedIn = true) }

    fun forgetBiometric() {
        viewModelScope.launch {
            app.auth.disableBiometric()
            _state.update { it.copy(biometricSaved = false) }
        }
    }

    private fun describe(e: Exception): String = when (e) {
        is HttpException -> if (e.code() == 401) "Неверный логин или пароль" else "Ошибка сервера: ${e.code()}"
        is IOException -> "Нет связи с сервером"
        is IllegalArgumentException -> "Некорректный адрес сервера"
        else -> e.message ?: e.javaClass.simpleName
    }

    companion object {
        fun factory(app: CfolioApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { LoginViewModel(app) }
        }
    }
}
