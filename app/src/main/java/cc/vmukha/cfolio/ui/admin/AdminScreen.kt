package cc.vmukha.cfolio.ui.admin

import android.content.Intent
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cc.vmukha.cfolio.data.Invite
import cc.vmukha.cfolio.data.User
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fmt = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale("ru"))
private fun fmtTime(s: String?) = s?.let {
    runCatching { OffsetDateTime.parse(it).atZoneSameInstant(ZoneId.systemDefault()).format(fmt) }.getOrNull()
} ?: "—"
private fun expired(s: String?) = s?.let { runCatching { OffsetDateTime.parse(it).isBefore(OffsetDateTime.now()) }.getOrNull() } ?: false

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(vm: AdminViewModel, onBack: () -> Unit, onUnauthorized: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(s.unauthorized) { if (s.unauthorized) onUnauthorized() }
    LaunchedEffect(s.message) { s.message?.let { snack.showSnackbar(it); vm.clearMessage() } }

    var showCreateUser by remember { mutableStateOf(false) }
    var showCreateInvite by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Админка") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") } },
                actions = { IconButton(vm::load) { Icon(Icons.Filled.Refresh, "Обновить") } },
            )
        },
        snackbarHost = { SnackbarHost(snack) },
        floatingActionButton = {
            when (s.tab) {
                AdminTab.USERS -> FloatingActionButton({ showCreateUser = true }) { Icon(Icons.Filled.Add, "Создать пользователя") }
                AdminTab.INVITES -> FloatingActionButton({ showCreateInvite = true }) { Icon(Icons.Filled.Add, "Создать приглашение") }
                AdminTab.PROVIDERS -> Unit
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            PrimaryTabRow(selectedTabIndex = s.tab.ordinal) {
                AdminTab.entries.forEach { t -> Tab(s.tab == t, { vm.selectTab(t) }, text = { Text(t.label) }) }
            }
            s.error?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
            if (s.loading) {
                Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
            } else when (s.tab) {
                AdminTab.USERS -> UsersTab(s.users, vm.myId, s.busy, vm::deleteUser, vm::resetPassword)
                AdminTab.INVITES -> InvitesTab(s.invites, vm::inviteLink, vm::revokeInvite)
                AdminTab.PROVIDERS -> ProvidersTab(s)
            }
        }
    }

    if (showCreateUser) CreateUserDialog(s.busy, { showCreateUser = false }) { u, p, a ->
        vm.createUser(u, p, a) { showCreateUser = false }
    }
    if (showCreateInvite) CreateInviteDialog(s.busy, { showCreateInvite = false }) { h ->
        vm.createInvite(h) { showCreateInvite = false }
    }
    s.createdInvite?.let { inv -> InviteLinkDialog(vm.inviteLink(inv), vm::dismissCreatedInvite) }
}

// ── Пользователи ──

@Composable
private fun UsersTab(
    users: List<User>, myId: Long?, busy: Boolean,
    onDelete: (User) -> Unit, onReset: (User, String, () -> Unit) -> Unit,
) {
    var toDelete by remember { mutableStateOf<User?>(null) }
    var toReset by remember { mutableStateOf<User?>(null) }
    LazyColumn(Modifier.fillMaxSize()) {
        items(users, key = { it.id }) { u ->
            ListItem(
                headlineContent = { Text(u.username + if (u.id == myId) " (вы)" else "") },
                supportingContent = { Text((if (u.isAdmin) "Администратор · " else "") + "создан " + fmtTime(u.createdAt)) },
                trailingContent = {
                    Row {
                        IconButton({ toReset = u }) { Icon(Icons.Filled.Key, "Сбросить пароль") }
                        if (u.id != myId) IconButton({ toDelete = u }) {
                            Icon(Icons.Filled.Delete, "Удалить", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
            )
            HorizontalDivider()
        }
    }
    toDelete?.let { u ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Удалить ${u.username}?") },
            text = { Text("Пользователь и его портфель будут удалены.") },
            confirmButton = { TextButton({ onDelete(u); toDelete = null }) { Text("Удалить", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ toDelete = null }) { Text("Отмена") } },
        )
    }
    toReset?.let { u ->
        var pass by remember(u.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!busy) toReset = null },
            title = { Text("Новый пароль для ${u.username}") },
            text = {
                OutlinedTextField(pass, { pass = it }, singleLine = true, label = { Text("Пароль (от 8 символов)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            },
            confirmButton = {
                TextButton({ onReset(u, pass) { toReset = null } }, enabled = pass.length >= 8 && !busy) { Text("Сохранить") }
            },
            dismissButton = { TextButton({ toReset = null }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun CreateUserDialog(busy: Boolean, onDismiss: () -> Unit, onCreate: (String, String, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var admin by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Новый пользователь") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Логин") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(pass, { pass = it }, singleLine = true, label = { Text("Пароль (от 8 символов)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(admin, { admin = it }); Text("Администратор")
                }
            }
        },
        confirmButton = {
            if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            else TextButton({ onCreate(name, pass, admin) }, enabled = name.isNotBlank() && pass.length >= 8) { Text("Создать") }
        },
        dismissButton = { TextButton(onDismiss, enabled = !busy) { Text("Отмена") } },
    )
}

// ── Приглашения ──

@Composable
private fun InvitesTab(invites: List<Invite>, link: (Invite) -> String, onRevoke: (Invite) -> Unit) {
    val clipboard = LocalClipboardManager.current
    if (invites.isEmpty()) {
        Text("Приглашений нет", Modifier.padding(24.dp)); return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(invites, key = { it.token }) { i ->
            val used = i.usedAt != null
            val exp = expired(i.expiresAt)
            val status = when {
                used -> "Использовано ${i.usedBy ?: ""} · ${fmtTime(i.usedAt)}"
                exp -> "Истекло ${fmtTime(i.expiresAt)}"
                else -> "Активно до ${fmtTime(i.expiresAt)}"
            }
            ListItem(
                headlineContent = { Text(i.token.take(8) + "…" + i.token.takeLast(4)) },
                supportingContent = { Text(status + (i.createdByName?.let { "\nсоздал $it" } ?: "")) },
                trailingContent = {
                    if (!used && !exp) Row {
                        IconButton({ clipboard.setText(AnnotatedString(link(i))) }) { Icon(Icons.Filled.ContentCopy, "Копировать ссылку") }
                        IconButton({ onRevoke(i) }) { Icon(Icons.Filled.Delete, "Отозвать", tint = MaterialTheme.colorScheme.error) }
                    }
                },
            )
            HorizontalDivider()
        }
    }
}

@Composable
private fun CreateInviteDialog(busy: Boolean, onDismiss: () -> Unit, onCreate: (Int) -> Unit) {
    val options = listOf(24 to "1 день", 72 to "3 дня", 168 to "7 дней", 720 to "30 дней")
    var hours by remember { mutableStateOf(72) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Новое приглашение") },
        text = {
            Column {
                Text("Срок действия")
                options.forEach { (h, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.RadioButton(hours == h, { hours = h }); Text(label)
                    }
                }
            }
        },
        confirmButton = {
            if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            else TextButton({ onCreate(hours) }) { Text("Создать") }
        },
        dismissButton = { TextButton(onDismiss, enabled = !busy) { Text("Отмена") } },
    )
}

@Composable
private fun InviteLinkDialog(link: String, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Приглашение создано") },
        text = { SelectionContainer { Text(link) } },
        confirmButton = {
            Row {
                TextButton({ clipboard.setText(AnnotatedString(link)) }) {
                    Icon(Icons.Filled.ContentCopy, null); Text(" Копировать")
                }
                TextButton({
                    ctx.startActivity(Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link), "Поделиться"))
                }) { Icon(Icons.Filled.Share, null); Text(" Поделиться") }
            }
        },
        dismissButton = { TextButton(onDismiss) { Text("Готово") } },
    )
}

// ── Источники цен ──

@Composable
private fun ProvidersTab(s: AdminState) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(s.providers, key = { it.name }) { p ->
            val nowNs = System.currentTimeMillis() * 1_000_000
            val cooldown = if (!p.healthy && p.cooldownEnd > nowNs)
                "пауза до " + Instant.ofEpochMilli(p.cooldownEnd / 1_000_000).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("HH:mm:ss"))
            else null
            ListItem(
                leadingContent = {
                    if (p.healthy) Icon(Icons.Filled.CheckCircle, null, tint = Color(0xFF2E9E5B))
                    else Icon(Icons.Filled.Error, null, tint = MaterialTheme.colorScheme.error)
                },
                headlineContent = { Text(p.name) },
                supportingContent = {
                    Text(listOfNotNull(if (p.healthy) "Работает" else "Недоступен",
                        "ошибок подряд: ${p.failures}", cooldown).joinToString(" · "))
                },
            )
            HorizontalDivider()
        }
    }
}
