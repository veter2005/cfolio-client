package cc.vmukha.cfolio.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cc.vmukha.cfolio.auth.AuthRepository
import cc.vmukha.cfolio.data.AdminCreateUserRequest
import cc.vmukha.cfolio.data.AdminPasswordRequest
import cc.vmukha.cfolio.data.CreateInviteRequest
import cc.vmukha.cfolio.data.Invite
import cc.vmukha.cfolio.data.ProviderHealth
import cc.vmukha.cfolio.data.User
import cc.vmukha.cfolio.ui.isUnauthorized
import cc.vmukha.cfolio.ui.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AdminTab(val label: String) { USERS("Пользователи"), INVITES("Приглашения"), PROVIDERS("Источники") }

data class AdminState(
    val tab: AdminTab = AdminTab.USERS,
    val loading: Boolean = false,
    val users: List<User> = emptyList(),
    val invites: List<Invite> = emptyList(),
    val providers: List<ProviderHealth> = emptyList(),
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val createdInvite: Invite? = null,
    val unauthorized: Boolean = false,
)

class AdminViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(AdminState())
    val state: StateFlow<AdminState> = _state
    val myId: Long? get() = auth.user?.id
    val serverUrl: String get() = auth.baseUrl ?: ""

    init { load() }

    fun selectTab(t: AdminTab) { _state.update { it.copy(tab = t, error = null) }; load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val api = auth.api()
                when (_state.value.tab) {
                    AdminTab.USERS -> { val u = api.adminUsers(); _state.update { it.copy(users = u) } }
                    AdminTab.INVITES -> { val i = api.adminInvites(); _state.update { it.copy(invites = i) } }
                    AdminTab.PROVIDERS -> { val p = api.adminProviders(); _state.update { it.copy(providers = p) } }
                }
                _state.update { it.copy(loading = false) }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { fail(e) }
        }
    }

    fun createUser(username: String, password: String, isAdmin: Boolean, onOk: () -> Unit) =
        op("Пользователь $username создан", onOk) { auth.api().adminCreateUser(AdminCreateUserRequest(username.trim(), password, isAdmin)) }

    fun deleteUser(u: User) = op("Пользователь ${u.username} удалён") { auth.api().adminDeleteUser(u.id) }

    fun resetPassword(u: User, password: String, onOk: () -> Unit) =
        op("Пароль ${u.username} изменён", onOk) { auth.api().adminResetPassword(u.id, AdminPasswordRequest(password)) }

    fun createInvite(hours: Int, onOk: () -> Unit) = op(null, onOk) {
        val inv = auth.api().adminCreateInvite(CreateInviteRequest(hours))
        _state.update { it.copy(createdInvite = inv) }
    }

    fun revokeInvite(i: Invite) = op("Приглашение отозвано") { auth.api().adminRevokeInvite(i.token) }

    fun dismissCreatedInvite() = _state.update { it.copy(createdInvite = null) }
    fun clearMessage() = _state.update { it.copy(message = null) }

    fun inviteLink(i: Invite) = serverUrl.trimEnd('/') + "/?invite=" + i.token

    private fun op(success: String?, onOk: () -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try {
                block()
                _state.update { it.copy(busy = false, message = success) }
                onOk()
                load()
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { fail(e) }
        }
    }

    private fun fail(e: Exception) = _state.update {
        it.copy(loading = false, busy = false, error = e.userMessage(), unauthorized = e.isUnauthorized())
    }

    companion object {
        fun factory(auth: AuthRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { AdminViewModel(auth) }
        }
    }
}
