package cc.vmukha.cfolio.ui.portfolio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAssetScreen(vm: AddAssetViewModel, onBack: () -> Unit, onDone: () -> Unit, onUnauthorized: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.done) { if (s.done) onDone() }
    LaunchedEffect(s.unauthorized) { if (s.unauthorized) onUnauthorized() }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Добавить актив") },
            navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") } },
        )
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding().padding(16.dp)) {
            val coin = s.selected
            if (coin == null) {
                OutlinedTextField(
                    s.query, vm::onQuery, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Поиск монеты (BTC, ethereum…)") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = { if (s.searching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) },
                )
                s.error?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
                if (!s.searching && s.query.trim().length >= 2 && s.results.isEmpty() && s.error == null) {
                    Text("Ничего не найдено", Modifier.padding(top = 12.dp))
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    items(s.results, key = { it.id }) { c ->
                        ListItem(
                            headlineContent = { Text(c.symbol.uppercase()) },
                            supportingContent = { Text(if (c.name.isNotBlank()) "${c.name} · ${c.id}" else c.id) },
                            modifier = Modifier.clickable { vm.select(c) },
                        )
                        HorizontalDivider()
                    }
                }
            } else {
                ListItem(
                    headlineContent = { Text(coin.symbol.uppercase()) },
                    supportingContent = { Text(coin.name.ifBlank { coin.id }) },
                    trailingContent = { IconButton({ vm.select(null) }) { Icon(Icons.Filled.Close, "Сменить монету") } },
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    s.amount, vm::onAmount, Modifier.fillMaxWidth(), singleLine = true, enabled = !s.saving,
                    label = { Text("Количество") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                )
                s.error?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.height(16.dp))
                if (s.saving) CircularProgressIndicator()
                else Button(vm::save, Modifier.fillMaxWidth()) { Text("Добавить") }
            }
        }
    }
}
