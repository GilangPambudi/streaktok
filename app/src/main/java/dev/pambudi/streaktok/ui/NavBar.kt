@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.pambudi.streaktok.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.pambudi.streaktok.R
import dev.pambudi.streaktok.data.MainTab
import dev.pambudi.streaktok.data.NavStyle
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

data class TabSpec(val route: String, @StringRes val label: Int, val selected: ImageVector, val icon: ImageVector)

fun MainTab.spec(): TabSpec = when (this) {
    MainTab.HOME -> TabSpec(Routes.HOME, R.string.tab_home, Icons.Filled.LocalFireDepartment, Icons.Outlined.LocalFireDepartment)
    MainTab.CHATS -> TabSpec(Routes.CHATS, R.string.tab_chats, Icons.Filled.Forum, Icons.Outlined.Forum)
    MainTab.HISTORY -> TabSpec(Routes.HISTORY, R.string.tab_history, Icons.Filled.History, Icons.Outlined.History)
    MainTab.SETTINGS -> TabSpec(Routes.SETTINGS, R.string.tab_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

/** Bottom navigation in the chosen style. */
@Composable
fun MainNavBar(
    style: NavStyle,
    tabs: List<MainTab>,
    current: MainTab?,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (style) {
        NavStyle.CLASSIC -> NavigationBar(modifier) {
            tabs.forEach { tab ->
                val spec = tab.spec()
                val selected = tab == current
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(tab) },
                    icon = { Icon(if (selected) spec.selected else spec.icon, null) },
                    label = { Text(stringResource(spec.label)) },
                )
            }
        }
        NavStyle.PILL, NavStyle.PILL_LABEL -> PillBar(
            tabs = tabs,
            current = current,
            wideIndicator = style == NavStyle.PILL_LABEL,
            onSelect = onSelect,
            modifier = modifier,
        )
    }
}

private val PILL_HEIGHT = 72.dp
private val PILL_MARGIN = 16.dp

/**
 * Floating pill, after Rivy's PillBar: one indicator that slides between tabs with an
 * expressive spring instead of each tab lighting up on its own.
 */
@Composable
private fun PillBar(
    tabs: List<MainTab>,
    current: MainTab?,
    wideIndicator: Boolean,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val slots = remember(tabs, wideIndicator) { mutableStateMapOf<Int, LayoutCoordinates>() }
    var box by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val index = tabs.indexOf(current).coerceAtLeast(0)
    val position by animateFloatAsState(
        targetValue = index.toFloat(),
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "pill_indicator",
    )
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme

    Surface(
        shape = CircleShape,
        color = colors.surfaceContainerHigh,
        shadowElevation = 8.dp,
        tonalElevation = 3.dp,
        modifier = modifier
            .navigationBarsPadding()
            .padding(PILL_MARGIN)
            .fillMaxWidth()
            .height(PILL_HEIGHT),
    ) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { box = it }) {
            val origin = box
            val from = slots[floor(position).toInt()]
            val to = slots[ceil(position).toInt()]
            if (origin != null && from != null && to != null && origin.isAttached && from.isAttached && to.isAttached) {
                val rect: Rect = lerp(
                    origin.localBoundingBoxOf(from),
                    origin.localBoundingBoxOf(to),
                    position - floor(position),
                )
                with(density) {
                    Box(
                        Modifier
                            .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                            .size(rect.width.toDp(), rect.height.toDp())
                            .clip(CircleShape)
                            .background(colors.secondaryContainer),
                    )
                }
            }
            Row(
                Modifier.fillMaxSize().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { i, tab ->
                    PillTab(
                        spec = tab.spec(),
                        selected = i == position.roundToInt(),
                        wideIndicator = wideIndicator,
                        onIndicatorPlaced = { slots[i] = it },
                        onClick = { onSelect(tab) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PillTab(
    spec: TabSpec,
    selected: Boolean,
    wideIndicator: Boolean,
    onIndicatorPlaced: (LayoutCoordinates) -> Unit,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    // Pill: the indicator sits behind the icon. Pill + label: it wraps icon and label together.
    var outer = Modifier.clip(CircleShape)
    if (wideIndicator) outer = outer.widthIn(min = 76.dp).onGloballyPositioned(onIndicatorPlaced)
    Column(
        modifier = outer
            .clickable(interactionSource = interaction, indication = ripple(), onClick = onClick)
            .padding(horizontal = if (wideIndicator) 12.dp else 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (wideIndicator) 2.dp else 4.dp),
    ) {
        var iconBox = Modifier.size(width = if (wideIndicator) 24.dp else 60.dp, height = if (wideIndicator) 24.dp else 32.dp)
        if (!wideIndicator) iconBox = iconBox.onGloballyPositioned(onIndicatorPlaced)
        Box(iconBox, contentAlignment = Alignment.Center) {
            Icon(if (selected) spec.selected else spec.icon, null, tint = tint, modifier = Modifier.size(24.dp))
        }
        Text(
            stringResource(spec.label),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
