@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package dev.pambudi.streaktok.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.pambudi.streaktok.R
import java.util.Locale

fun formatClock(minutes: Int): String = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

/**
 * A list of daily times as chips: tap one to change it, ✕ to remove it (one always stays),
 * "Add time" for another. [times] are minutes after midnight.
 */
@Composable
fun TimeChips(times: List<Int>, onChange: (List<Int>) -> Unit) {
    var editing by remember { mutableStateOf<Int?>(null) }
    var picking by remember { mutableStateOf(false) }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        times.forEach { minutes ->
            InputChip(
                selected = false,
                onClick = { editing = minutes; picking = true },
                label = { Text(formatClock(minutes), style = MaterialTheme.typography.titleMedium) },
                trailingIcon = if (times.size > 1) {
                    {
                        Icon(
                            Icons.Filled.Close,
                            stringResource(R.string.schedule_remove_time),
                            Modifier.size(18.dp).clickable { onChange(times - minutes) },
                        )
                    }
                } else null,
            )
        }
        AssistChip(
            onClick = { editing = null; picking = true },
            label = { Text(stringResource(R.string.schedule_add_time)) },
            leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)) },
        )
    }

    if (picking) {
        val initial = editing ?: (times.lastOrNull()?.plus(4 * 60) ?: 19 * 60).coerceAtMost(23 * 60)
        val state = rememberTimePickerState(initial / 60, initial % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(if (editing == null) R.string.schedule_add_time else R.string.schedule_daily_at)) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val picked = state.hour * 60 + state.minute
                    val old = editing
                    onChange(((if (old == null) times else times - old) + picked).distinct().sorted())
                    picking = false
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
