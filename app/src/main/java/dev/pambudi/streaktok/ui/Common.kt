@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.pambudi.streaktok.ui

import androidx.compose.runtime.compositionLocalOf
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.ChatTarget
import dev.pambudi.streaktok.data.Health
import dev.pambudi.streaktok.ui.theme.LocalStatusColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// ── Formatting ─────────────────────────────────────────────────────────────

private val timeFmt = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val dateFmt = DateTimeFormatter.ofPattern("EEE d MMM")

fun formatWhen(context: Context, millis: Long?): String {
    if (millis == null) return context.getString(R.string.never)
    val dt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val day = dt.toLocalDate()
    val today = LocalDate.now()
    val time = dt.format(timeFmt)
    return when (day) {
        today -> context.getString(R.string.today_at, time)
        today.plusDays(1) -> context.getString(R.string.tomorrow_at, time)
        today.minusDays(1) -> context.getString(R.string.yesterday_at, time)
        else -> "${dt.format(dateFmt)}, $time"
    }
}

fun formatTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(timeFmt)

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return if (s < 60) "${s}s" else "${s / 60}m ${s % 60}s"
}

// ── Streak status ──────────────────────────────────────────────────────────

fun health(chats: List<ChatTarget>, sessionValid: Boolean): Health {
    val enabled = chats.filter { it.enabled }
    if (enabled.isEmpty()) return Health.IDLE
    if (!sessionValid) return Health.CRITICAL
    val worst = enabled.maxOf { it.consecutiveFailures }
    return when {
        worst >= 3 -> Health.CRITICAL
        worst >= 1 -> Health.WARNING
        else -> Health.GOOD
    }
}

/** Enabled chats without a message today that failed last time: what "Retry failed" sends to. */
fun failedTodayIds(chats: List<ChatTarget>): List<String> =
    chats.filter { it.enabled && !it.sentToday() && it.consecutiveFailures > 0 }.map { it.id }

fun hasNotificationPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

// ── Small shared pieces ────────────────────────────────────────────────────

/**
 * Room the floating pill navbar covers at the bottom of tab screens. Like Rivy, content scrolls behind
 * the pill instead of stopping above it, so scrollable screens end with this much space.
 */
val LocalNavBarSpace = compositionLocalOf { 0.dp }

/** Tab screens sit above the navigation bar, which already handles the bottom inset. */
val TabInsets: WindowInsets
    @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
    )
}

enum class Tone { GOOD, WARN, BAD, NEUTRAL }

@Composable
fun toneColors(tone: Tone): Pair<Color, Color> {
    val s = LocalStatusColors.current
    val c = MaterialTheme.colorScheme
    return when (tone) {
        Tone.GOOD -> s.goodContainer to s.onGoodContainer
        Tone.WARN -> s.warnContainer to s.onWarnContainer
        Tone.BAD -> c.errorContainer to c.onErrorContainer
        Tone.NEUTRAL -> c.secondaryContainer to c.onSecondaryContainer
    }
}

@Composable
fun StatusPill(text: String, tone: Tone, icon: ImageVector? = null) {
    val (bg, fg) = toneColors(tone)
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(PaddingValues(horizontal = 10.dp, vertical = 4.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(14.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

/** Expressive "cookie" avatar used for chats and the hero icon. */
@Composable
fun ShapeBadge(
    size: Dp,
    container: Color,
    modifier: Modifier = Modifier,
    group: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shape = if (group) MaterialShapes.Clover4Leaf.toShape() else MaterialShapes.Cookie9Sided.toShape()
    Surface(shape = shape, color = container, modifier = modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ShapeBadge(96.dp, MaterialTheme.colorScheme.primaryContainer) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(40.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
