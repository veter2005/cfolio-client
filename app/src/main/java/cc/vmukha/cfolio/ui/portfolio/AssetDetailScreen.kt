package cc.vmukha.cfolio.ui.portfolio

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fmtDay = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale("ru"))
private val fmtDate = DateTimeFormatter.ofPattern("d MMM yyyy", Locale("ru"))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetDetailScreen(
    vm: AssetDetailViewModel,
    onBack: (changed: Boolean) -> Unit,
    onUnauthorized: () -> Unit,
) {
    val s by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.unauthorized) { if (s.unauthorized) onUnauthorized() }
    LaunchedEffect(s.gone) { if (s.gone) onBack(true) }
    androidx.activity.compose.BackHandler { onBack(s.changed) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(s.symbol) },
            navigationIcon = { IconButton({ onBack(s.changed) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") } },
        )
    }) { pad ->
        if (s.loading) {
            Box(Modifier.fillMaxSize().padding(pad), Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        s.editing?.let { a -> EditAssetDialog(a, s.editBusy, s.editError, vm::cancelEdit, vm::saveAmount, vm::deleteRow) }

        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState())) {
            // Шапка: стоимость и изменение
            Column(Modifier.padding(16.dp)) {
                Text(s.name, style = MaterialTheme.typography.titleMedium)
                Text(fmtUsd(s.value), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
                ChangeText(s.change, s.historyLoading, s.period.label, big = true)
                s.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }

            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Period.entries.forEach { per ->
                    FilterChip(per == s.period, { vm.selectPeriod(per) }, label = { Text(per.label) })
                }
            }
            Spacer(Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                listOf(false, true).forEachIndexed { i, price ->
                    SegmentedButton(s.showPrice == price, { if (s.showPrice != price) vm.togglePrice() },
                        SegmentedButtonDefaults.itemShape(i, 2)) { Text(if (price) "Цена" else "Стоимость") }
                }
            }
            Spacer(Modifier.height(8.dp))

            // Крупный график
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                val hist = s.history
                if (s.historyLoading || hist == null) {
                    Box(Modifier.fillMaxWidth().height(360.dp), Alignment.Center) {
                        if (s.historyLoading) CircularProgressIndicator() else Text("Нет данных")
                    }
                } else {
                    val amount = s.amount
                    val pts = if (s.showPrice && amount > 0) hist.map { it.copy(value = it.value / amount) } else hist
                    val long = (s.period.days ?: 9999) > 7
                    LineChart(
                        series = listOf(ChartSeries(s.symbol, MaterialTheme.colorScheme.primary, pts)),
                        formatValue = { if (s.showPrice) fmtPrice(it) else fmtUsd(it) },
                        formatTime = { t -> Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(if (long) fmtDate else fmtDay) },
                        height = 360.dp,
                    )
                }
            }

            // Сводка
            Card(Modifier.fillMaxWidth().padding(16.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Stat("Количество", fmtAmount(s.amount))
                    Stat("Цена", fmtPrice(s.price))
                    Stat("Изменение цены за 24ч", "%+.2f%%".format(s.change24h))
                    Stat("Доля в портфеле", if (s.portfolioTotal > 0) "%.1f%%".format(s.value / s.portfolioTotal * 100) else "—")
                    Stat("ID монеты", s.coinId)
                }
            }

            // Записи (покупки) этой монеты
            Text("Записи", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleSmall)
            s.rows.forEach { r ->
                ListItem(
                    headlineContent = { Text(fmtAmount(r.amount) + " " + s.symbol) },
                    supportingContent = {
                        Text("Добавлено " + (r.addedAt?.let { runCatching {
                            OffsetDateTime.parse(it).atZoneSameInstant(ZoneId.systemDefault()).format(fmtDate)
                        }.getOrNull() } ?: "—") + " · " + fmtUsd(r.value))
                    },
                    trailingContent = { Icon(Icons.Filled.Edit, "Изменить") },
                    modifier = Modifier.clickable { vm.startEdit(r) },
                )
                HorizontalDivider()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value)
    }
}
