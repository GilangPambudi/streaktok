package dev.pambudi.streaktok.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.pambudi.streaktok.BuildConfig
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.update.ChecksumMismatch
import dev.pambudi.streaktok.update.MissingChecksum
import dev.pambudi.streaktok.update.Release
import dev.pambudi.streaktok.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class NeedsPermission(val release: Release) : UpdateState
    data class Downloading(val percent: Int) : UpdateState
    data object Installing : UpdateState
    data class DebugOnly(val release: Release) : UpdateState
    data class Failed(val message: Int) : UpdateState
}

private const val NOTES_MAX = 600

/**
 * "Update app" row: checks the latest GitHub Release only when tapped, then asks, downloads with
 * progress, verifies the SHA-256 and opens Android's install screen. Debug builds only compare.
 */
@Composable
fun UpdateRow(colors: ListItemColors) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    val busy = state is UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Installing

    fun startDownload(release: Release) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            state = UpdateState.NeedsPermission(release)
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        state = UpdateState.Downloading(0)
        scope.launch {
            state = try {
                val apk = withContext(Dispatchers.IO) {
                    // Snapshot state may be written from any thread.
                    Updater.download(context, release) { pct -> state = UpdateState.Downloading(pct) }
                }
                withContext(Dispatchers.IO) { Updater.install(context, apk) }
                UpdateState.Installing
            } catch (e: ChecksumMismatch) {
                UpdateState.Failed(R.string.update_error_checksum)
            } catch (e: MissingChecksum) {
                UpdateState.Failed(R.string.update_error_no_checksum)
            } catch (e: Exception) {
                UpdateState.Failed(R.string.update_error_network)
            }
        }
    }

    fun check() {
        state = UpdateState.Checking
        scope.launch {
            state = try {
                val release = withContext(Dispatchers.IO) { Updater.latest() }
                when {
                    release == null -> UpdateState.Failed(R.string.update_error_none)
                    !Updater.isNewer(release, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE) -> UpdateState.UpToDate
                    BuildConfig.DEBUG -> UpdateState.DebugOnly(release)
                    else -> UpdateState.Available(release)
                }
            } catch (e: Exception) {
                UpdateState.Failed(R.string.update_error_network)
            }
        }
    }

    // Back from the "install unknown apps" screen: carry on if the permission was granted.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val pending = state
        if (pending is UpdateState.NeedsPermission && context.packageManager.canRequestPackageInstalls()) {
            startDownload(pending.release)
        }
    }

    val version = stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
    ListItem(
        colors = colors,
        leadingContent = { Icon(Icons.Filled.SystemUpdate, null) },
        headlineContent = { Text(stringResource(R.string.update_app)) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(version)
                when (val s = state) {
                    UpdateState.Checking -> Text(stringResource(R.string.update_checking))
                    UpdateState.UpToDate -> Text(stringResource(R.string.update_up_to_date, BuildConfig.VERSION_NAME))
                    is UpdateState.NeedsPermission -> Text(stringResource(R.string.update_permission))
                    is UpdateState.Downloading -> {
                        Text(stringResource(R.string.update_downloading, s.percent))
                        LinearProgressIndicator(progress = { s.percent / 100f }, modifier = Modifier.fillMaxWidth())
                    }
                    UpdateState.Installing -> Text(stringResource(R.string.update_installing))
                    is UpdateState.DebugOnly -> Text(stringResource(R.string.update_debug_only, s.release.label))
                    is UpdateState.Failed -> Text(stringResource(s.message), color = MaterialTheme.colorScheme.error)
                    UpdateState.Idle, is UpdateState.Available -> Unit
                }
            }
        },
        modifier = Modifier.clickable(enabled = !busy) {
            when (val s = state) {
                is UpdateState.NeedsPermission -> startDownload(s.release)
                else -> check()
            }
        },
    )

    val available = state as? UpdateState.Available
    if (available != null) {
        val release = available.release
        val notes = release.notes.trim().let { if (it.length > NOTES_MAX) it.take(NOTES_MAX).trimEnd() + "…" else it }
        AlertDialog(
            onDismissRequest = { state = UpdateState.Idle },
            icon = { Icon(Icons.Filled.SystemUpdate, null) },
            title = { Text(stringResource(R.string.update_available_title, release.label)) },
            text = {
                Text(
                    notes.ifEmpty { stringResource(R.string.update_no_notes) },
                    modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                TextButton(onClick = { startDownload(release) }) { Text(stringResource(R.string.update_action_update)) }
            },
            dismissButton = {
                TextButton(onClick = { state = UpdateState.Idle }) { Text(stringResource(R.string.update_action_later)) }
            },
        )
    }
}
