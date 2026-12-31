package cc.vmukha.cfolio.ui.account

import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cc.vmukha.cfolio.auth.AuthRepository
import cc.vmukha.cfolio.auth.BiometricAuth
import cc.vmukha.cfolio.auth.BiometricResult
import cc.vmukha.cfolio.auth.CryptoManager
import cc.vmukha.cfolio.data.ChangePasswordRequest
import cc.vmukha.cfolio.ui.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class AccountState(
    val old: String = "",
    val new: String = "",
    val repeat: String = "",
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val unauthorized: Boolean = false,
) {
    val valid get() = old.isNotEmpty() && new.length >= MIN_LEN && new == repeat && new != old
    companion object { const val MIN_LEN = 8 }
}

class AccountViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(AccountState())
    val state: StateFlow<AccountState> = _state
    val username: String get() = auth.user?.username ?: ""

    fun onOld(v: String) = _state.update { it.copy(old = v, error = null) }
    fun onNew(v: String) = _state.update { it.copy(new = v, error = null) }
    fun onRepeat(v: String) = _state.update { it.copy(repeat = v, error = null) }
    fun clearMessage() = _state.update { it.copy(message = null) }

    fun change(activity: FragmentActivity) {
        val s = _state.value
        if (!s.valid) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try {
                auth.api().changeMyPassword(ChangePasswordRequest(s.old, s.new))
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                // 401 с JSON {"error":"incorrect password"} — неверный текущий пароль;
                // 401 с текстом "unauthorized" от middleware — истёкшая сессия.
                val body = (e as? HttpException)?.response()?.errorBody()?.string().orEmpty()
                val wrongOld = e is HttpException && e.code() == 401 && body.contains("incorrect password")
                val expired = e is HttpException && e.code() == 401 && !wrongOld
                _state.update { it.copy(busy = false, unauthorized = expired,
                    error = if (wrongOld) "Неверный текущий пароль" else e.userMessage()) }
                return@launch
            }
            // Пароль сменён. Сохранённые для биометрии данные устарели — пересохраняем.
            val msg = if (auth.biometricEnabled()) updateBiometric(activity, s.new) else "Пароль изменён"
            _state.value = AccountState(message = msg)
        }
    }

    private suspend fun updateBiometric(activity: FragmentActivity, newPassword: String): String {
        val r = BiometricAuth.authenticate(activity, CryptoManager.encryptCipher(),
            "Обновить вход по биометрии", "Подтвердите, чтобы сохранить новый пароль")
        return if (r is BiometricResult.Success) {
            auth.enableBiometric(r.cipher, username, newPassword)
            "Пароль изменён, вход по биометрии обновлён"
        } else {
            auth.disableBiometric()
            "Пароль изменён. Вход по биометрии отключён — включите его при следующем входе"
        }
    }

    companion object {
        fun factory(auth: AuthRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { AccountViewModel(auth) }
        }
    }
}
