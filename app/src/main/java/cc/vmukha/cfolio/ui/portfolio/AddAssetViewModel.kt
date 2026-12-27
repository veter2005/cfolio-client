package cc.vmukha.cfolio.ui.portfolio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cc.vmukha.cfolio.auth.AuthRepository
import cc.vmukha.cfolio.data.AddAssetRequest
import cc.vmukha.cfolio.data.CoinInfo
import cc.vmukha.cfolio.ui.isUnauthorized
import cc.vmukha.cfolio.ui.parseAmount
import cc.vmukha.cfolio.ui.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddAssetState(
    val query: String = "",
    val searching: Boolean = false,
    val results: List<CoinInfo> = emptyList(),
    val selected: CoinInfo? = null,
    val amount: String = "",
    val saving: Boolean = false,
    val error: String? = null,
    val done: Boolean = false,
    val unauthorized: Boolean = false,
)

class AddAssetViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(AddAssetState())
    val state: StateFlow<AddAssetState> = _state
    private var searchJob: Job? = null

    fun onQuery(q: String) {
        _state.update { it.copy(query = q, error = null) }
        searchJob?.cancel()
        if (q.trim().length < 2) { _state.update { it.copy(results = emptyList(), searching = false) }; return }
        searchJob = viewModelScope.launch {
            delay(350)
            _state.update { it.copy(searching = true) }
            try {
                val r = auth.api().search(q.trim())
                _state.update { it.copy(searching = false, results = r) }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                _state.update { it.copy(searching = false, error = e.userMessage(), unauthorized = e.isUnauthorized()) }
            }
        }
    }

    fun select(c: CoinInfo?) = _state.update { it.copy(selected = c, error = null) }
    fun onAmount(v: String) = _state.update { it.copy(amount = v, error = null) }

    fun save() {
        val s = _state.value
        val coin = s.selected ?: return
        val amount = parseAmount(s.amount) ?: run { _state.update { it.copy(error = "Введите количество больше нуля") }; return }
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null) }
            try {
                auth.api().addAsset(AddAssetRequest(coin.id, coin.symbol, coin.name, amount))
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = e.userMessage(), unauthorized = e.isUnauthorized()) }
            }
        }
    }

    companion object {
        fun factory(auth: AuthRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { AddAssetViewModel(auth) }
        }
    }
}
