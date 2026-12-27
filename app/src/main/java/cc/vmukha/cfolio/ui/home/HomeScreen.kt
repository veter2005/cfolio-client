package cc.vmukha.cfolio.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cc.vmukha.cfolio.auth.AuthRepository

/** Заглушка: проверяет токен через /api/auth/me. Портфель — следующий этап. */
@Composable
fun HomeScreen(auth: AuthRepository, onLogout: () -> Unit) {
    var status by remember { mutableStateOf("Проверка сессии…") }
    LaunchedEffect(Unit) {
        status = try {
            val me = auth.api().me()
            "Вы вошли как ${me.username}" + if (me.isAdmin) " (admin)" else ""
        } catch (e: Exception) {
            "Ошибка: ${e.message}"
        }
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(status, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(24.dp))
        Button(onLogout) { Text("Выйти") }
    }
}
