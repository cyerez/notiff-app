package com.rez.notif.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.rez.notif.ui.theme.LocalGlass
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Cards stacked like a deck of playing cards: the top one in front, the next ones peeking out below it, a little
 * smaller. Drag the top card sideways: forward (the reading direction) it flies off and the next card rises;
 * backward the previous card slides back on top. After the last card comes the first again.
 */
@Composable
fun CardDeck(count: Int, height: Dp, modifier: Modifier = Modifier, card: @Composable (Int) -> Unit) {
    if (count <= 0) return
    val g = LocalGlass.current
    val scope = rememberCoroutineScope()
    var top by rememberSaveable { mutableIntStateOf(0) }
    if (top >= count) top = 0
    val drag = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // "Forward" is toward the start of reading: right-to-left text reads to the left, so the card flies right.
    val forward = if (rtl) 1f else -1f
    val step = with(LocalDensity.current) { 16.dp.toPx() }
    val peek = 3

    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().height(height + 16.dp * peek)
                .padding(horizontal = 16.dp)
                .pointerInput(count) {
                    width = size.width
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                val v = drag.value
                                when {
                                    // Forward: the top card leaves, the next one is on top.
                                    v * forward > width * 0.22f -> {
                                        drag.animateTo(forward * width * 1.15f, tween(240, easing = FastOutSlowInEasing))
                                        top = (top + 1) % count
                                        drag.snapTo(0f)
                                    }
                                    // Backward: the previous card comes back from the side.
                                    -v * forward > width * 0.22f -> {
                                        top = (top - 1 + count) % count
                                        drag.snapTo(forward * width * 1.15f)
                                        drag.animateTo(0f, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
                                    }
                                    else -> drag.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium))
                                }
                            }
                        },
                        onDragCancel = { scope.launch { drag.animateTo(0f) } },
                    ) { change, d ->
                        change.consume()
                        scope.launch { drag.snapTo(drag.value + d) }
                    }
                },
        ) {
            val moved = (abs(drag.value) / width).coerceIn(0f, 1f)
            // Back cards first, the top card last (on top).
            for (k in minOf(peek, count - 1) downTo 0) {
                val i = (top + k) % count
                key(i) {
                    Box(
                        Modifier.align(Alignment.TopCenter).fillMaxWidth().height(height).zIndex(-k.toFloat())
                            .graphicsLayer {
                                cameraDistance = 14f * density
                                if (k == 0) {
                                    translationX = drag.value
                                    rotationZ = drag.value / width * 7f
                                    // The top card leans back like a real card being lifted off a stack.
                                    rotationY = (drag.value / width) * 22f * forward
                                    scaleX = 1f - 0.02f * moved; scaleY = 1f - 0.02f * moved
                                } else {
                                    // As the top card moves away, each card behind steps up toward the front.
                                    val depth = k - if (drag.value * forward > 0) moved else 0f
                                    translationY = depth * step
                                    val s = 1f - 0.045f * depth
                                    scaleX = s; scaleY = s
                                    alpha = if (depth > peek - 0.5f) (peek - depth).coerceIn(0f, 1f) * 2f else 1f
                                    rotationX = -depth * 3.5f
                                }
                            },
                    ) { card(i) }
                }
            }
        }
        // Which card is on top.
        if (count > 1) Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0 until count) {
                Box(
                    Modifier.height(6.dp).width(if (i == top) 18.dp else 6.dp)
                        .background(if (i == top) g.accent else g.textDim.copy(alpha = 0.35f), RoundedCornerShape(3.dp)),
                )
            }
        }
    }
}
