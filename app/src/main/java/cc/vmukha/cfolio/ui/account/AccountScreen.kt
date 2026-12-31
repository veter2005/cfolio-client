package cc.vmukha.cfolio.ui.account

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    vm: AccountViewModel,
    activity: FragmentActivity,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    onUnauthorized: () -> Unit,
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(s.unauthorized) { if (s.unauthorized) onUnauthorized() }
    LaunchedEffect(s.message) { s.message?.let { snack.showSnackbar(it); vm.clearMessage() } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Аккаунт") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") } },
            )
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(vm.username, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(24.dp))
            Text("Смена пароля", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            PasswordField(s.old, vm::onOld, "Текущий пароль", !s.busy)
            PasswordField(s.new, vm::onNew, "Новый пароль (от ${AccountState.MIN_LEN} символов)", !s.busy,
                isError = s.new.isNotEmpty() && (s.new.length < AccountState.MIN_LEN || s.new == s.old))
            PasswordField(s.repeat, vm::onRepeat, "Повторите новый пароль", !s.busy,
                isError = s.repeat.isNotEmpty() && s.repeat != s.new)
            val hint = when {
                s.new.isNotEmpty() && s.new == s.old -> "Новый пароль совпадает с текущим"
                s.repeat.isNotEmpty() && s.repeat != s.new -> "Пароли не совпадают"
                else -> null
            }
            (s.error ?: hint)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(16.dp))
            if (s.busy) CircularProgressIndicator()
            else Button({ vm.change(activity) }, Modifier.fillMaxWidth(), enabled = s.valid) { Text("Сменить пароль") }

            Spacer(Modifier.height(32.dp))
            HorizontalDivider()
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onLogout, Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Filled.Logout, null); Text("  Выйти")
            }
        }
    }
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String, enabled: Boolean, isError: Boolean = false) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth().padding(vertical = 4.dp),
        label = { Text(label) }, singleLine = true, enabled = enabled, isError = isError,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}
