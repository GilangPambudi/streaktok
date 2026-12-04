@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package dev.pambudi.streaktok.ui.screens

import dev.pambudi.streaktok.ui.LocalNavBarSpace
import android.Manifest
import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import dev.pambudi.streaktok.data.MainTab
import dev.pambudi.streaktok.data.NavStyle
import dev.pambudi.streaktok.ui.spec
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.pambudi.streaktok.BuildConfig
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.AppSettings
import dev.pambudi.streaktok.data.AppStore
import dev.pambudi.streaktok.data.ChatPriority
import dev.pambudi.streaktok.data.ThemeColor
import dev.pambudi.streaktok.engine.Scheduler
import dev.pambudi.streaktok.engine.Session
import dev.pambudi.streaktok.ui.SectionTitle
import dev.pambudi.streaktok.ui.StatusPill
import dev.pambudi.streaktok.ui.TabInsets
import dev.pambudi.streaktok.ui.Tone
import dev.pambudi.streaktok.ui.formatWhen
import dev.pambudi.streaktok.ui.hasNotificationPermission
import java.util.Locale

private fun formatClock(minutes: Int) = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

const val RELEASES_URL = "https://github.com/GilangPambudi/streaktok/releases"
private const val ORIGINAL_URL = "https://github.com/Jon2G/TiktokStreakSaver"

/** Applies a schedule-related change and re-arms the alarm when automation is on. */
private fun changeSchedule(context: Context, change: (AppSettings) -> AppSettings) {
    AppStore.updateSettings(change)
    if (AppStore.settings.value.scheduled) Scheduler.scheduleNextRun(context)
}

@Composable
fun SettingsScreen(onLogin: () -> Unit, onOpenLog: () -> Unit) {
    val context = LocalContext.current
    val settings by AppStore.settings.collectAsStateWithLifecycle()
    val engine by AppStore.engine.collectAsStateWithLifecycle()
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }
    var showLicenses by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    // The time being changed in the picker; null adds a new one.
    var editingTime by remember { mutableStateOf<Int?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { resumeTick++ }

    Scaffold(
        contentWindowInsets = TabInsets,
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tab_settings), fontWeight = FontWeight.SemiBold) },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            // ── Account ──
            SectionTitle(stringResource(R.string.section_account))
            Group {
                ListItem(
                    colors = groupItemColors(),
                    headlineContent = { Text(stringResource(R.string.account_tiktok)) },
                    supportingContent = {
                        Text(stringResource(if (engine.sessionValid) R.string.account_logged_in else R.string.account_logged_out))
                    },
                    trailingContent = {
                        if (engine.sessionValid) StatusPill(stringResource(R.string.status_connected), Tone.GOOD, Icons.Filled.CheckCircle)
                        else StatusPill(stringResource(R.string.status_disconnected), Tone.BAD, Icons.Filled.WarningAmber)
                    },
                )
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onLogin, modifier = Modifier.weight(1f)) {
                        Text(stringResource(if (engine.sessionValid) R.string.action_log_in_again else R.string.action_log_in))
                    }
                    OutlinedButton(
                        onClick = { confirmLogout = true },
                        enabled = engine.sessionValid,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(stringResource(R.string.action_log_out))
                    }
                }
            }

            // ── Automation ──
            SectionTitle(stringResource(R.string.section_automation))
            Group {
                SwitchRow(
                    title = stringResource(R.string.auto_title),
                    subtitle = if (settings.scheduled) stringResource(R.string.auto_next, formatWhen(context, engine.nextRunAt))
                    else stringResource(R.string.auto_off_desc),
                    checked = settings.scheduled,
                    onChange = { on -> if (on) Scheduler.scheduleNextRun(context) else Scheduler.cancel(context) },
                )
                Divider()
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.schedule_mode), style = MaterialTheme.typography.bodyLarge)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !settings.useFixedTime,
                            onClick = { changeSchedule(context) { it.copy(useFixedTime = false) } },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text(stringResource(R.string.schedule_interval)) }
                        SegmentedButton(
                            selected = settings.useFixedTime,
                            onClick = { changeSchedule(context) { it.copy(useFixedTime = true) } },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text(stringResource(R.string.schedule_daily)) }
                    }
                    if (settings.useFixedTime) {
                        Text(
                            stringResource(R.string.schedule_times_label),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            settings.fixedTimes.forEach { minutes ->
                                InputChip(
                                    selected = false,
                                    onClick = { editingTime = minutes; showTimePicker = true },
                                    label = { Text(formatClock(minutes), style = MaterialTheme.typography.titleMedium) },
                                    trailingIcon = if (settings.fixedTimes.size > 1) {
                                        {
                                            Icon(
                                                Icons.Filled.Close,
                                                stringResource(R.string.schedule_remove_time),
                                                Modifier.size(18.dp).clickable {
                                                    changeSchedule(context) { it.copy(fixedTimes = it.fixedTimes - minutes) }
                                                },
                                            )
                                        }
                                    } else null,
                                )
                            }
                            AssistChip(
                                onClick = { editingTime = null; showTimePicker = true },
                                label = { Text(stringResource(R.string.schedule_add_time)) },
                                leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(18.dp)) },
                            )
                        }
                        Text(
                            stringResource(R.string.schedule_daily_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        var hours by remember(settings.intervalHours) { mutableFloatStateOf(settings.intervalHours.toFloat()) }
                        Text(
                            pluralStringResource(R.plurals.schedule_every_hours, hours.toInt(), hours.toInt()),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Slider(
                            value = hours,
                            onValueChange = { hours = it },
                            onValueChangeFinished = { changeSchedule(context) { it.copy(intervalHours = hours.toInt()) } },
                            valueRange = 1f..23f,
                            steps = 21,
                        )
                        Text(
                            stringResource(R.string.schedule_interval_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // ── Message ──
            SectionTitle(stringResource(R.string.section_message))
            Group {
                Column(Modifier.padding(16.dp)) {
                    var text by remember { mutableStateOf(settings.message) }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { v -> text = v; AppStore.updateSettings { it.copy(message = v) } },
                        label = { Text(stringResource(R.string.message_label)) },
                        enabled = !settings.randomizeMessages,
                        supportingText = { Text(stringResource(R.string.message_help)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Divider()
                SwitchRow(
                    title = stringResource(R.string.randomize_title),
                    subtitle = stringResource(R.string.randomize_desc),
                    checked = settings.randomizeMessages,
                    onChange = { on -> AppStore.updateSettings { it.copy(randomizeMessages = on) } },
                )
            }

            // ── Behaviour ──
            SectionTitle(stringResource(R.string.section_behaviour))
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.priority_title), style = MaterialTheme.typography.bodyLarge)
                    val options = listOf(
                        ChatPriority.MIXED to R.string.priority_mixed,
                        ChatPriority.FRIENDS_FIRST to R.string.priority_friends,
                        ChatPriority.GROUPS_FIRST to R.string.priority_groups,
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        options.forEachIndexed { i, (value, label) ->
                            SegmentedButton(
                                selected = settings.chatPriority == value,
                                onClick = { AppStore.updateSettings { it.copy(chatPriority = value) } },
                                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                            ) { Text(stringResource(label), maxLines = 1) }
                        }
                    }
                }
                Divider()
                SwitchRow(
                    title = stringResource(R.string.skip_title),
                    subtitle = stringResource(R.string.skip_desc),
                    checked = settings.skipUnreachable,
                    onChange = { on -> AppStore.updateSettings { it.copy(skipUnreachable = on) } },
                )
                Divider()
                SwitchRow(
                    title = stringResource(R.string.battery_low_title),
                    subtitle = stringResource(R.string.battery_low_desc),
                    checked = settings.sendOnBatteryLow,
                    onChange = { on -> AppStore.updateSettings { it.copy(sendOnBatteryLow = on) } },
                )
            }

            // ── Permissions ──
            SectionTitle(stringResource(R.string.section_permissions))
            Group {
                resumeTick // re-read on resume
                val notifOk = hasNotificationPermission(context)
                PermissionRow(
                    icon = Icons.Filled.Notifications,
                    title = stringResource(R.string.perm_notifications),
                    ok = notifOk,
                ) {
                    if (Build.VERSION.SDK_INT >= 33 && !notifOk) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else openNotificationSettings(context)
                }
                Divider()
                PermissionRow(
                    icon = Icons.Filled.BatteryChargingFull,
                    title = stringResource(R.string.perm_battery),
                    ok = Scheduler.isIgnoringBatteryOptimizations(context),
                ) { Scheduler.requestBatteryExemption(context) }
                Divider()
                ListItem(
                    colors = groupItemColors(),
                    headlineContent = { Text(stringResource(R.string.perm_samsung_title)) },
                    supportingContent = { Text(stringResource(R.string.perm_samsung_desc)) },
                    modifier = Modifier.clickable { Scheduler.openPhoneSettings(context) },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) },
                )
            }

            // ── Appearance ──
            SectionTitle(stringResource(R.string.section_appearance))
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.color_title), style = MaterialTheme.typography.bodyLarge)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = settings.themeColor == ThemeColor.WALLPAPER,
                            onClick = { AppStore.updateSettings { it.copy(themeColor = ThemeColor.WALLPAPER) } },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text(stringResource(R.string.color_wallpaper)) }
                        SegmentedButton(
                            selected = settings.themeColor == ThemeColor.VIOLET,
                            onClick = { AppStore.updateSettings { it.copy(themeColor = ThemeColor.VIOLET) } },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text(stringResource(R.string.color_violet)) }
                    }
                    if (Build.VERSION.SDK_INT >= 33) {
                        LanguagePicker(context)
                    }
                }
            }

            // ── Navigation bar (after Rivy) ──
            SectionTitle(stringResource(R.string.section_navbar))
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.nav_style_title), style = MaterialTheme.typography.bodyLarge)
                    val styles = listOf(
                        NavStyle.PILL to R.string.nav_style_pill,
                        NavStyle.PILL_LABEL to R.string.nav_style_pill_label,
                        NavStyle.CLASSIC to R.string.nav_style_classic,
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        styles.forEachIndexed { i, (value, label) ->
                            SegmentedButton(
                                selected = settings.navStyle == value,
                                onClick = { AppStore.updateSettings { it.copy(navStyle = value) } },
                                shape = SegmentedButtonDefaults.itemShape(i, styles.size),
                            ) { Text(stringResource(label), maxLines = 1) }
                        }
                    }
                }
                Divider()
                SwitchRow(
                    title = stringResource(R.string.nav_auto_hide_title),
                    subtitle = stringResource(R.string.nav_auto_hide_desc),
                    checked = settings.navAutoHide,
                    onChange = { on -> AppStore.updateSettings { it.copy(navAutoHide = on) } },
                )
                Divider()
                Column(Modifier.padding(vertical = 12.dp)) {
                    Text(
                        stringResource(R.string.tab_order_title),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Text(
                        stringResource(R.string.tab_order_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    )
                    TabOrderList(settings.tabOrder) { tab, by -> AppStore.moveTab(tab, by) }
                }
            }

            // ── About ──
            SectionTitle(stringResource(R.string.section_about))
            Group {
                ListItem(
                    colors = groupItemColors(),
                    headlineContent = { Text(stringResource(R.string.app_name)) },
                    supportingContent = { Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)) },
                )
                Divider()
                LinkRow(Icons.AutoMirrored.Filled.OpenInNew, stringResource(R.string.about_releases), stringResource(R.string.about_releases_desc)) {
                    openUrl(context, RELEASES_URL)
                }
                Divider()
                LinkRow(Icons.Filled.BugReport, stringResource(R.string.about_log), stringResource(R.string.about_log_desc), onOpenLog)
                Divider()
                LinkRow(Icons.Filled.Description, stringResource(R.string.about_licenses), stringResource(R.string.about_licenses_desc)) {
                    showLicenses = true
                }
            }
            Spacer(Modifier.size(24.dp + LocalNavBarSpace.current))
        }
    }

    if (showTimePicker) {
        val initial = editingTime ?: (settings.fixedTimes.last() + 4 * 60).coerceAtMost(23 * 60)
        val state = rememberTimePickerState(initial / 60, initial % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(if (editingTime == null) R.string.schedule_add_time else R.string.schedule_daily_at)) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    val picked = state.hour * 60 + state.minute
                    val old = editingTime
                    changeSchedule(context) { st -> st.copy(fixedTimes = (if (old == null) st.fixedTimes else st.fixedTimes - old) + picked) }
                    showTimePicker = false
                }) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text(stringResource(R.string.logout_title)) },
            text = { Text(stringResource(R.string.logout_body)) },
            confirmButton = {
                TextButton(onClick = { Session.logout(); confirmLogout = false }) { Text(stringResource(R.string.action_log_out)) }
            },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text(stringResource(R.string.about_licenses)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.license_streaktok))
                    TextButton(onClick = { openUrl(context, ORIGINAL_URL) }) { Text("Jon2G/TiktokStreakSaver") }
                    Text(stringResource(R.string.license_figtree))
                    Text(stringResource(R.string.license_trademark), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text(stringResource(R.string.action_close)) } },
        )
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) { Column { content() } }
}

@Composable
private fun groupItemColors() = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)

@Composable
private fun Divider() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        colors = groupItemColors(),
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        modifier = Modifier.clickable { onChange(!checked) },
    )
}

@Composable
private fun PermissionRow(icon: ImageVector, title: String, ok: Boolean, onFix: () -> Unit) {
    ListItem(
        colors = groupItemColors(),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        trailingContent = {
            if (ok) StatusPill(stringResource(R.string.status_allowed), Tone.GOOD, Icons.Filled.CheckCircle)
            else TextButton(onClick = onFix) { Text(stringResource(R.string.action_allow)) }
        },
    )
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        colors = groupItemColors(),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun LanguagePicker(context: Context) {
    if (Build.VERSION.SDK_INT < 33) return
    val lm = context.getSystemService(LocaleManager::class.java) ?: return
    var current by remember { mutableStateOf(lm.applicationLocales.toLanguageTags()) }
    // Indonesian is "id" (Android also knows the legacy "in", used by the values-in folder).
    val options = listOf("" to R.string.lang_system, "en" to R.string.lang_english, "id" to R.string.lang_indonesian)
    Text(stringResource(R.string.language_title), style = MaterialTheme.typography.bodyLarge)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (tag, label) ->
            SegmentedButton(
                selected = when (tag) {
                    "" -> current.isEmpty()
                    "id" -> current.startsWith("id") || current.startsWith("in")
                    else -> current.startsWith(tag)
                },
                onClick = {
                    lm.applicationLocales = if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
                    current = tag
                },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
            ) { Text(stringResource(label), maxLines = 1) }
        }
    }
}

/** Long-press a row and drag it up or down, as in Rivy's tab order editor. */
@Composable
private fun TabOrderList(order: List<MainTab>, onMove: (MainTab, Int) -> Unit) {
    val currentOrder by rememberUpdatedState(order)
    val stepPx = with(LocalDensity.current) { TAB_ROW_STEP.toPx() }
    var dragging by remember { mutableStateOf<MainTab?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val colors = MaterialTheme.colorScheme

    order.forEach { tab ->
        key(tab) {
            val active = tab == dragging
            val spec = tab.spec()
            Row(
                modifier = Modifier
                    .zIndex(if (active) 1f else 0f)
                    .graphicsLayer { translationY = if (active) dragOffset else 0f }
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .height(TAB_ROW_HEIGHT)
                    .shadow(if (active) 8.dp else 0.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (active) colors.secondaryContainer else colors.surfaceContainer)
                    .pointerInput(tab) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { dragging = tab; dragOffset = 0f },
                            onDragEnd = { dragging = null },
                            onDragCancel = { dragging = null },
                            onDrag = { change, amount ->
                                change.consume()
                                dragOffset += amount.y
                                val index = currentOrder.indexOf(tab)
                                if (dragOffset > stepPx / 2 && index < currentOrder.lastIndex) {
                                    onMove(tab, 1)
                                    dragOffset -= stepPx
                                } else if (dragOffset < -stepPx / 2 && index > 0) {
                                    onMove(tab, -1)
                                    dragOffset += stepPx
                                }
                            },
                        )
                    }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(spec.icon, null, tint = colors.onSurfaceVariant)
                Text(stringResource(spec.label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Icon(Icons.Filled.DragHandle, stringResource(R.string.tab_order_drag), tint = colors.onSurfaceVariant)
            }
        }
    }
}

private val TAB_ROW_HEIGHT = 52.dp
private val TAB_ROW_STEP = 60.dp

fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
