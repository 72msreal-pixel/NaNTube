package com.nan.nantube.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.util.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.ImageBitmap
import com.nan.nantube.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val LOGO_SRC_Y = 53
private const val LOGO_SRC_W = 384
private const val LOGO_SRC_H = 278

private const val LOGO_W = 209f
private const val SCALE_SHRINK = 0.80f

private const val BAR_HALF_START = 103f
private const val BAR_HALF_END = 185f
private const val BAR_THICK = 6f
private const val TRI_W = 26f
private const val TRI_H = 30f
private const val TRI_GAP = 16f
private const val TIP_START = 0.72f

private val ProgressRed = Color(0xFFFF0033)
private val ProgressPink = Color(0xFFFF2791)

private const val HOLD_MS = 600
private const val PULSE_MS = 110
private const val PULSE_HOLD_MS = 110
private const val MORPH_MS = 100
private const val BAR_MS = 330
private const val PROGRESS_MS = 1100
private const val BOUNCE_MS = 160
private const val BOUNCE_OUT = -0.08f
private const val COLLAPSE_MS = 400
private const val EXIT_MS = 180

private const val PROGRESS_HOLD = 0.80f
private const val PROGRESS_CREEP = 0.95f
private const val MAX_WAIT_MS = 3000
private const val SETTLE_MS = 120
private const val FINISH_MS = 200

object SplashGate {
    var ready by mutableStateOf(false)
}

@Composable
fun SplashIntro(onFinished: () -> Unit) {
    val logo: ImageBitmap = ImageBitmap.imageResource(R.drawable.nantube_logo)

    val pulse = remember { Animatable(1f) }
    val morph = remember { Animatable(0f) }
    val bar = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }
    val collapse = remember { Animatable(0f) }
    val exit = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        delay(HOLD_MS.toLong())
        pulse.animateTo(SCALE_SHRINK, tween(PULSE_MS, easing = FastOutSlowInEasing))
        delay(PULSE_HOLD_MS.toLong())
        morph.animateTo(1f, tween(MORPH_MS, easing = LinearEasing))
        coroutineScope {
            launch { progress.animateTo(PROGRESS_HOLD, tween(PROGRESS_MS, easing = FastOutLinearInEasing)) }
            bar.animateTo(1f, tween(BAR_MS, easing = FastOutSlowInEasing))
        }
        if (!SplashGate.ready) {
            coroutineScope {
                val creep = launch { progress.animateTo(PROGRESS_CREEP, tween(MAX_WAIT_MS, easing = LinearEasing)) }
                withTimeoutOrNull(MAX_WAIT_MS.toLong()) { snapshotFlow { SplashGate.ready }.first { it } }
                creep.cancel()
            }
        }
        delay(SETTLE_MS.toLong())
        progress.animateTo(1f, tween(FINISH_MS, easing = FastOutSlowInEasing))
        // Nảy: thanh bung nhẹ ra hai đầu rồi mới thu vào
        collapse.animateTo(BOUNCE_OUT, tween(BOUNCE_MS, easing = FastOutSlowInEasing))
        // Intro bắt đầu ẩn khi nút play gần tới tâm, tới tâm là ẩn xong
        coroutineScope {
            launch { collapse.animateTo(1f, tween(COLLAPSE_MS, easing = FastOutSlowInEasing)) }
            exit.animateTo(0f, tween(EXIT_MS, delayMillis = COLLAPSE_MS - EXIT_MS, easing = LinearEasing))
        }
        onFinished()
    }

    val logoTint = NanColors.Text
    val barGray = NanColors.adaptive(Color(0xFFCCCCCC), Color(0xFFDDDDDD))
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exit.value }
            .background(NanColors.Background)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val u = size.width / 720f
            val cx = size.width / 2f
            val cy = size.height / 2f
            val m = morph.value

            if (m < 1f) {
                val w = LOGO_W * u
                val h = w * LOGO_SRC_H / LOGO_SRC_W
                val sx = pulse.value * (1f + 0.12f * m)
                val sy = pulse.value * (1f - 0.75f * m)
                withTransform({ scale(sx, sy, pivot = Offset(cx, cy)) }) {
                    drawImage(
                        image = logo,
                        srcOffset = IntOffset(0, LOGO_SRC_Y),
                        srcSize = IntSize(LOGO_SRC_W, LOGO_SRC_H),
                        dstOffset = IntOffset((cx - w / 2f).toInt(), (cy - h / 2f).toInt()),
                        dstSize = IntSize(w.toInt(), h.toInt()),
                        alpha = 1f - m
                    )
                }
            }

            if (m > 0f) {
                val half = (BAR_HALF_START + (BAR_HALF_END - BAR_HALF_START) * bar.value) * u
                val triW = TRI_W * u
                val triH = TRI_H * u
                val thick = BAR_THICK * u
                // Load xong: hai đầu thanh thu vào trong, nút play trượt theo ra giữa màn hình
                val c = collapse.value
                val left = lerp(cx - half, cx - triW / 2f, c)
                val right = lerp(cx + half, cx, c)

                val tri = Path().apply {
                    moveTo(left, cy - triH / 2f)
                    lineTo(left + triW, cy)
                    lineTo(left, cy + triH / 2f)
                    close()
                }
                drawPath(tri, logoTint.copy(alpha = m), style = Fill)

                // Khe hở mở dần cùng lúc thanh dãn ra
                val gap = TRI_GAP * u * bar.value * (1f - c * 4f).coerceIn(0f, 1f)
                val barX = left + triW + gap
                val barLen = (right - barX).coerceAtLeast(0f)
                if (barLen > 0.5f) drawRoundRect(
                    color = barGray.copy(alpha = m),
                    topLeft = Offset(barX, cy - thick / 2f),
                    size = Size(barLen, thick),
                    cornerRadius = CornerRadius(1f * u)
                )

                val redLen = barLen * progress.value
                if (redLen > 0.5f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            0f to ProgressRed,
                            TIP_START to ProgressRed,
                            1f to ProgressPink,
                            startX = barX,
                            endX = barX + redLen
                        ),
                        topLeft = Offset(barX, cy - thick / 2f),
                        size = Size(redLen, thick),
                        cornerRadius = CornerRadius(1f * u)
                    )
                }
            }
        }
    }
}
