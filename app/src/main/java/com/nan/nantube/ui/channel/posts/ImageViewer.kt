package com.nan.nantube.ui.channel.posts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.nan.nantube.ui.IconClose

private const val MAX_ZOOM = 5f

@Composable
internal fun ImageViewer(images: List<String>, startIndex: Int, onClose: () -> Unit) {
    if (images.isEmpty()) return
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, images.lastIndex)) { images.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                pageSpacing = 16.dp
            ) { page ->
                ZoomableImage(images[page], current = pager.currentPage == page)
            }
            if (images.size > 1) {
                Text(
                    "${pager.currentPage + 1} / ${images.size}",
                    fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color.White,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp)
                        .clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            Box(
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 8.dp, end = 12.dp)
                    .size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) {
                Icon(IconClose, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
    }
}

private fun fullSize(url: String): String {
    val host = url.substringAfter("://").substringBefore('/')
    if (!host.endsWith("ggpht.com") && !host.endsWith("googleusercontent.com")) return url
    return url.replace(Regex("=(?:s|w)\\d+[^/]*$"), "=s0")
}

@Composable
private fun ZoomableImage(url: String, current: Boolean) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var source by remember(url) { mutableStateOf(fullSize(url)) }
    var loading by remember(url) { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    var settle by remember { mutableStateOf<Job?>(null) }

    // Thả tay -> thu ảnh về cỡ ban đầu (kiểu YouTube).
    fun springBack() {
        val fromScale = scale
        val fromOffset = offset
        if (fromScale <= 1f && fromOffset == Offset.Zero) return
        settle?.cancel()
        settle = scope.launch {
            animate(0f, 1f, animationSpec = tween(250, easing = FastOutSlowInEasing)) { t, _ ->
                scale = fromScale + (1f - fromScale) * t
                offset = fromOffset * (1f - t)
            }
            scale = 1f
            offset = Offset.Zero
        }
    }

    LaunchedEffect(current) {
        if (!current) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    fun clamp(value: Offset, s: Float): Offset {
        val maxX = box.width * (s - 1f) / 2f
        val maxY = box.height * (s - 1f) / 2f
        return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
    }

    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    settle?.cancel()
                    do {
                        val event = awaitPointerEvent()
                        val pinch = event.changes.size > 1
                        if (pinch || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = false)
                            val center = Offset(box.width / 2f, box.height / 2f)
                            if (!zoom.isFinite() || zoom <= 0f) continue
                            val newScale = (scale * zoom).coerceIn(1f, MAX_ZOOM)
                            val applied = newScale / scale
                            val newOffset = if (newScale <= 1f) Offset.Zero
                            else clamp(offset * applied + pan + (centroid - center) * (1f - applied), newScale)
                            if (!newOffset.x.isFinite() || !newOffset.y.isFinite()) continue
                            if (newScale != scale || newOffset != offset) {
                                scale = newScale
                                offset = newOffset
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    springBack()
                }
            }
    ) {
        val ctx = LocalContext.current
        // Software bitmap, giới hạn 2048px: bitmap phần cứng/quá lớn bị GPU vẽ đen khi phóng to.
        val request = remember(source) {
            ImageRequest.Builder(ctx)
                .data(source)
                .size(Size(2048, 2048))
                .allowHardware(false)
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            onSuccess = { loading = false },
            onError = {
                if (source != url) {
                    source = url
                } else {
                    loading = false
                }
            },
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            }
        )
        if (loading) {
            CircularProgressIndicator(
                color = Color.White, strokeWidth = 2.dp,
                modifier = Modifier.align(Alignment.Center).size(32.dp)
            )
        }
    }
}
