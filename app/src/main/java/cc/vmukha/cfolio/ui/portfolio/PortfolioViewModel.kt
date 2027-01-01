package cc.vmukha.cfolio.ui.portfolio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cc.vmukha.cfolio.auth.AuthRepository
import cc.vmukha.cfolio.data.HistoryPoint
import cc.vmukha.cfolio.data.Portfolio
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

/** Изменение за период: абсолютное и в процентах; null — нет данных. */
data class Change(val abs: Double, val pct: Double)

enum class ChartMode { TOTAL, ASSETS }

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
    val totalSeries: List<HistoryPoint>? = null,
    val coinSeries: Map<String, List<HistoryPoint>> = emptyMap(),
    val chartMode: ChartMode = ChartMode.TOTAL,
    val chartCoins: Set<String> = emptySet(),
    val percentScale: Boolean = false,
)

class PortfolioViewModel(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(PortfolioState())
    val state: StateFlow<PortfolioState> = _state
    private var periodJob: Job? = null

    /** Поддерживает ли бэкенд /api/history/all; null — ещё не знаем. */
    private var historyAllSupported: Boolean? = null

    /** История по числу дней; сбрасывается при обновлении портфеля. */
    private val historyCache = mutableMapOf<Int, PeriodHistory>()

    private data class PeriodHistory(val total: List<HistoryPoint>?, val coins: Map<String, List<HistoryPoint>>)

    init { load(initial = true) }

    fun refresh() = load(initial = false)

    private fun load(initial: Boolean) {
        historyCache.clear()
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

    fun selectPeriod(p: Period) {
        if (p == _state.value.period) return
        _state.update { it.copy(period = p) }
        computePeriod(p)
    }

    fun setChartMode(m: ChartMode) = _state.update { st ->
        // По умолчанию в режиме активов показываем топ-3 по стоимости.
        val coins = if (m == ChartMode.ASSETS && st.chartCoins.isEmpty())
            st.portfolio?.assets?.sortedByDescending { it.value }?.map { it.coinId }?.distinct()?.take(3)?.toSet() ?: emptySet()
        else st.chartCoins
        st.copy(chartMode = m, chartCoins = coins, percentScale = if (m == ChartMode.ASSETS && coins.size > 1) true else st.percentScale)
    }

    fun toggleChartCoin(id: String) = _state.update { st ->
        val c = if (id in st.chartCoins) st.chartCoins - id else st.chartCoins + id
        st.copy(chartCoins = c)
    }

    fun togglePercent() = _state.update { it.copy(percentScale = !it.percentScale) }

    private fun computePeriod(period: Period) {
        val portfolio = _state.value.portfolio ?: return
        periodJob?.cancel()
        val days = period.days ?: PortfolioMath.maxDays(portfolio.assets)
        periodJob = viewModelScope.launch {
            val cached = historyCache[days]
            if (cached == null) {
                _state.update { it.copy(periodLoading = true, totalChange = null, assetChanges = emptyMap(),
                    totalSeries = null, coinSeries = emptyMap()) }
            }
            try {
                val coins = portfolio.assets.map { it.coinId }.distinct()
                val h = cached ?: loadHistory(days, coins).also { if (it.total != null) historyCache[days] = it }
                val total = h.total
                val series = h.coins
                val (totalChange, assetChanges) = if (period == Period.D1) {
                    // 24ч считает бэкенд.
                    PortfolioMath.change24h(portfolio.totalValue, portfolio.change24h) to portfolio.assets.associate { a ->
                        a.coinId to PortfolioMath.change24h(a.value, a.change24h)
                    }
                } else {
                    total?.let { PortfolioMath.changeOf(it, portfolio.totalValue) } to series.mapNotNull { (id, pts) ->
                        val now = portfolio.assets.filter { it.coinId == id }.sumOf { it.value }
                        PortfolioMath.changeOf(pts, now)?.let { id to it }
                    }.toMap()
                }
                _state.update { st ->
                    st.copy(periodLoading = false, totalChange = totalChange, assetChanges = assetChanges,
                        totalSeries = total, coinSeries = series)
                }
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    /**
     * Один запрос /api/history/all; если бэкенд старый (404) — 1 + N запросов к /api/history/coins.
     */
    private suspend fun loadHistory(days: Int, coins: List<String>): PeriodHistory {
        val api = auth.api()
        if (historyAllSupported != false) {
            try {
                val r = api.historyAll(days)
                historyAllSupported = true
                return PeriodHistory(r.total.sortedBy { it.timestamp },
                    r.coins.mapValues { (_, v) -> v.sortedBy { it.timestamp } })
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: retrofit2.HttpException) {
                when {
                    e.code() == 404 -> historyAllSupported = false
                    e.isUnauthorized() -> throw e
                    else -> return PeriodHistory(null, emptyMap()) // 503: нет данных ни у одного провайдера
                }
            }
        }
        return coroutineScope {
            val t = async { historyOrNull { api.coinHistory(days) } }
            val c = coins.map { id -> async { id to historyOrNull { api.coinHistory(days, id) } } }
            val total = t.await()
            PeriodHistory(total?.sortedBy { it.timestamp },
                c.awaitAll().mapNotNull { (id, pts) -> pts?.let { id to it.sortedBy { p -> p.timestamp } } }.toMap())
        }
    }

    /** Ошибка одного ряда не ломает экран, но 401 пробрасывается. */
    private suspend fun historyOrNull(block: suspend () -> List<HistoryPoint>): List<HistoryPoint>? = try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) { throw e
    } catch (e: Exception) { if (e.isUnauthorized()) throw e else null }

    private fun fail(e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        val unauthorized = e.isUnauthorized()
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
