@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package dev.pambudi.streaktok.ui.screens

import dev.pambudi.streaktok.ui.LocalNavBarSpace
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.AppStore
import dev.pambudi.streaktok.data.Health
import dev.pambudi.streaktok.engine.Scheduler
import dev.pambudi.streaktok.ui.ShapeBadge
import dev.pambudi.streaktok.ui.StatusPill
import dev.pambudi.streaktok.ui.TabInsets
import dev.pambudi.streaktok.ui.Tone
import dev.pambudi.streaktok.ui.failedTodayIds
import dev.pambudi.streaktok.ui.formatWhen
import dev.pambudi.streaktok.ui.hasNotificationPermission
import dev.pambudi.streaktok.ui.health
import dev.pambudi.streaktok.ui.theme.LocalStatusColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun HomeScreen(onLogin: () -> Unit, onOpenChats: () -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val chats by AppStore.chats.collectAsStateWithLifecycle()
    val engine by AppStore.engine.collectAsStateWithLifecycle()
    val settings by AppStore.settings.collectAsStateWithLifecycle()
    val live by AppStore.live.collectAsStateWithLifecycle()

    // Re-read permission state whenever the user comes back from system settings.
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }

    val enabled = chats.filter { it.enabled }
    val sentToday = enabled.count { it.sentToday() }
    val failedIds = failedTodayIds(chats)
    val state = health(chats, engine.sessionValid)

    Scaffold(contentWindowInsets = TabInsets) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Header()

            HeroCard(sent = sentToday, total = enabled.size, failed = failedIds.size, health = state)

            AnimatedVisibility(live.running) {
                LiveCard(
                    label = live.currentLabel,
                    index = live.index,
                    total = live.total,
                    onStop = { Scheduler.stop(context) },
                )
            }

            // Equal-size action buttons: priority is shown by colour, not by size (GDDS).
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { Scheduler.runNow(context, manual = true) },
                    enabled = !live.running && enabled.isNotEmpty(),
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_send_now))
                }
                FilledTonalButton(
                    onClick = { Scheduler.runTargets(context, failedIds) },
                    enabled = !live.running && failedIds.isNotEmpty(),
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                ) {
                    Icon(Icons.Filled.Replay, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_retry_failed))
                }
            }

            ScheduleCard(
                scheduled = settings.scheduled,
                nextRun = engine.nextRunAt,
                lastRun = engine.lastRunAt,
                onOpenSettings = onOpenSettings,
            )

            val warnings = buildList {
                resumeTick // read so the list is rebuilt on resume
                if (!engine.sessionValid) add(Warning(Icons.AutoMirrored.Filled.Login, R.string.warn_login, R.string.action_log_in, onLogin))
                if (enabled.isEmpty()) add(Warning(Icons.Outlined.Forum, R.string.warn_no_chats, R.string.action_add_chat, onOpenChats))
                if (!hasNotificationPermission(context)) add(Warning(Icons.Filled.NotificationsOff, R.string.warn_notifications, R.string.action_fix, onOpenSettings))
                if (!Scheduler.isIgnoringBatteryOptimizations(context)) {
                    add(Warning(Icons.Filled.BatteryAlert, R.string.warn_battery, R.string.action_fix) { Scheduler.requestBatteryExemption(context) })
                }
                if (!settings.scheduled) add(Warning(Icons.Filled.Schedule, R.string.warn_automation_off, R.string.action_fix, onOpenSettings))
            }
            warnings.forEach { WarningCard(it) }

            Spacer(Modifier.size(8.dp + LocalNavBarSpace.current))
        }
    }
}

@Composable
private fun Header() {
    Column(Modifier.padding(top = 8.dp, start = 4.dp)) {
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HeroCard(sent: Int, total: Int, failed: Int, health: Health) {
    val status = LocalStatusColors.current
    val c = MaterialTheme.colorScheme
    val (container, onContainer) = when (health) {
        Health.GOOD -> status.goodContainer to status.onGoodContainer
        Health.WARNING -> status.warnContainer to status.onWarnContainer
        Health.CRITICAL -> c.errorContainer to c.onErrorContainer
        Health.IDLE -> c.primaryContainer to c.onPrimaryContainer
    }
    Surface(
        color = container,
        contentColor = onContainer,
        shape = RoundedCornerShape(32.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                CircularWavyProgressIndicator(
                    progress = { if (total == 0) 0f else sent.toFloat() / total },
                    modifier = Modifier.size(112.dp),
                    color = onContainer,
                    trackColor = onContainer.copy(alpha = 0.16f),
                )
                Text(
                    "$sent/$total",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.today_progress), style = MaterialTheme.typography.labelLarge)
                val headline = when {
                    total == 0 -> stringResource(R.string.hero_no_chats)
                    sent == total -> stringResource(R.string.hero_all_sent)
                    else -> pluralStringResource(R.plurals.hero_left, total - sent, total - sent)
                }
                Text(headline, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                val note = when (health) {
                    Health.CRITICAL -> stringResource(R.string.health_critical)
                    Health.WARNING -> stringResource(R.string.health_warning)
                    Health.GOOD -> stringResource(R.string.health_good)
                    Health.IDLE -> stringResource(R.string.health_idle)
                }
                Text(note, style = MaterialTheme.typography.bodyMedium)
                if (failed > 0) {
                    Text(
                        pluralStringResource(R.plurals.failed_today, failed, failed),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveCard(label: String?, index: Int, total: Int, onStop: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ContainedLoadingIndicator(Modifier.size(48.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.live_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (label != null) stringResource(R.string.live_sending_to, label, index + 1, total)
                    else stringResource(R.string.live_preparing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(onClick = onStop) {
                Icon(Icons.Filled.Stop, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_stop))
            }
        }
    }
}

@Composable
private fun ScheduleCard(scheduled: Boolean, nextRun: Long?, lastRun: Long?, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.schedule_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (scheduled) {
                    StatusPill(stringResource(R.string.status_on), Tone.GOOD, Icons.Filled.CheckCircle)
                } else {
                    StatusPill(stringResource(R.string.status_off), Tone.WARN, Icons.Filled.WarningAmber)
                }
            }
            InfoRow(stringResource(R.string.next_run), if (scheduled) formatWhen(context, nextRun) else "—")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(stringResource(R.string.last_run), formatWhen(context, lastRun))
            TextButton(onClick = onOpenSettings, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.action_change_schedule))
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    }
}

private data class Warning(val icon: ImageVector, val text: Int, val action: Int, val onClick: () -> Unit)

@Composable
private fun WarningCard(w: Warning) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShapeBadge(40.dp, MaterialTheme.colorScheme.tertiaryContainer) {
                Icon(w.icon, null, tint = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.size(20.dp))
            }
            Text(stringResource(w.text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = w.onClick) { Text(stringResource(w.action)) }
        }
    }
}
