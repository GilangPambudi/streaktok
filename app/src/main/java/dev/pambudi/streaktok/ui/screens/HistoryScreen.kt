@file:OptIn(ExperimentalMaterial3Api::class)

package dev.pambudi.streaktok.ui.screens

import dev.pambudi.streaktok.ui.LocalNavBarSpace
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.AppStore
import dev.pambudi.streaktok.data.RunRecord
import dev.pambudi.streaktok.ui.EmptyState
import dev.pambudi.streaktok.ui.StatusPill
import dev.pambudi.streaktok.ui.TabInsets
import dev.pambudi.streaktok.ui.Tone
import dev.pambudi.streaktok.ui.formatDuration
import dev.pambudi.streaktok.ui.formatWhen
import dev.pambudi.streaktok.ui.theme.LocalStatusColors

@Composable
fun HistoryScreen() {
    val runs by AppStore.runs.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<RunRecord?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        contentWindowInsets = TabInsets,
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_history), fontWeight = FontWeight.SemiBold) },
                scrollBehavior = scroll,
                actions = {
                    if (runs.isNotEmpty()) {
                        IconButton(onClick = { confirmClear = true }) {
                            Icon(Icons.Filled.DeleteSweep, stringResource(R.string.action_clear))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (runs.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.History,
                title = stringResource(R.string.history_empty_title),
                body = stringResource(R.string.history_empty_body),
                modifier = Modifier.padding(padding).padding(top = 48.dp),
            )
            return@Scaffold
        }
        val chatResults = runs.flatMap { it.results }
        val rate = if (chatResults.isEmpty()) null else chatResults.count { it.success } * 100 / chatResults.size
        val since = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        val sentWeek = runs.filter { it.startedAt >= since }.sumOf { r -> r.results.count { it.success } }

        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp + LocalNavBarSpace.current),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    StatTile(stringResource(R.string.stat_runs), runs.size.toString(), Modifier.weight(1f))
                    StatTile(stringResource(R.string.stat_success), rate?.let { "$it%" } ?: "—", Modifier.weight(1f))
                    StatTile(stringResource(R.string.stat_sent_week), sentWeek.toString(), Modifier.weight(1f))
                }
            }
            items(runs, key = { it.id }) { run -> RunRow(run) { open = run } }
        }
    }

    open?.let { run ->
        ModalBottomSheet(onDismissRequest = { open = null }) { RunDetails(run) }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.history_clear_title)) },
            text = { Text(stringResource(R.string.history_clear_body)) },
            confirmButton = { TextButton(onClick = { AppStore.clearRuns(); confirmClear = false }) { Text(stringResource(R.string.action_clear)) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(20.dp), modifier = modifier) {
        Column(Modifier.padding(14.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun RunRow(run: RunRecord, onClick: () -> Unit) {
    val context = LocalContext.current
    val status = LocalStatusColors.current
    val ok = run.results.count { it.success }
    val (icon, tint) = when {
        run.targetedRetry -> Icons.Filled.Replay to MaterialTheme.colorScheme.primary
        run.success -> Icons.Filled.CheckCircle to status.good
        else -> Icons.Filled.ErrorOutline to MaterialTheme.colorScheme.error
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            leadingContent = { Icon(icon, null, tint = tint) },
            headlineContent = { Text(formatWhen(context, run.startedAt), fontWeight = FontWeight.Medium) },
            supportingContent = {
                val summary = buildString {
                    if (run.results.isNotEmpty()) append(context.getString(R.string.summary_sent, ok, run.results.size))
                    if (run.skippedAlreadySent > 0) {
                        if (isNotEmpty()) append(" · ")
                        append(context.getString(R.string.summary_already, run.skippedAlreadySent))
                    }
                    if (isEmpty() && run.error != null) append(run.error)
                    if (run.durationMs > 0) append(" · ${formatDuration(run.durationMs)}")
                }
                Text(summary, maxLines = 2)
            },
        )
    }
}

@Composable
private fun RunDetails(run: RunRecord) {
    val context = LocalContext.current
    Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(formatWhen(context, run.startedAt), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(
                stringResource(if (run.success) R.string.run_success else R.string.run_failed),
                if (run.success) Tone.GOOD else Tone.BAD,
            )
            if (run.targetedRetry) StatusPill(stringResource(R.string.run_retry), Tone.NEUTRAL)
            if (run.durationMs > 0) StatusPill(formatDuration(run.durationMs), Tone.NEUTRAL)
        }
        run.error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        run.results.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    if (r.success) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                    null,
                    tint = if (r.success) LocalStatusColors.current.good else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(r.label, style = MaterialTheme.typography.bodyLarge)
                    r.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
        if (run.skippedAlreadySent > 0) {
            Text(
                context.getString(R.string.summary_already, run.skippedAlreadySent),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
