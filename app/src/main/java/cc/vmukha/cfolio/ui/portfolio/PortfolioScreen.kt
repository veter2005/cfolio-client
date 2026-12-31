package cc.vmukha.cfolio.ui.portfolio

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.foundation.clickable
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cc.vmukha.cfolio.data.AssetWithPrice
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

internal val usd = NumberFormat.getCurrencyInstance(Locale.US)
internal val Green = Color(0xFF2E9E5B)
internal val Red = Color(0xFFD64545)

internal fun fmtUsd(v: Double) = usd.format(v)
internal fun fmtAmount(v: Double) = if (abs(v) >= 1) "%,.4f".format(v).trimEnd('0').trimEnd('.') else "%.8f".format(v).trimEnd('0').trimEnd('.')
internal fun fmtPrice(v: Double) = if (v >= 1) fmtUsd(v) else "$" + "%.6f".format(v).trimEnd('0').trimEnd('.')

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioScreen(vm: PortfolioViewModel, username: String, onAdd: () -> Unit, onOpenAsset: (String) -> Unit, isAdmin: Boolean = false, onAdmin: () -> Unit = {}, onAccount: () -> Unit = {}, onLogout: () -> Unit, onUnauthorized: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.unauthorized) { if (s.unauthorized) onUnauthorized() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Портфель") },
                actions = {
                    androidx.compose.material3.TextButton(onAccount) {
                        Icon(Icons.Filled.AccountCircle, null); Text(" " + username)
                    }
                    if (isAdmin) IconButton(onAdmin) { Icon(Icons.Filled.AdminPanelSettings, "Админка") }
                    IconButton(onLogout) { Icon(Icons.AutoMirrored.Filled.Logout, "Выйти") }
                },
            )
        },
        floatingActionButton = { FloatingActionButton(onAdd) { Icon(Icons.Filled.Add, "Добавить актив") } },
    ) { pad ->
        PullToRefreshBox(s.refreshing, vm::refresh, Modifier.fillMaxSize().padding(pad)) {
            when {
                s.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                s.portfolio == null -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text(s.error ?: "Нет данных", color = MaterialTheme.colorScheme.error)
                }
                else -> {
                    val p = s.portfolio!!
                    LazyColumn(Modifier.fillMaxSize()) {
                        item { Summary(s, vm::selectPeriod) }
                        item { ChartCard(s, vm::setChartMode, vm::toggleChartCoin, vm::togglePercent); Spacer(Modifier.height(8.dp)) }
                        s.error?.let { e ->
                            item { Text(e, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
                        }
                        if (p.assets.isEmpty()) {
                            item {
                                Text("Активов пока нет — нажмите +", Modifier.fillMaxWidth().padding(32.dp),
                                    textAlign = TextAlign.Center)
                            }
                        }
                        items(p.assets.sortedByDescending { it.value }, key = { it.id }) { a ->
                            AssetRow(a, s.assetChanges[a.coinId], s.periodLoading, share = if (p.totalValue > 0) a.value / p.totalValue else 0.0) { onOpenAsset(a.coinId) }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Summary(s: PortfolioState, onPeriod: (Period) -> Unit) {
    val p = s.portfolio ?: return
    Card(Modifier.fillMaxWidth().padding(16.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Общая стоимость", style = MaterialTheme.typography.labelLarge)
            Text(fmtUsd(p.totalValue), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            ChangeText(s.totalChange, s.periodLoading, s.period.label, big = true)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Period.entries.forEach { per ->
                    FilterChip(selected = per == s.period, onClick = { onPeriod(per) }, label = { Text(per.label) })
                }
            }
        }
    }
}

@Composable
internal fun ChangeText(c: Change?, loading: Boolean, label: String, big: Boolean = false) {
    val style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
    when {
        loading -> CircularProgressIndicator(Modifier.size(if (big) 20.dp else 14.dp), strokeWidth = 2.dp)
        c == null -> Text("—", style = style)
        else -> {
            val color = if (c.pct >= 0) Green else Red
            val sign = if (c.abs >= 0) "+" else "−"
            Text(
                if (big) "$sign${fmtUsd(abs(c.abs))} (${"%+.2f".format(c.pct)}%) · $label"
                else "${"%+.2f".format(c.pct)}%",
                color = color, style = style,
            )
        }
    }
}

@Composable
private fun AssetRow(a: AssetWithPrice, change: Change?, loading: Boolean, share: Double, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(a.symbol.uppercase(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(a.name.ifBlank { a.coinId }, style = MaterialTheme.typography.bodySmall)
            Text("${fmtAmount(a.amount)} × ${fmtPrice(a.currentPrice)}", style = MaterialTheme.typography.bodySmall)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(fmtUsd(a.value), style = MaterialTheme.typography.titleMedium)
            ChangeText(change, loading, "")
            Text("${"%.1f".format(share * 100)}%", style = MaterialTheme.typography.bodySmall)
        }
    }
}
