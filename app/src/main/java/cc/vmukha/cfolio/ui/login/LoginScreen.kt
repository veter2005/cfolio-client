package cc.vmukha.cfolio.ui.login

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun LoginScreen(vm: LoginViewModel, activity: FragmentActivity, onLoggedIn: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(s.loggedIn) { if (s.loggedIn) onLoggedIn() }
    LaunchedEffect(s.loaded, s.biometricSaved) { if (vm.shouldAutoPrompt()) vm.loginWithBiometric(activity) }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("cfolio", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(32.dp))
        OutlinedTextField(s.server, vm::onServer, Modifier.fillMaxWidth(), label = { Text("Сервер") },
            singleLine = true, enabled = !s.busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(s.username, vm::onUsername, Modifier.fillMaxWidth(), label = { Text("Логин") },
            singleLine = true, enabled = !s.busy,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(s.password, vm::onPassword, Modifier.fillMaxWidth(), label = { Text("Пароль") },
            singleLine = true, enabled = !s.busy, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done))
        s.error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(24.dp))
        if (s.busy) CircularProgressIndicator() else {
            Button({ vm.loginWithPassword(activity) }, Modifier.fillMaxWidth()) { Text("Войти") }
            if (s.biometricSaved) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton({ vm.loginWithBiometric(activity) }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Fingerprint, null)
                    Text("  Войти по биометрии")
                }
                TextButton(vm::forgetBiometric) { Text("Отключить вход по биометрии") }
            }
        }
    }

    if (s.offerBiometric) {
        AlertDialog(
            onDismissRequest = vm::skipBiometric,
            icon = { Icon(Icons.Filled.Fingerprint, null) },
            title = { Text("Вход по биометрии") },
            text = { Text("Сохранить данные входа и входить по отпечатку или лицу?") },
            confirmButton = { TextButton({ vm.enableBiometric(activity) }) { Text("Включить") } },
            dismissButton = { TextButton(vm::skipBiometric) { Text("Не сейчас") } },
        )
    }
}
