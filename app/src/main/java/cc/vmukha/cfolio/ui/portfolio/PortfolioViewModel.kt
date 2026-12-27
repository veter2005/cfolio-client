package cc.vmukha.cfolio.ui.portfolio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cc.vmukha.cfolio.auth.AuthRepository
import cc.vmukha.cfolio.data.HistoryPoint
import cc.vmukha.cfolio.data.AssetWithPrice
import cc.vmukha.cfolio.data.Portfolio
import cc.vmukha.cfolio.data.UpdateAssetRequest
import cc.vmukha.cfolio.ui.isUnauthorized
import cc.vmukha.cfolio.ui.userMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.time.Duration
import java.time.OffsetDateTime

/** Изменение за период: абсолютное и в процентах; null — нет данных. */
data class Change(val abs: Double, val pct: Double)

data class PortfolioState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val portfolio: Portfolio? = null,
    val period: Period = Period.D1,
    val periodLoading: Boolean = false,
    val totalChange: Change? = null,
    val assetChanges: Map<String, Change> = emptyMap(),
    val error: String? = null,
    val unauthorized: Boolean = false,
    val editing: AssetWithPrice? = null,
    val editBusy: Boolean = false,
    val editError: String? = null,
)

class PortfolioViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(PortfolioState())
    val state: StateFlow<PortfolioState> = _state
    private var periodJob: Job? = null

    init { load(initial = true) }

    fun refresh() = load(initial = false)

    private fun load(initial: Boolean) {
        viewModelScope.launch {
            _state.update { it.copy(loading = initial, refreshing = !initial, error = null) }
            try {
                val p = auth.api().portfolio()
                _state.update { it.copy(loading = false, refreshing = false, portfolio = p) }
                computePeriod(_state.value.period)
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    fun startEdit(a: AssetWithPrice) = _state.update { it.copy(editing = a, editError = null) }
    fun cancelEdit() = _state.update { it.copy(editing = null, editError = null) }

    fun saveAmount(amount: Double) = editOp { auth.api().updateAsset(it.id, UpdateAssetRequest(amount)) }
    fun deleteAsset() = editOp { auth.api().deleteAsset(it.id) }

    private fun editOp(op: suspend (AssetWithPrice) -> Unit) {
        val a = _state.value.editing ?: return
        viewModelScope.launch {
            _state.update { it.copy(editBusy = true, editError = null) }
            try {
                op(a)
                _state.update { it.copy(editBusy = false, editing = null) }
                refresh()
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) {
                _state.update { it.copy(editBusy = false, editError = e.userMessage(), unauthorized = e.isUnauthorized()) }
            }
        }
    }

    fun selectPeriod(p: Period) {
        if (p == _state.value.period) return
        _state.update { it.copy(period = p) }
        computePeriod(p)
    }

    private fun computePeriod(period: Period) {
        val portfolio = _state.value.portfolio ?: return
        periodJob?.cancel()
        if (period == Period.D1) {
            // 24ч считает бэкенд.
            val total = portfolio.totalValue
            val prev = total / (1 + portfolio.change24h / 100)
            _state.update { st ->
                st.copy(
                    periodLoading = false,
                    totalChange = Change(total - prev, portfolio.change24h),
                    assetChanges = portfolio.assets.associate { a ->
                        val prevA = a.value / (1 + a.change24h / 100)
                        a.coinId to Change(a.value - prevA, a.change24h)
                    },
                )
            }
            return
        }
        val days = period.days ?: maxDays(portfolio)
        periodJob = viewModelScope.launch {
            _state.update { it.copy(periodLoading = true, totalChange = null, assetChanges = emptyMap()) }
            try {
                val api = auth.api()
                val coins = portfolio.assets.map { it.coinId }.distinct()
                val (total, perCoin) = coroutineScope {
                    val t = async { runCatching { api.coinHistory(days) }.getOrNull() }
                    val c = coins.map { id -> async { id to runCatching { api.coinHistory(days, id) }.getOrNull() } }
                    t.await() to c.awaitAll()
                }
                _state.update { st ->
                    st.copy(
                        periodLoading = false,
                        totalChange = total?.let { changeOf(it, portfolio.totalValue) },
                        assetChanges = perCoin.mapNotNull { (id, pts) ->
                            val now = portfolio.assets.filter { it.coinId == id }.sumOf { it.value }
                            pts?.let { changeOf(it, now) }?.let { id to it }
                        }.toMap(),
                    )
                }
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    /** Изменение от первой точки истории к текущей стоимости. */
    private fun changeOf(points: List<HistoryPoint>, now: Double): Change? {
        val start = points.minByOrNull { it.timestamp }?.value ?: return null
        if (start <= 0) return null
        return Change(now - start, (now - start) / start * 100)
    }

    /** MAX: с даты самого раннего добавленного актива. */
    private fun maxDays(p: Portfolio): Int {
        val earliest = p.assets.mapNotNull { a ->
            a.addedAt?.let { runCatching { OffsetDateTime.parse(it) }.getOrNull() }
        }.minOrNull() ?: return 365
        return Duration.between(earliest, OffsetDateTime.now()).toDays().toInt().coerceAtLeast(1) + 1
    }

    private fun fail(e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        val unauthorized = e is HttpException && e.code() == 401
        _state.update {
            it.copy(loading = false, refreshing = false, periodLoading = false, unauthorized = unauthorized,
                error = e.userMessage())
        }
    }

    companion object {
        fun factory(auth: AuthRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { PortfolioViewModel(auth) }
        }
    }
}
