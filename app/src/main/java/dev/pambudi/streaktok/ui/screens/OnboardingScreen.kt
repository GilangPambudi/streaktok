@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.pambudi.streaktok.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.AppStore
import dev.pambudi.streaktok.engine.Scheduler
import dev.pambudi.streaktok.ui.ShapeBadge
import dev.pambudi.streaktok.ui.StatusPill
import dev.pambudi.streaktok.ui.Tone
import dev.pambudi.streaktok.ui.hasNotificationPermission

@Composable
fun OnboardingScreen(onLogin: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val engine by AppStore.engine.collectAsStateWithLifecycle()
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }

    val notifOk = remember(tick) { hasNotificationPermission(context) }
    val batteryOk = remember(tick) { Scheduler.isIgnoringBatteryOptimizations(context) }
    var step = 0

    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ShapeBadge(120.dp, MaterialTheme.colorScheme.primary) {
                Icon(Icons.Filled.LocalFireDepartment, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(56.dp))
            }
            Text(
                stringResource(R.string.onboarding_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.onboarding_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Step(
            number = ++step, icon = Icons.AutoMirrored.Filled.Login,
            title = stringResource(R.string.step_login_title), body = stringResource(R.string.step_login_body),
            done = engine.sessionValid, action = stringResource(R.string.action_log_in), onAction = onLogin,
        )
        if (Build.VERSION.SDK_INT >= 33) {
            Step(
                number = ++step, icon = Icons.Filled.Notifications,
                title = stringResource(R.string.step_notif_title), body = stringResource(R.string.step_notif_body),
                done = notifOk, action = stringResource(R.string.action_allow),
                onAction = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
            )
        }
        Step(
            number = ++step, icon = Icons.Filled.BatteryChargingFull,
            title = stringResource(R.string.step_battery_title), body = stringResource(R.string.step_battery_body),
            done = batteryOk, action = stringResource(R.string.action_allow),
            onAction = { Scheduler.requestBatteryExemption(context) },
        )
        Step(
            number = ++step, icon = Icons.Filled.PhoneAndroid,
            title = stringResource(R.string.perm_samsung_title), body = stringResource(R.string.perm_samsung_desc),
            done = null, action = stringResource(R.string.action_open_settings),
            onAction = { Scheduler.openPhoneSettings(context) },
        )

        Spacer(Modifier.size(8.dp))
        Button(
            onClick = {
                AppStore.updateSettings { it.copy(onboardingDone = true) }
                if (engine.sessionValid && !AppStore.settings.value.scheduled) Scheduler.scheduleNextRun(context)
                onDone()
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.action_start)) }
        if (!engine.sessionValid) {
            Text(
                stringResource(R.string.onboarding_skip_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Step(
    number: Int,
    icon: ImageVector,
    title: String,
    body: String,
    done: Boolean?,
    action: String,
    onAction: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ShapeBadge(44.dp, MaterialTheme.colorScheme.secondaryContainer) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.step_n, number), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                if (done == true) StatusPill(stringResource(R.string.status_done), Tone.GOOD, Icons.Filled.CheckCircle)
            }
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (done != true) {
                FilledTonalButton(onClick = onAction, modifier = Modifier.align(Alignment.End)) { Text(action) }
            }
        }
    }
}
