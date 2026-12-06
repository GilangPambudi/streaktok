@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package dev.pambudi.streaktok.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.ui.Alignment
import dev.pambudi.streaktok.engine.Scheduler
import dev.pambudi.streaktok.ui.TimeChips
import dev.pambudi.streaktok.ui.formatClock
import dev.pambudi.streaktok.ui.LocalNavBarSpace
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.AppStore
import dev.pambudi.streaktok.data.ChatTarget
import dev.pambudi.streaktok.ui.EmptyState
import dev.pambudi.streaktok.ui.ShapeBadge
import dev.pambudi.streaktok.ui.StatusPill
import dev.pambudi.streaktok.ui.TabInsets
import dev.pambudi.streaktok.ui.Tone
import dev.pambudi.streaktok.ui.formatTime

@Composable
fun ChatsScreen() {
    val context = LocalContext.current
    val chats by AppStore.chats.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<ChatTarget?>(null) }
    var menu by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(AppStore.exportChats().toByteArray()) }
        }.onSuccess { Toast.makeText(context, R.string.export_done, Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(context, R.string.export_failed, Toast.LENGTH_LONG).show() }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            AppStore.importChats(text)
        }.onSuccess { n ->
            Toast.makeText(context, context.resources.getQuantityString(R.plurals.import_done, n, n), Toast.LENGTH_SHORT).show()
        }.onFailure { Toast.makeText(context, R.string.import_failed, Toast.LENGTH_LONG).show() }
    }

    Scaffold(
        contentWindowInsets = TabInsets,
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_chats), fontWeight = FontWeight.SemiBold) },
                scrollBehavior = scroll,
                actions = {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_import)) },
                            leadingIcon = { Icon(Icons.Filled.Download, null) },
                            onClick = { menu = false; importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_export)) },
                            leadingIcon = { Icon(Icons.Filled.Upload, null) },
                            enabled = chats.isNotEmpty(),
                            onClick = { menu = false; exportLauncher.launch("streaktok-chats.json") },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                // Stays above the floating pill.
                modifier = Modifier.padding(bottom = LocalNavBarSpace.current),
                onClick = { editing = ChatTarget() },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text(stringResource(R.string.action_add_chat)) },
            )
        },
    ) { padding ->
        if (chats.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.Forum,
                title = stringResource(R.string.chats_empty_title),
                body = stringResource(R.string.chats_empty_body),
                modifier = Modifier.padding(padding).padding(top = 48.dp),
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp + LocalNavBarSpace.current),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    val enabled = chats.count { it.enabled }
                    Text(
                        pluralStringResource(R.plurals.chats_count, enabled, enabled),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
                    )
                }
                items(chats, key = { it.id }) { chat ->
                    ChatRow(
                        chat = chat,
                        onClick = { editing = chat },
                        onToggle = { on ->
                            AppStore.updateChat(chat.id) { it.copy(enabled = on) }
                            Scheduler.rearm(context)
                        },
                    )
                }
            }
        }
    }

    editing?.let { chat ->
        ChatDialog(
            initial = chat,
            isNew = chats.none { it.id == chat.id },
            onDismiss = { editing = null },
            onSave = { AppStore.upsertChat(it); Scheduler.rearm(context); editing = null },
            onDelete = { AppStore.deleteChat(chat.id); Scheduler.rearm(context); editing = null },
        )
    }
}

@Composable
private fun ChatRow(chat: ChatTarget, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            leadingContent = {
                val container = if (chat.enabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                val onContainer = if (chat.enabled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                ShapeBadge(44.dp, container, group = chat.isGroup) {
                    if (chat.isGroup) {
                        Icon(Icons.Filled.Groups, null, tint = onContainer, modifier = Modifier.size(22.dp))
                    } else {
                        Text(
                            chat.label.trimStart('@').take(1).uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = onContainer,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            },
            headlineContent = { Text(chat.label, fontWeight = FontWeight.Medium) },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!chat.isGroup && chat.displayName.isNotBlank()) {
                        Text("@${chat.username.removePrefix("@")}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Filled.Alarm, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            chat.times?.joinToString(", ") { formatClock(it) } ?: stringResource(R.string.chat_schedule_app),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    when {
                        !chat.enabled -> StatusPill(stringResource(R.string.chat_paused), Tone.NEUTRAL)
                        chat.sentToday() -> StatusPill(
                            stringResource(R.string.chat_sent_at, formatTime(chat.lastSentAt!!)), Tone.GOOD, Icons.Filled.CheckCircle,
                        )
                        chat.consecutiveFailures > 0 -> StatusPill(
                            pluralStringResource(R.plurals.chat_failed_times, chat.consecutiveFailures, chat.consecutiveFailures),
                            Tone.BAD, Icons.Filled.ErrorOutline,
                        )
                        else -> StatusPill(stringResource(R.string.chat_pending), Tone.WARN, Icons.Filled.Schedule)
                    }
                }
            },
            trailingContent = { Switch(checked = chat.enabled, onCheckedChange = onToggle) },
        )
    }
}

@Composable
private fun ChatDialog(
    initial: ChatTarget,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ChatTarget) -> Unit,
    onDelete: () -> Unit,
) {
    var isGroup by remember { mutableStateOf(initial.isGroup) }
    var username by remember { mutableStateOf(initial.username) }
    var name by remember { mutableStateOf(initial.displayName) }
    var ownTimes by remember { mutableStateOf(initial.times) }
    var confirmDelete by remember { mutableStateOf(false) }

    val valid = if (isGroup) name.isNotBlank() else username.trim().removePrefix("@").isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) R.string.chat_add_title else R.string.chat_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !isGroup,
                        onClick = { isGroup = false },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        icon = { Icon(Icons.Filled.Person, null, Modifier.size(18.dp)) },
                    ) { Text(stringResource(R.string.chat_type_friend)) }
                    SegmentedButton(
                        selected = isGroup,
                        onClick = { isGroup = true },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        icon = { Icon(Icons.Filled.Groups, null, Modifier.size(18.dp)) },
                    ) { Text(stringResource(R.string.chat_type_group)) }
                }
                if (!isGroup) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.replace(" ", "") },
                        label = { Text(stringResource(R.string.field_username)) },
                        prefix = { Text("@") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        supportingText = { Text(stringResource(R.string.field_username_help)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(if (isGroup) R.string.field_group_name else R.string.field_display_name)) },
                    singleLine = true,
                    supportingText = {
                        Text(stringResource(if (isGroup) R.string.field_group_name_help else R.string.field_display_name_help))
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.chat_schedule_title), style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = ownTimes == null,
                        onClick = { ownTimes = null },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text(stringResource(R.string.chat_schedule_follow), maxLines = 1) }
                    SegmentedButton(
                        selected = ownTimes != null,
                        onClick = { if (ownTimes == null) ownTimes = AppStore.settings.value.fixedTimes },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text(stringResource(R.string.chat_schedule_own), maxLines = 1) }
                }
                val own = ownTimes
                if (own != null) {
                    TimeChips(own) { ownTimes = it }
                    Text(
                        stringResource(R.string.chat_schedule_own_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!isNew) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        initial.copy(
                            isGroup = isGroup,
                            username = if (isGroup) "" else username.trim().removePrefix("@"),
                            displayName = name.trim(),
                            times = ownTimes?.distinct()?.sorted()?.ifEmpty { null },
                        ),
                    )
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.chat_delete_title)) },
            text = { Text(stringResource(R.string.chat_delete_body, initial.label)) },
            confirmButton = {
                TextButton(onClick = onDelete) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
