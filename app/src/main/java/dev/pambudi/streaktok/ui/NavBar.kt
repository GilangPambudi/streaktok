@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.pambudi.streaktok.ui

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
            onSelect = onSelect,
            modifier = modifier,
        )
    }
}

private val PILL_HEIGHT = 72.dp
private val PILL_MARGIN = 16.dp
private val PILL_INSET = 6.dp

/**
 * Floating pill in the Sheesh style: every tab gets an equal slot, and one indicator the size of a
 * whole slot (icon and label together) slides between them with an expressive spring. Its size never
 * changes while it moves, only its position.
 */
@Composable
private fun PillBar(
    tabs: List<MainTab>,
    current: MainTab?,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val slots = remember(tabs) { mutableStateMapOf<Int, LayoutCoordinates>() }
    var box by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val index = tabs.indexOf(current).coerceAtLeast(0)
    val position by animateFloatAsState(
        targetValue = index.toFloat(),
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "pill_indicator",
    )
    val clamped = position.coerceIn(0f, tabs.lastIndex.coerceAtLeast(0).toFloat())
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme

    Surface(
        shape = CircleShape,
        color = colors.surfaceContainerHigh,
        shadowElevation = 8.dp,
        tonalElevation = 3.dp,
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.65f)),
        modifier = modifier
            .navigationBarsPadding()
            .padding(PILL_MARGIN)
            .fillMaxWidth()
            .height(PILL_HEIGHT),
    ) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { box = it }) {
            val origin = box
            val from = slots[floor(clamped).toInt()]
            val to = slots[ceil(clamped).toInt()]
            if (origin != null && from != null && to != null && origin.isAttached && from.isAttached && to.isAttached) {
                val rect: Rect = lerp(
                    origin.localBoundingBoxOf(from),
                    origin.localBoundingBoxOf(to),
                    clamped - floor(clamped),
                )
                with(density) {
                    Box(
                        Modifier
                            .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                            .size(rect.width.toDp(), rect.height.toDp())
                            .clip(CircleShape)
                            .background(colors.primaryContainer),
                    )
                }
            }
            Row(
                Modifier.fillMaxSize().padding(PILL_INSET),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { i, tab ->
                    PillTab(
                        spec = tab.spec(),
                        selected = i == clamped.roundToInt(),
                        onPlaced = { slots[i] = it },
                        onClick = { onSelect(tab) },
                        modifier = Modifier.weight(1f),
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
    onPlaced: (LayoutCoordinates) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    // Icon and label share one colour; the indicator behind them fills the whole slot.
    val tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant
    Column(
        modifier = modifier
            .fillMaxHeight()
            .onGloballyPositioned(onPlaced)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = ripple(bounded = true), onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(if (selected) spec.selected else spec.icon, null, tint = tint, modifier = Modifier.size(24.dp))
        Text(
            stringResource(spec.label),
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
        )
    }
}
