package cc.vmukha.cfolio.ui.portfolio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cc.vmukha.cfolio.auth.AuthRepository
import cc.vmukha.cfolio.data.AssetWithPrice
import cc.vmukha.cfolio.data.HistoryPoint
import cc.vmukha.cfolio.data.UpdateAssetRequest
import cc.vmukha.cfolio.ui.isUnauthorized
import cc.vmukha.cfolio.ui.userMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AssetDetailState(
    val coinId: String,
    val loading: Boolean = true,
    val rows: List<AssetWithPrice> = emptyList(),
    val portfolioTotal: Double = 0.0,
    val period: Period = Period.D1,
    val historyLoading: Boolean = false,
    val history: List<HistoryPoint>? = null,
    val change: Change? = null,
    val showPrice: Boolean = false,
    val error: String? = null,
    val unauthorized: Boolean = false,
    val gone: Boolean = false,
    val editing: AssetWithPrice? = null,
    val editBusy: Boolean = false,
    val editError: String? = null,
    val changed: Boolean = false,
) {
    val symbol get() = rows.firstOrNull()?.symbol?.uppercase() ?: coinId
    val name get() = rows.firstOrNull()?.name?.ifBlank { null } ?: coinId
    val amount get() = rows.sumOf { it.amount }
    val value get() = rows.sumOf { it.value }
    val price get() = rows.firstOrNull()?.currentPrice ?: 0.0
    val change24h get() = rows.firstOrNull()?.change24h ?: 0.0
}

class AssetDetailViewModel(private val auth: AuthRepository, coinId: String, initialPeriod: Period) : ViewModel() {
    private val _state = MutableStateFlow(AssetDetailState(coinId, period = initialPeriod))
    val state: StateFlow<AssetDetailState> = _state
    private var historyJob: Job? = null

    init { load() }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(error = null) }
            try {
                val p = auth.api().portfolio()
                val rows = p.assets.filter { it.coinId == _state.value.coinId }
                if (rows.isEmpty()) { _state.update { it.copy(loading = false, gone = true) }; return@launch }
                _state.update { it.copy(loading = false, rows = rows, portfolioTotal = p.totalValue) }
                loadHistory()
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { fail(e) }
        }
    }

    fun selectPeriod(p: Period) {
        if (p == _state.value.period) return
        _state.update { it.copy(period = p) }
        loadHistory()
    }

    fun togglePrice() = _state.update { it.copy(showPrice = !it.showPrice) }

    private fun loadHistory() {
        historyJob?.cancel()
        val st = _state.value
        val days = st.period.days ?: PortfolioMath.maxDays(st.rows)
        historyJob = viewModelScope.launch {
            _state.update { it.copy(historyLoading = true, history = null, change = null) }
            try {
                val pts = auth.api().coinHistory(days, st.coinId).sortedBy { it.timestamp }
                val change = if (st.period == Period.D1) {
                    PortfolioMath.change24h(st.value, st.change24h)
                } else PortfolioMath.changeOf(pts, st.value)
                _state.update { it.copy(historyLoading = false, history = pts, change = change) }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { fail(e) }
        }
    }

    fun startEdit(a: AssetWithPrice) = _state.update { it.copy(editing = a, editError = null) }
    fun cancelEdit() = _state.update { it.copy(editing = null, editError = null) }
    fun saveAmount(amount: Double) = editOp { auth.api().updateAsset(it.id, UpdateAssetRequest(amount)) }
    fun deleteRow() = editOp { auth.api().deleteAsset(it.id) }

    private fun editOp(op: suspend (AssetWithPrice) -> Unit) {
        val a = _state.value.editing ?: return
        viewModelScope.launch {
            _state.update { it.copy(editBusy = true, editError = null) }
            try {
                op(a)
                _state.update { it.copy(editBusy = false, editing = null, changed = true) }
                load()
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                _state.update { it.copy(editBusy = false, editError = e.userMessage(), unauthorized = e.isUnauthorized()) }
            }
        }
    }

    private fun fail(e: Exception) = _state.update {
        it.copy(loading = false, historyLoading = false, error = e.userMessage(), unauthorized = e.isUnauthorized())
    }

    companion object {
        fun factory(auth: AuthRepository, coinId: String, period: Period): ViewModelProvider.Factory = viewModelFactory {
            initializer { AssetDetailViewModel(auth, coinId, period) }
        }
    }
}
