package app.vukho.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.vukho.session.Phase
import app.vukho.session.SessionBus
import app.vukho.ui.theme.Ios
import app.vukho.ui.theme.Type
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun OverlayHost(
    expanded: Boolean,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onDrag: (Int, Int) -> Unit,
    onDragEnd: () -> Unit,
    onStartStop: () -> Unit,
    onOpenApp: () -> Unit,
) {
    if (!expanded) {
        Bubble(Modifier.dragOrTap(onDrag, onDragEnd, onExpand))
    } else {
        Panel(onCollapse, onDrag, onDragEnd, onStartStop, onOpenApp)
    }
}

@Composable
private fun Bubble(modifier: Modifier) {
    val status by SessionBus.status.collectAsStateWithLifecycle()
    val ring = when (status.phase) {
        Phase.ERROR -> Ios.red
        Phase.SPEAKING -> Ios.blue
        Phase.LISTENING -> Ios.green
        else -> Color.White.copy(alpha = 0.28f)
    }
    Box(
        modifier
            .size(58.dp)
            .clip(CircleShape)
            .background(Color(0xCC1C1C1E))
            .border(1.5.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        GlyphMark(Glyph.Bars, Color.White, Modifier.size(22.dp))
    }
}

@Composable
private fun Panel(
    onCollapse: () -> Unit,
    onDrag: (Int, Int) -> Unit,
    onDragEnd: () -> Unit,
    onStartStop: () -> Unit,
    onOpenApp: () -> Unit,
) {
    val screen = LocalConfiguration.current
    val width = minOf(332, screen.screenWidthDp - 16).dp
    val maxHeight = (screen.screenHeightDp * 0.72f).dp
    Column(
        Modifier
            .width(width)
            .heightIn(max = maxHeight)
            .clip(RoundedCornerShape(28.dp))
            .background(Color(0xD91C1C1E))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(28.dp))
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .dragOrTap(onDrag, onDragEnd, onTap = {})
                    .padding(start = 10.dp, top = 6.dp, bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .padding(bottom = 8.dp)
                        .size(width = 36.dp, height = 5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.28f)),
                )
                TextBlock("В ухо", Type.bodyMedium, Modifier.fillMaxWidth())
            }
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable(onClick = onCollapse),
                contentAlignment = Alignment.Center,
            ) {
                GlyphMark(Glyph.ChevronDown, Color.White, Modifier.size(16.dp))
            }
        }
        SettingsPane(
            compact = true,
            handleSystemBack = false,
            permissions = null,
            onStartStop = onStartStop,
            onOpenApp = onOpenApp,
        )
    }
}

private fun Modifier.dragOrTap(
    onDrag: (Int, Int) -> Unit,
    onDragEnd: () -> Unit,
    onTap: () -> Unit,
): Modifier = pointerInput(onTap) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var dragging = false
        var total = 0f
        val slop = viewConfiguration.touchSlop
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (dragging) onDragEnd() else onTap()
                break
            }
            val delta = change.positionChange()
            total += abs(delta.x) + abs(delta.y)
            if (!dragging && total > slop) dragging = true
            if (dragging) {
                change.consume()
                onDrag(delta.x.roundToInt(), delta.y.roundToInt())
            }
        }
    }
}
