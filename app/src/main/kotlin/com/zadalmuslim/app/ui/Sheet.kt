package com.zadalmuslim.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * A panel that comes up from below. It closes by its button, by back, by a tap beside it, and by pulling it down.
 * With little in it, it is not [tall] and takes only the room it needs.
 */
@Composable
fun Sheet(title: String, onClose: () -> Unit, tall: Boolean = true, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    val pull = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { shown.targetState = false }
    LaunchedEffect(shown.isIdle, shown.currentState) { if (shown.isIdle && !shown.currentState) onClose() }
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(shown, enter = fadeIn(tween(200)), exit = fadeOut(tween(180))) {
            Box(
                Modifier.fillMaxSize().background(Color(0x73040E0A))
                    .clickable(remember { MutableInteractionSource() }, null, onClick = close).clearAndSetSemantics {},
            )
        }
        AnimatedVisibility(
            shown, Modifier.statusBarsPadding().padding(top = 24.dp).then(if (tall) Modifier.fillMaxHeight(0.92f) else Modifier).widthIn(max = 640.dp),
            enter = slideInVertically(tween(260)) { it }, exit = slideOutVertically(tween(200)) { it },
        ) {
            Column(
                Modifier.offset { IntOffset(0, pull.value.roundToInt()) }.then(if (tall) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(palette.ground)
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .navigationBarsPadding().padding(horizontal = 16.dp),
            ) {
                Column(
                    Modifier.draggable(
                        rememberDraggableState { by -> scope.launch { pull.snapTo((pull.value + by).coerceAtLeast(0f)) } },
                        Orientation.Vertical,
                        onDragStopped = { speed -> if (pull.value > 260 || speed > 1400) close() else pull.animateTo(0f) },
                    ),
                ) {
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(44.dp, 5.dp).background(palette.line, CircleShape))
                    }
                    if (tall && isCramped()) Box(Modifier.size(1.dp, 6.dp)) else Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Heading(title, Modifier.weight(1f), 20.sp)
                        RoundButton(R.drawable.ic_close, "أغلق", close, background = palette.card)
                    }
                }
                content(close)
            }
        }
    }
}
