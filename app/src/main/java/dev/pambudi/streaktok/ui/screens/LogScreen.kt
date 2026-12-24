@file:OptIn(ExperimentalMaterial3Api::class)

package dev.pambudi.streaktok.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.AppStore
import dev.pambudi.streaktok.engine.IdProbe
import dev.pambudi.streaktok.ui.EmptyState

@Composable
fun LogScreen(onBack: () -> Unit, onOpenBrowser: () -> Unit) {
    val context = LocalContext.current
    val logs by AppStore.logs.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    LaunchedEffect(logs.size) { if (logs.isNotEmpty()) list.scrollToItem(logs.lastIndex) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(logs.joinToString("\n").toByteArray()) } }
            .onSuccess { Toast.makeText(context, R.string.export_done, Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(context, R.string.export_failed, Toast.LENGTH_LONG).show() }
    }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onOpenBrowser,
                icon = { Icon(Icons.Filled.Public, null) },
                text = { Text(stringResource(R.string.browser_open)) },
            )
        },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_log)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    IconButton(onClick = {
                        val started = IdProbe.start(context)
                        Toast.makeText(context, if (started) R.string.id_test_started else R.string.id_test_busy, Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Filled.Fingerprint, stringResource(R.string.id_test)) }
                    IconButton(onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("StreakTok log", logs.joinToString("\n")))
                        Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Filled.ContentCopy, stringResource(R.string.action_copy)) }
                    IconButton(onClick = { exportLauncher.launch("streaktok-log.txt") }) {
                        Icon(Icons.Filled.Upload, stringResource(R.string.action_export))
                    }
                    IconButton(onClick = { AppStore.clearLog() }) {
                        Icon(Icons.Filled.DeleteSweep, stringResource(R.string.action_clear))
                    }
                },
            )
        },
    ) { padding ->
        if (logs.isEmpty()) {
            EmptyState(
                Icons.Outlined.BugReport,
                stringResource(R.string.log_empty_title),
                stringResource(R.string.log_empty_body),
                Modifier.padding(padding).padding(top = 48.dp),
            )
        } else {
            SelectionContainer {
                LazyColumn(
                    state = list,
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(12.dp),
                ) {
                    items(logs) { line ->
                        Text(
                            line,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = when {
                                "[FAIL]" in line || "[TIMEOUT]" in line -> MaterialTheme.colorScheme.error
                                "[SUCCESS]" in line -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
        }
    }
}
