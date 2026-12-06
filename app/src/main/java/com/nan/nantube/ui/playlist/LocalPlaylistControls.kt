package com.nan.nantube.ui.playlist

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.nan.nantube.data.playlist.LocalPlaylistSort
import com.nan.nantube.ui.NanColors
import com.nan.nantube.ui.sort.SortControl

internal val PlaylistPlayIcon by lazy {
    ImageVector.Builder("PlaylistPlay", 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString("M5 3a1 1 0 0 1 1.5-.86l15 9a1 1 0 0 1 0 1.72l-15 9A1 1 0 0 1 5 21z").toNodes(), fill = SolidColor(Color.Black))
        .build()
}

@Composable
internal fun PlaylistRoundAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    cover: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    Box(
        modifier.size(40.dp).clip(CircleShape)
            .background(if (cover) Color.White else Color.White.copy(alpha = 0.16f))
            .then(if (onClick == null) Modifier else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, label, Modifier.size(if (cover) 23.dp else 24.dp), tint = if (cover) Color.Black else Color.White)
    }
}

@Composable
internal fun PlaylistCover(
    model: Any?,
    modifier: Modifier = Modifier,
    radius: Dp = 8.dp,
    enabled: Boolean = true,
    onEdit: (() -> Unit)? = null
) {
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(radius)).background(NanColors.Surface)) {
        if (model != null) AsyncImage(model, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (onEdit != null) PlaylistRoundAction(
            Lucide.Pencil, tr(TextKey.ChangeCoverPhoto), Modifier.align(Alignment.BottomEnd).padding(8.dp),
            cover = true, enabled = enabled, onClick = onEdit
        )
    }
}

@Composable
internal fun PlaylistSheetHandle() {
    Box(Modifier.padding(vertical = 8.dp).size(40.dp, 4.dp)
        .clip(CircleShape).background(NanColors.Text.copy(alpha = 0.25f)))
}

@Composable
internal fun LocalPlaylistSortControl(sort: LocalPlaylistSort, onSort: (LocalPlaylistSort) -> Unit) {
    val options = LocalPlaylistSort.entries
    SortControl(sort.label, options.map { it.label }, options.indexOf(sort), { onSort(options[it]) })
}

internal class PlaylistDragState(private val list: LazyListState) {
    var source by mutableStateOf<String?>(null)
        private set
    var target by mutableStateOf<String?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set

    fun handle(id: String, onMove: (String, String) -> Unit): Modifier = Modifier.pointerInput(id, this) {
        detectVerticalDragGestures(
            onDragStart = { source = id; target = id; offset = 0f },
            onDragEnd = {
                val destination = target
                reset()
                if (destination != null && destination != id) onMove(id, destination)
            },
            onDragCancel = ::reset,
            onVerticalDrag = { change, delta ->
                change.consume()
                val rows = list.layoutInfo.visibleItemsInfo
                val start = rows.firstOrNull { it.key == rowKey(id) }
                if (start != null) {
                    offset += delta
                    val center = start.offset + start.size / 2f + offset
                    target = rows.asSequence().filter { (it.key as? String)?.startsWith(KEY_PREFIX) == true }
                        .minByOrNull { kotlin.math.abs(it.offset + it.size / 2f - center) }
                        ?.let { (it.key as String).removePrefix(KEY_PREFIX) }
                }
            }
        )
    }

    private fun reset() {
        source = null
        target = null
        offset = 0f
    }

    companion object {
        private const val KEY_PREFIX = "local-video:"
        fun rowKey(id: String) = KEY_PREFIX + id
    }
}
