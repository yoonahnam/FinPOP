package com.finpop.app.ui.component

import com.finpop.app.ui.FinPopColors
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.sin

private val LoadingPaper = FinPopColors.Cream
private val TicketLemon = Color(0xFFFFED75)

@Composable
internal fun FinPopLoadingScreen(
    message: String,
    ready: Boolean = false,
    onFinished: () -> Unit = {},
    onExit: (() -> Unit)? = null,
) {
    val progress = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onFinished)
    LaunchedEffect(ready) {
        if (ready) {
            progress.animateTo(1f, tween(500))
            delay(100)
            finish()
        } else {
            // Requests have no byte-level progress. Reserve 100% for confirmed completion.
            progress.animateTo(0.94f, tween(3200))
        }
    }
    val wave = rememberInfiniteTransition(label = "Loading waves")
    val phase by wave.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1650, easing = LinearEasing), RepeatMode.Restart),
        label = "Wave phase",
    )

    BoxWithConstraints(Modifier.fillMaxSize().background(LoadingPaper)) {
        val ticketHeight = minOf(245.dp, maxHeight * 0.44f)
        Canvas(Modifier.matchParentSize()) {
            val fraction = progress.value
            if (fraction > 0f) {
                val amplitude = 13.dp.toPx() * minOf(fraction * 12, (1f - fraction) * 12, 1f)
                val level = size.height * (1f - fraction)
                val back = wavePath(size.width, size.height, level, amplitude, phase, offset = -amplitude)
                val front = wavePath(size.width, size.height, level, amplitude, -phase, offset = amplitude)
                drawPath(back, FinPopColors.Sky)
                drawPath(front, Brush.verticalGradient(listOf(FinPopColors.Blue, FinPopColors.DeepBlue)))
            }
        }
        Column(
            Modifier.align(Alignment.Center).safeDrawingPadding().padding(horizontal = 20.dp)
                .widthIn(max = 360.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LoadingTicket(
                progress = progress.value,
                modifier = Modifier.fillMaxWidth().height(ticketHeight),
            )
            Column(
                Modifier.background(LoadingPaper, RoundedCornerShape(20.dp))
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "${(progress.value * 100).toInt()}%",
                    color = TicketInk, fontSize = 26.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(progress.value, 0f..1f)
                    },
                )
                Text(message, color = TicketInk, fontSize = 14.sp, textAlign = TextAlign.Center)
                if (onExit != null) TextButton(onClick = onExit) { Text("로그인 화면으로") }
            }
        }
    }
}

private fun wavePath(
    width: Float, height: Float, level: Float, amplitude: Float, phase: Float, offset: Float,
): Path = Path().apply {
    moveTo(0f, level + offset + sin(phase) * amplitude)
    for (step in 1..48) {
        val fraction = step / 48f
        lineTo(width * fraction, level + offset + sin(fraction * 8f + phase) * amplitude)
    }
    lineTo(width, height)
    lineTo(0f, height)
    close()
}

@Composable
private fun LoadingTicket(progress: Float, modifier: Modifier) {
    // The stub catches at each perforation before it breaks free.
    val tear = ((progress - 0.15f) / 0.52f).coerceIn(0f, 1f)
    val teeth = (tear * 6).toInt()
    val jerk = sin((tear * 6 - teeth) * Math.PI).toFloat()
    val split = (teeth + jerk * 0.35f) / 6f
    val release = ((progress - 0.67f) / 0.22f).coerceIn(0f, 1f)

    Canvas(modifier) {
        // Fit the rotated ticket and leave space for the stub to separate.
        val unit = minOf(size.width / 370f, size.height / 288f)
        translate((size.width - 340f * unit) / 2, (size.height - 148f * unit) / 2) {
            scale(unit, unit, Offset.Zero) {
                rotate(-30f, Offset(170f, 74f)) {
                    val main = Path().apply {
                        moveTo(19f, 27f)
                        lineTo(207f, 27f)
                        quadraticTo(211f, 39f, 220f, 39f)
                        for (tooth in 0..5) {
                            lineTo(220f - 4f * split, 45f + tooth * 13f)
                            lineTo(220f, 51f + tooth * 13f)
                        }
                        quadraticTo(211f, 116f, 207f, 128f)
                        lineTo(19f, 128f)
                        quadraticTo(9f, 128f, 9f, 118f)
                        lineTo(9f, 92f)
                        cubicTo(28f, 89f, 28f, 65f, 9f, 62f)
                        lineTo(9f, 37f)
                        quadraticTo(9f, 27f, 19f, 27f)
                        close()
                    }
                    val stub = Path().apply {
                        moveTo(233f, 27f)
                        lineTo(285f, 27f)
                        quadraticTo(294f, 27f, 294f, 37f)
                        lineTo(294f, 63f)
                        cubicTo(277f, 66f, 277f, 89f, 294f, 92f)
                        lineTo(294f, 118f)
                        quadraticTo(294f, 128f, 285f, 128f)
                        lineTo(233f, 128f)
                        quadraticTo(230f, 116f, 220f, 116f)
                        for (tooth in 5 downTo 0) {
                            lineTo(220f, 51f + tooth * 13f)
                            lineTo(220f - 4f * split, 45f + tooth * 13f)
                        }
                        quadraticTo(230f, 39f, 233f, 27f)
                        close()
                    }
                    translate(0f, 5f) { drawPath(main, TicketInk) }
                    translate(split * 10f + release * 25f, -release * 13f) {
                        rotate(split * 3f + release * 12f, Offset(223f, 77f)) {
                            translate(0f, 5f) { drawPath(stub, TicketInk) }
                            drawPath(stub, TicketLemon)
                            drawPath(stub, Color.White, style = Stroke(5f))
                            for (bar in 0..9) {
                                val x = 236f + bar * 4f
                                drawLine(TicketInk, Offset(x, 60f), Offset(x, 96f), if (bar % 3 == 0) 2.5f else 1f)
                            }
                        }
                    }
                    drawPath(main, TicketLemon)
                    drawPath(main, Color.White, style = Stroke(5f))
                    for (dot in teeth..5) {
                        drawCircle(TicketInk, 1.6f, Offset(219f, 46f + dot * 12.5f))
                    }
                    for (x in listOf(36f, 190f)) {
                        drawLine(TicketInk, Offset(x - 5f, 77f), Offset(x + 5f, 77f), 1.5f)
                        drawLine(TicketInk, Offset(x, 72f), Offset(x, 82f), 1.5f)
                    }
                    // Draw the wordmark in ticket coordinates so it scales with the artwork.
                    drawContext.canvas.nativeCanvas.drawText("FIN POP", 113f, 89f, loadingTicketPaint)
                    drawContext.canvas.nativeCanvas.drawText("ADMIT ONE", 113f, 108f, loadingStubPaint)
                }
            }
        }
    }
}

private val loadingTicketPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
    color = 0xFF171B35.toInt()
    textSize = 34f
    textAlign = android.graphics.Paint.Align.CENTER
    typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD)
}

private val loadingStubPaint = android.graphics.Paint(loadingTicketPaint).apply {
    textSize = 11f
}
