package cc.vmukha.cfolio.ui.portfolio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cc.vmukha.cfolio.data.AssetWithPrice
import cc.vmukha.cfolio.ui.parseAmount

@Composable
fun EditAssetDialog(
    asset: AssetWithPrice,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit,
    onDelete: () -> Unit,
) {
    var text by remember(asset.id) { mutableStateOf(asset.amount.toBigDecimal().stripTrailingZeros().toPlainString()) }
    var confirmDelete by remember(asset.id) { mutableStateOf(false) }
    val parsed = parseAmount(text)

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить ${asset.symbol.uppercase()}?") },
            text = { Text("Актив будет удалён из портфеля.") },
            confirmButton = {
                TextButton({ confirmDelete = false; onDelete() }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Отмена") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("${asset.symbol.uppercase()} · ${asset.name.ifBlank { asset.coinId }}") },
        text = {
            Column {
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth(), singleLine = true, enabled = !busy,
                    label = { Text("Количество") }, isError = parsed == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                error?.let { Spacer(Modifier.height(8.dp)); Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            else TextButton({ parsed?.let(onSave) }, enabled = parsed != null) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                TextButton({ confirmDelete = true }, enabled = !busy) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onDismiss, enabled = !busy) { Text("Отмена") }
            }
        },
    )
}
