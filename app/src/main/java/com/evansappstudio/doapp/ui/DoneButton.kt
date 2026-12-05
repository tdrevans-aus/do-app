package com.evansappstudio.doapp.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.evansappstudio.doapp.R
import kotlinx.coroutines.delay

/**
 * The reminder card's Done button: a tick and the word "Done", so it can't be read as an
 * on/off switch. Tapping fills it and draws the tick for [TICK_MS], holds the completed
 * tick for [TICK_HOLD_MS], then calls [onDone] so the row can leave the list.
 * Compose scales the tick by the system animator duration scale, so with animations off
 * the tick lands at once and the hold is shortened to [TICK_HOLD_REDUCED_MS].
 */
@Composable
fun DoneButton(title: String, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val said = stringResource(R.string.row_done_named, title)
    var tapped by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val latestDone by rememberUpdatedState(onDone)
    LaunchedEffect(tapped) {
        if (!tapped) return@LaunchedEffect
        progress.animateTo(1f, tween(durationMillis = TICK_MS, easing = LinearEasing))
        val scale = coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
        val holdMs = tickHoldMs(scale)
        if (scale == 0f) {
            // A tween would be skipped when animations are off, so use a short
            // real-time delay to keep the completed tick visible.
            delay(holdMs.toLong())
        } else {
            // A tween so the hold follows the animator scale and the Compose
            // test clock can see it.
            Animatable(0f).animateTo(1f, tween(durationMillis = holdMs, easing = LinearEasing))
        }
        latestDone()
    }
    val ink = DoLook.Ink
    val ground = DoLook.Surface
    val fill by animateColorAsState(if (tapped) ink else ground, tween(TICK_MS / 2), label = "doneFill")
    val tickColour = if (tapped) ground else ink
    Surface(
        onClick = { if (!tapped) tapped = true },
        color = fill,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.5.dp, ink),
        modifier = modifier
            .defaultMinSize(minHeight = DoLook.MinTouch)
            .semantics { contentDescription = said; role = Role.Button },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            TickMark(progress = if (tapped) progress.value else 1f, colour = tickColour)
            Text(
                stringResource(R.string.action_done),
                style = MaterialTheme.typography.labelLarge,
                color = tickColour,
            )
        }
    }
}

/** A tick drawn from its short stroke to its long stroke as [progress] goes 0 to 1. */
@Composable
private fun TickMark(progress: Float, colour: Color) {
    Canvas(Modifier.size(18.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.16f, size.height * 0.54f)
            lineTo(size.width * 0.40f, size.height * 0.78f)
            lineTo(size.width * 0.86f, size.height * 0.24f)
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val visible = Path()
        measure.getSegment(0f, measure.length * progress.coerceIn(0f, 1f), visible, true)
        drawPath(
            visible,
            colour,
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** How long the tick takes to draw, at normal animation speed. */
const val TICK_MS = 320

/** How long the completed tick stays on the row before the row starts to leave. */
const val TICK_HOLD_MS = 400

/** When system animations are off, still show the completed tick briefly. */
const val TICK_HOLD_REDUCED_MS = 150

/** Fade-out when the row leaves the list after Done. */
const val TICK_LEAVE_MS = 220

/** Hold after the tick; shortened when the system animator duration scale is 0. */
fun tickHoldMs(durationScale: Float): Int =
    if (durationScale == 0f) TICK_HOLD_REDUCED_MS else TICK_HOLD_MS
