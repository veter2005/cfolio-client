package cc.vmukha.cfolio.ui.portfolio

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import cc.vmukha.cfolio.data.HistoryPoint
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val palette = listOf(
    Color(0xFF4F7DF3), Color(0xFFF2A33A), Color(0xFF2E9E5B), Color(0xFFD64545), Color(0xFF9B59B6),
    Color(0xFF16A2B8), Color(0xFFE8618C), Color(0xFF7F8C8D),
)
private val usdShort = NumberFormat.getCurrencyInstance(Locale.US).apply { maximumFractionDigits = 2 }
private val fmtDay = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale("ru"))
private val fmtDate = DateTimeFormatter.ofPattern("d MMM yyyy", Locale("ru"))

private fun toPercent(pts: List<HistoryPoint>): List<HistoryPoint> {
    val base = pts.firstOrNull { it.value > 0 }?.value ?: return emptyList()
    return pts.map { it.copy(value = (it.value - base) / base * 100) }
}

@Composable
fun ChartCard(
    s: PortfolioState,
    onMode: (ChartMode) -> Unit,
    onToggleCoin: (String) -> Unit,
    onTogglePercent: () -> Unit,
) {
    val p = s.portfolio ?: return
    if (p.assets.isEmpty()) return
    val coins = p.assets.groupBy { it.coinId }.map { (id, rows) -> Triple(id, rows.first().symbol.uppercase(), rows.sumOf { it.value }) }
        .sortedByDescending { it.third }
    val colorOf = coins.mapIndexed { i, c -> c.first to palette[i % palette.size] }.toMap()
    val longRange = (s.period.days ?: 9999) > 7
    val timeFmt: (Long) -> String = { t ->
        Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(if (longRange) fmtDate else fmtDay)
    }

    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(16.dp)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ChartMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = s.chartMode == m, onClick = { onMode(m) },
                        shape = SegmentedButtonDefaults.itemShape(i, ChartMode.entries.size),
                    ) { Text(if (m == ChartMode.TOTAL) "Портфель" else "По активам") }
                }
            }
            if (s.chartMode == ChartMode.ASSETS) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(s.percentScale, onTogglePercent, label = { Text("%") })
                    coins.forEach { (id, sym, _) ->
                        FilterChip(
                            selected = id in s.chartCoins, onClick = { onToggleCoin(id) },
                            label = { Text(sym) },
                            leadingIcon = { Box(Modifier.size(10.dp).background(colorOf.getValue(id), CircleShape)) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            if (s.periodLoading) {
                Box(Modifier.fillMaxWidth().height(240.dp), Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            val series: List<ChartSeries> = when (s.chartMode) {
                ChartMode.TOTAL -> listOfNotNull(s.totalSeries?.let {
                    ChartSeries("Портфель", MaterialTheme.colorScheme.primary, it)
                })
                ChartMode.ASSETS -> coins.filter { it.first in s.chartCoins }.mapNotNull { (id, sym, _) ->
                    s.coinSeries[id]?.let { pts ->
                        ChartSeries(sym, colorOf.getValue(id), if (s.percentScale) toPercent(pts) else pts)
                    }
                }
            }
            val pct = s.chartMode == ChartMode.ASSETS && s.percentScale
            if (s.chartMode == ChartMode.ASSETS && s.chartCoins.isEmpty()) {
                Text("Выберите активы для графика", Modifier.padding(vertical = 24.dp))
            } else {
                LineChart(
                    series = series,
                    formatValue = { v -> if (pct) "%+.2f%%".format(v) else usdShort.format(v) },
                    formatTime = timeFmt,
                    fill = s.chartMode == ChartMode.TOTAL,
                )
            }
        }
    }
}
