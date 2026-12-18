package com.hackneyed.hkplayer.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Height of the expanded One UI viewing area (title + subtitle + lifted padding). */
val OneUiExpandedHeaderHeight: Dp = 112.dp

/**
 * State for a Samsung One UI style collapsing header: [offset] grows from 0
 * (fully expanded) to [maxOffsetPx] (fully collapsed) as the content scrolls.
 */
class CollapsibleHeaderState internal constructor(val maxOffsetPx: Float) {
    var offset by mutableFloatStateOf(0f)
        internal set

    val fraction: Float
        get() = if (maxOffsetPx > 0f) (offset / maxOffsetPx).coerceIn(0f, 1f) else 0f
}

@Composable
fun rememberCollapsibleHeaderState(
    expandedHeight: Dp = OneUiExpandedHeaderHeight
): CollapsibleHeaderState {
    val density = LocalDensity.current
    return remember(expandedHeight, density) {
        CollapsibleHeaderState(with(density) { expandedHeight.toPx() })
    }
}

/**
 * Nested scroll behavior that collapses the header while scrolling down and
 * expands it again when pulling down at the top of the content, snapping to
 * the nearest end after a fling.
 *
 * [atTop] lets a parent list tell the connection when its content is already
 * at the top, so a downward pull expands the header before a pull-to-refresh
 * indicator (which sits closer to the list) consumes the gesture.
 */
fun CollapsibleHeaderState.nestedScrollConnection(
    atTop: () -> Boolean = { false }
): NestedScrollConnection =
    object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y >= 0f) {
                // Pulling down at the very top: expand the header first.
                if (available.y > 0f && offset > 0f && atTop()) {
                    val newOffset = (offset - available.y).coerceIn(0f, maxOffsetPx)
                    val consumed = -(newOffset - offset)
                    offset = newOffset
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }
            // Scrolling content up: collapse the header first.
            val newOffset = (offset - available.y).coerceIn(0f, maxOffsetPx)
            val consumed = -(newOffset - offset)
            offset = newOffset
            return Offset(0f, consumed)
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            // Pulling down with nothing left to scroll: expand the header.
            if (available.y <= 0f) return Offset.Zero
            val newOffset = (offset - available.y).coerceIn(0f, maxOffsetPx)
            val consumed = -(newOffset - offset)
            offset = newOffset
            return Offset(0f, consumed)
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            val target = if (offset > maxOffsetPx / 2f) maxOffsetPx else 0f
            if (offset != target) {
                animate(offset, target, animationSpec = tween(220)) { value, _ ->
                    offset = value
                }
            }
            return Velocity.Zero
        }
    }

/** Attaches [connection] to this element's nested scroll chain. */
fun Modifier.collapsibleHeaderScroll(
    state: CollapsibleHeaderState,
    connection: NestedScrollConnection = state.nestedScrollConnection()
): Modifier = nestedScroll(connection)

/**
 * Samsung One UI style header: a large left-aligned title with a subtitle in
 * an expanded viewing area on top of a compact action bar. As [state] collapses,
 * the viewing area shrinks away and the title fades into the action bar.
 */
@Composable
fun OneUiHeader(
    title: String,
    subtitle: String,
    state: CollapsibleHeaderState,
    modifier: Modifier = Modifier,
    actionBarHorizontalPadding: Dp = 12.dp,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit
) {
    val density = LocalDensity.current
    val fraction = state.fraction
    val expandedHeight = with(density) {
        (state.maxOffsetPx - state.offset).coerceAtLeast(0f).toDp()
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Expanded viewing area: large title + subtitle, clipped away on scroll.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(expandedHeight)
                .clipToBounds()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 32.dp, bottom = 20.dp)
                    .graphicsLayer {
                        alpha = (1f - fraction * 1.5f).coerceIn(0f, 1f)
                        translationY = -state.offset * 0.25f
                        val scale = 1f - fraction * 0.08f
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
            ) {
                Text(
                    text = title,
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.5).sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // Compact action bar, pinned above the list.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = actionBarHorizontalPadding)
                .padding(bottom = 4.dp)
                .height(40.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            leading?.invoke()
            Text(
                text = title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (leading != null) 4.dp else 8.dp, end = 8.dp)
                    .graphicsLayer {
                        // Only fades in during the last part of the collapse.
                        alpha = ((fraction - 0.55f) / 0.45f).coerceIn(0f, 1f)
                    }
            )
            actions()
        }
    }
}
