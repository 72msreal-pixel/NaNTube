package com.nan.nantube.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

val LucideHouse: ImageVector by lazy {
    val stroke = SolidColor(Color.Black)
    ImageVector.Builder(
        name = "LucideHouse",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        listOf(
            "M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8",
            "M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"
        ).forEach { d ->
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = stroke,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
    }.build()
}

private fun filledIcon(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d -> addPath(pathData = PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black)) }
    }.build()

val CommentPinIcon: ImageVector by lazy { filledIcon("CommentPin", "M20.97 4.55L13.81 0.05L13.49 0L13.33 0.11L12.41 1.46L12.35 1.84L12.57 2.11L13.44 2.65L13.44 2.87L9.81 8.29L9.59 8.51L8.34 8.4L6.72 8.45L4.6 11.16L4.55 11.32L4.66 11.54L8.34 13.71L8.51 13.87L8.51 14.03L5.53 19.02L2.76 24L10.4 15.12L10.84 15.22L14.19 17.28L14.52 17.28L14.68 17.17L16.52 14.25L16.47 13.87L15.39 12.14L15.28 11.76L18.85 5.96L19.07 5.91L19.83 6.39L20.32 6.34L21.24 4.93z") }

private const val SHORTS_PATH =
    "M10 14.65v-5.3L15 12l-5 2.65zm7.77-4.33c-.77-.32-1.2-.5-1.2-.5L18 9.06c1.84-.96 2.53-3.23 1.56-5.06" +
        "s-3.24-2.53-5.07-1.56L6 6.94c-1.29.68-2.07 2.04-2 3.49.07 1.42.93 2.67 2.22 3.25.03.01 1.2.5 1.2.5" +
        "L6 14.93c-1.83.97-2.53 3.24-1.56 5.07.97 1.83 3.24 2.53 5.07 1.56l8.5-4.5c1.29-.68 2.06-2.04 1.99-3.49" +
        "-.07-1.42-.94-2.68-2.23-3.25z"

private const val SHORTS_OUTLINE_PATH =
    "M17.77 10.32l-1.2-.5L18 9.06c1.84-.96 2.53-3.23 1.56-5.06s-3.24-2.53-5.07-1.56L6 6.94c-1.29.68-2.07 2.04-2 3.49" +
        ".07 1.42.93 2.67 2.22 3.25.03.01 1.2.5 1.2.5L6 14.93c-1.83.97-2.53 3.24-1.56 5.07.97 1.83 3.24 2.53 5.07 1.56" +
        "l8.5-4.5c1.29-.68 2.06-2.04 1.99-3.49-.07-1.42-.94-2.68-2.23-3.25zm-.23 5.86l-8.5 4.5c-1.34.71-3.01.2-3.72-1.14" +
        "-.71-1.34-.2-3.01 1.14-3.72l2.04-1.08v-1.21l-.69-.28-1.11-.46c-.99-.41-1.65-1.35-1.7-2.41-.05-1.06.52-2.06 1.46-2.56" +
        "l8.5-4.5c1.34-.71 3.01-.2 3.72 1.14.71 1.34.2 3.01-1.14 3.72L15.5 9.26v1.21l1.8.74c.99.41 1.65 1.35 1.7 2.41" +
        ".05 1.06-.52 2.06-1.46 2.56zM10 14.65l5-2.65-5-2.65v5.3z"

val HouseFilled: ImageVector by lazy { filledIcon("HouseFilled", "M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z") }

val HouseOutline: ImageVector by lazy {
    filledIcon("HouseOutline", "M12 5.69l5 4.5V18h-2v-6H9v6H7v-7.81l5-4.5M12 3L2 12h3v8h6v-6h2v6h6v-8h3L12 3z")
}

val ShortsFilled: ImageVector by lazy { filledIcon("ShortsFilled", SHORTS_PATH) }

val ShortsOutline: ImageVector by lazy { filledIcon("ShortsOutline", SHORTS_OUTLINE_PATH) }

private fun strokeIcon(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d ->
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
    }.build()

val IconArrowLeft: ImageVector by lazy { strokeIcon("ArrowLeft", "m12 19-7-7 7-7", "M19 12H5") }
val IconSort: ImageVector by lazy { strokeIcon("Sort", "M3 6h18", "M3 12h12", "M3 18h6") }
val IconClose: ImageVector by lazy { strokeIcon("Close", "M18 6 6 18", "m6 6 12 12") }
val IconMic: ImageVector by lazy {
    strokeIcon("Mic", "M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3Z", "M19 10v2a7 7 0 0 1-14 0v-2", "M12 19v3")
}
val IconHistory: ImageVector by lazy {
    strokeIcon("History", "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5", "M12 7v5l4 2")
}
val IconPlaylist: ImageVector by lazy { strokeIcon("Playlist", "M3 6h13", "M3 12h13", "M3 18h7", "m16 14 5 3-5 3z") }
val IconShow: ImageVector by lazy { strokeIcon("Show", "M4 4h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Z", "M8 21h8") }
val IconFillQuery: ImageVector by lazy { strokeIcon("FillQuery", "M7 17V7h10", "M17 17 7 7") }
val IconIncognito: ImageVector by lazy {
    strokeIcon(
        "Incognito",
        "M14 18a2 2 0 0 0-4 0",
        "m19 11-2.11-6.657a2 2 0 0 0-2.752-1.148l-1.276.61A2 2 0 0 1 12 4H8.5a2 2 0 0 0-1.925 1.456L5 11",
        "M2 11h20",
        "M20 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0",
        "M10 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0"
    )
}

val IconRewind: ImageVector by lazy { filledIcon("Rewind", "M22 5.5 13 12l9 6.5z", "M12 5.5 3 12l9 6.5z") }
val IconFastForward: ImageVector by lazy { filledIcon("FastForward", "M2 5.5 11 12l-9 6.5z", "M12 5.5 21 12l-9 6.5z") }
