package com.nan.nantube.ui

import com.nan.nantube.ui.general.PlayerStats
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Settings
import com.nan.nantube.data.CaptionTrack
import com.nan.nantube.data.ShortsCaptions
import com.nan.nantube.data.ShortsPlayback
import com.nan.nantube.data.SleepTimer
import com.nan.nantube.data.WatchPrefs

internal enum class WatchSheetPage(private val textKey: TextKey?) {
    Main(null),
    Quality(TextKey.Quality),
    Speed(TextKey.PlaybackSpeed),
    Audio(TextKey.AudioVersion),
    Captions(TextKey.Caption),
    More(TextKey.OtherOptions),
    Sleep(TextKey.SleepTimer),
    Seek(TextKey.RewindStepWhenDoubleClicking),
    HoldSpeed(TextKey.FastForwardSpeedWhenHeld),
    Pitch(TextKey.VoiceChanger),
    Equalizer(TextKey.Equalizer);

    val title: String get() = textKey?.let { tr(it) } ?: ""
}

private fun parentOf(page: WatchSheetPage) =
    if (page == WatchSheetPage.Sleep || page == WatchSheetPage.Seek || page == WatchSheetPage.HoldSpeed) WatchSheetPage.More else WatchSheetPage.Main

private fun lucide(name: String, vararg paths: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { d ->
            addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
    }.build()

private val QualityIcon: ImageVector by lazy {
    lucide(
        "WatchSheetQuality",
        "M21 4h-7", "M10 4H3", "M21 12h-9", "M8 12H3", "M21 20h-5", "M12 20H3", "M14 2v4", "M8 10v4", "M16 18v4"
    )
}
private val SpeedIcon: ImageVector by lazy {
    ImageVector.Builder("WatchSheetSpeed", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = PathParser().parsePathString(
                "M10,7.5v9l6,-4.5zM11,4.07V2.05c-2.01,0.2 -3.84,1 -5.32,2.21L7.1,5.69c1.11,-0.86 2.44,-1.44 3.9,-1.62zM5.69,7.1L4.26,5.68" +
                    "C3.05,7.16 2.25,8.99 2.05,11h2.02c0.18,-1.46 0.76,-2.79 1.62,-3.9zM4.07,13H2.05c0.2,2.01 1,3.84 2.21,5.32l1.43,-1.43" +
                    "c-0.86,-1.1 -1.44,-2.43 -1.62,-3.89zM5.68,19.74C7.16,20.95 9,21.75 11,21.95v-2.02c-1.46,-0.18 -2.79,-0.76 -3.9,-1.62l-1.42,1.43z" +
                    "M22,12c0,5.16 -3.92,9.42 -8.95,9.95v-2.02C16.97,19.41 20,16.05 20,12s-3.03,-7.41 -6.95,-7.93V2.05C18.08,2.58 22,6.84 22,12z"
            ).toNodes(),
            fill = SolidColor(Color.Black)
        )
    }.build()
}
private val CaptionsIcon: ImageVector by lazy {
    lucide(
        "WatchSheetCaptions",
        "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z",
        "M10.5 10a2 2 0 1 0 0 4",
        "M16.5 10a2 2 0 1 0 0 4"
    )
}
internal val OnTheGoIcon: ImageVector by lazy {
    ImageVector.Builder("WatchSheetOnTheGo", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = PathParser().parsePathString(
                "M12,3c-4.97,0 -9,4.03 -9,9v7c0,1.1 0.9,2 2,2h4v-8H5v-1c0,-3.87 3.13,-7 7,-7s7,3.13 7,7v1h-4v8h4c1.1,0 2,-0.9 2,-2v-7c0,-4.97 -4.03,-9 -9,-9z"
            ).toNodes(),
            fill = SolidColor(Color.Black)
        )
    }.build()
}
private val LoopIcon: ImageVector by lazy {
    lucide("WatchSheetLoop", "m17 2 4 4-4 4", "M3 11v-1a4 4 0 0 1 4-4h14", "m7 22-4-4 4-4", "M21 13v1a4 4 0 0 1-4 4H3", "M11 10h1v4")
}
private val AmbientIcon: ImageVector by lazy {
    lucide(
        "WatchSheetAmbient",
        "M7 7h10a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z",
        "M12 2v2", "M12 20v2", "M3 12h.01", "M21 12h.01"
    )
}
private val AudioLinesIcon: ImageVector by lazy {
    lucide("WatchSheetAudioLines", "M2 10v3", "M6 6v11", "M10 3v18", "M14 8v7", "M18 5v13", "M22 10v3")
}
private val SleepIcon: ImageVector by lazy { lucide("WatchSheetSleep", "M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z") }

private val SHEET_SIDE_MARGIN = 12.dp

internal fun pitchShort(pitch: Float) = if (pitch == 1f) tr(TextKey.Normal) else "%.3f".format(Locale.US, pitch).trimEnd('0').trimEnd('.')

private fun speedShort(speed: Float) = speed.toString().removeSuffix(".0") + "x"

private class SheetEntry(
    val icon: ImageVector,
    val label: String,
    val value: String? = null,
    val chevron: Boolean = false,
    val toggle: Boolean? = null,
    val iconSize: Dp = 26.dp,
    val onClick: () -> Unit
)

private class SheetChoice(val label: String, val selected: Boolean, val onPick: () -> Unit)

@Composable
internal fun WatchSettingsSheet(
    pb: WatchPlayback,
    tracks: List<CaptionTrack>,
    page: WatchSheetPage,
    onPage: (WatchSheetPage) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { if (page == WatchSheetPage.Main) onClose() else onPage(parentOf(page)) }
    WatchSheetShell(onClose, modifier) {
        val playing = pb.playingSide.takeIf { it > 0 }
        val auto = tr(TextKey.Automatic) + (playing?.let { " (${it}p)" } ?: "")
        val activeTrack = activeCaption(tracks)
        val qualities = ShortsPlayback.qualities(pb.video.id)
        val audios = ShortsPlayback.audioChoices(pb.video.id)
        val pickedAudio = audios.firstOrNull { it.key == pb.playingAudio() }
            ?: audios.firstOrNull { it.key == pb.audioKey }
            ?: audios.firstOrNull()

        val entries: List<SheetEntry>? = when (page) {
            WatchSheetPage.Main -> listOfNotNull(
                SheetEntry(QualityIcon, tr(TextKey.Quality), pb.quality?.let { "${it}p" } ?: auto, chevron = true) { onPage(WatchSheetPage.Quality) },
                SheetEntry(SpeedIcon, tr(TextKey.PlaybackSpeed), speedShort(pb.speed), chevron = true) { onPage(WatchSheetPage.Speed) },
                SheetEntry(AudioLinesIcon, tr(TextKey.Equalizer), equalizerSummary(), chevron = true) { onPage(WatchSheetPage.Equalizer) },
                SheetEntry(AudioLinesIcon, tr(TextKey.VoiceChanger), pitchShort(WatchPrefs.pitch), chevron = true) { onPage(WatchSheetPage.Pitch) },
                SheetEntry(AudioLinesIcon, tr(TextKey.AudioVersion), pickedAudio?.label ?: tr(TextKey.Default), chevron = true) { onPage(WatchSheetPage.Audio) },
                SheetEntry(CaptionsIcon, tr(TextKey.Caption), activeTrack?.label) { onPage(WatchSheetPage.Captions) },
                SheetEntry(LockIcon, tr(TextKey.LockScreen), iconSize = 21.dp) { pb.locked = true; onClose() }.takeIf { WatchViewer.fullscreen },
                SheetEntry(OnTheGoIcon, tr(TextKey.OnTheGo)) { pb.updateOnTheGo(!pb.onTheGo); onClose() },
                SheetEntry(Lucide.Info, tr(TextKey.DetailedStatistics), toggle = PlayerStats.visible, onClick = PlayerStats::toggle)
                    .takeIf { PlayerStats.available },
                SheetEntry(Lucide.Settings, tr(TextKey.OtherOptions), chevron = true) { onPage(WatchSheetPage.More) }
            )
            WatchSheetPage.More -> listOf(
                SheetEntry(LoopIcon, tr(TextKey.LetTheVideoRepeat), toggle = pb.loop) { pb.setLooping(!pb.loop) },
                SheetEntry(AmbientIcon, tr(TextKey.AmbientMode), toggle = WatchPrefs.ambient) { WatchPrefs.updateAmbient(!WatchPrefs.ambient) },
                SheetEntry(AudioLinesIcon, tr(TextKey.StableVolume), toggle = WatchPrefs.stableVolume) { WatchPrefs.updateStableVolume(!WatchPrefs.stableVolume) },
                SheetEntry(IconFastForward, tr(TextKey.HoldToFastForward), toggle = WatchPrefs.holdFast) { WatchPrefs.updateHoldFast(!WatchPrefs.holdFast) },
                SheetEntry(SpeedIcon, tr(TextKey.FastForwardSpeedWhenHeld), speedShort(WatchPrefs.holdSpeed), chevron = true) { onPage(WatchSheetPage.HoldSpeed) },
                SheetEntry(IconFastForward, tr(TextKey.RewindStepWhenDoubleClicking), tr(TextKey.Text0Seconds2, WatchPrefs.seekSeconds), chevron = true) { onPage(WatchSheetPage.Seek) },
                SheetEntry(SleepIcon, tr(TextKey.SleepTimer), SleepTimer.label(SleepTimer.picked), chevron = true) { onPage(WatchSheetPage.Sleep) }
            )
            else -> null
        }

        var note: String? = null
        val choices: List<SheetChoice> = when (page) {
            WatchSheetPage.Quality -> {
                val chosen = pb.quality?.let { q -> qualities.minByOrNull { kotlin.math.abs(it - q) } }
                if (qualities.isEmpty()) note = tr(TextKey.ThisVideoHasOnlyOneQualityLevel)
                listOf(SheetChoice(auto, pb.quality == null) { pb.selectQuality(null); onClose() }) +
                    qualities.map { q -> SheetChoice("${q}p", chosen == q) { pb.selectQuality(q); onClose() } }
            }
            WatchSheetPage.Audio -> {
                if (audios.size < 2) note = tr(TextKey.ThisVideoOnlyHasAnAudioTrack)
                audios.mapIndexed { i, a -> SheetChoice(a.label, pickedAudio?.key == a.key) { pb.selectAudio(if (i == 0) null else a.key); onClose() } }
            }
            WatchSheetPage.Captions -> {
                if (tracks.isEmpty()) note = tr(TextKey.ThisVideoHasNoSubtitles)
                listOf(SheetChoice(tr(TextKey.TurnOff), activeTrack == null) { WatchPrefs.setCaption(null); onClose() }) +
                    tracks.map { t -> SheetChoice(t.label, activeTrack?.key == t.key) { WatchPrefs.setCaption(t.key); onClose() } }
            }
            WatchSheetPage.Sleep -> SleepTimer.PRESETS.map { m ->
                SheetChoice(SleepTimer.label(m), SleepTimer.picked == m) { SleepTimer.set(m); onClose() }
            }
            WatchSheetPage.Seek -> WatchPrefs.SEEK_STEPS.map { s ->
                SheetChoice(tr(TextKey.Text0Seconds4, s), WatchPrefs.seekSeconds == s) { WatchPrefs.updateSeekSeconds(s); onClose() }
            }
            else -> emptyList()
        }

        if (page == WatchSheetPage.Speed) {
            SpeedPicker(pb.speed) { pb.selectSpeed(it) }
        } else if (page == WatchSheetPage.Equalizer) {
            SheetHeader(page.title) { onPage(parentOf(page)) }
            EqualizerPanel()
        } else if (page == WatchSheetPage.Pitch) {
            SheetHeader(page.title) { onPage(parentOf(page)) }
            PitchPicker(WatchPrefs.pitch) { pb.selectPitch(it) }
        } else if (page == WatchSheetPage.HoldSpeed) {
            SheetHeader(page.title) { onPage(parentOf(page)) }
            SpeedPicker(WatchPrefs.holdSpeed, min = 1f) { WatchPrefs.updateHoldSpeed(it) }
        } else {
            if (page != WatchSheetPage.Main) SheetHeader(page.title) { onPage(parentOf(page)) }
            SheetList(entries, choices, note)
        }
    }
}

@Composable
internal fun WatchMoreSheet(onPip: () -> Unit, onSave: () -> Unit, onDownload: () -> Unit, onClose: () -> Unit) {
    BackHandler { onClose() }
    WatchSheetShell(onClose) {
        val entries = listOf(
            SheetEntry(PipIcon, tr(TextKey.PictureWithinPicture)) { onClose(); onPip() },
            SheetEntry(BookmarkOutline, tr(TextKey.Save)) { onClose(); onSave() },
            SheetEntry(Lucide.Download, tr(TextKey.Download)) { onClose(); onDownload() }
        )
        SheetList(entries, emptyList(), null)
    }
}

@Composable
private fun WatchSheetShell(onClose: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    var dy by remember { mutableFloatStateOf(0f) }
    val closeAt = with(LocalDensity.current) { 110.dp.toPx() }
    val flingAt = with(LocalDensity.current) { 1_200.dp.toPx() }
    suspend fun settle(velocity: Float) {
        if (dy > closeAt || velocity > flingAt) {
            animate(dy, dy + 1_200f, animationSpec = tween(160)) { v, _ -> dy = v }
            onClose()
        } else {
            animate(dy, 0f, animationSpec = tween(180)) { v, _ -> dy = v }
        }
    }
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0x99000000))
                .clickable(interactionSource = remember2(), indication = null) { onClose() }
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = SHEET_SIDE_MARGIN, end = SHEET_SIDE_MARGIN, bottom = 4.dp)
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .offset { IntOffset(0, dy.toInt().coerceAtLeast(0)) }
                .heightIn(max = 520.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(NanColors.Popup)
                .clickable(interactionSource = remember2(), indication = null) { }
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .draggable(
                        state = rememberDraggableState { delta -> dy = (dy + delta).coerceAtLeast(0f) },
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity -> settle(velocity) }
                    )
                    .padding(top = 12.dp, bottom = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(NanColors.Text.copy(alpha = 102f / 255f)))
            }
            content()
        }
    }
}

@Composable
private fun SheetList(entries: List<SheetEntry>?, choices: List<SheetChoice>, note: String?) {
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 6.dp)) {
        if (entries != null) items(entries) { SheetRow(it) } else {
            items(choices) { SheetChoiceRow(it) }
            note?.let { n -> item { Text(n, fontSize = 14.sp, color = NanColors.TextSecondary, modifier = Modifier.padding(20.dp)) } }
        }
    }
}

private const val SPEED_MIN = 0.25f
private const val SPEED_MAX = 5f
private const val SPEED_STEP = 0.25f

@Composable
private fun SpeedPicker(speed: Float, min: Float = SPEED_MIN, onSpeed: (Float) -> Unit) {
    fun set(v: Float) {
        val snapped = (Math.round(v / SPEED_STEP) * SPEED_STEP).coerceIn(min, SPEED_MAX)
        if (snapped != speed) onSpeed(snapped)
    }
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
        Text(
            "%.2fx".format(Locale.US, speed),
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = NanColors.Text,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            SpeedRound(Lucide.Minus) { set(speed - SPEED_STEP) }
            NanSlider(speed, { set(it) }, Modifier.weight(1f).padding(horizontal = 12.dp), valueRange = min..SPEED_MAX)
            SpeedRound(Lucide.Plus) { set(speed + SPEED_STEP) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (v in 1..5) {
                val on = speed == v.toFloat()
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp))
                            .background(if (on) NanColors.Text else NanColors.adaptive(Color(0xFF3A3A3A), Color(0xFFE8E8E8)))
                            .clickable { set(v.toFloat()) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$v", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (on) NanColors.OnSolid else NanColors.Text)
                    }
                    if (v == 1) Text(tr(TextKey.Normal), fontSize = 12.sp, color = NanColors.Text, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

@Composable
internal fun PitchPicker(pitch: Float, onPitch: (Float) -> Unit) {
    fun set(v: Float) {
        val snapped = (Math.round(v / WatchPrefs.PITCH_STEP) * WatchPrefs.PITCH_STEP).coerceIn(WatchPrefs.PITCH_MIN, WatchPrefs.PITCH_MAX)
        if (snapped != pitch) onPitch(snapped)
    }
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
        Text(
            if (pitch == 1f) tr(TextKey.Normal) else "%.3f".format(Locale.US, pitch).trimEnd('0').trimEnd('.'),
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = NanColors.Text,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            SpeedRound(Lucide.Minus) { set(pitch - WatchPrefs.PITCH_STEP) }
            NanSlider(pitch, { set(it) }, Modifier.weight(1f).padding(horizontal = 12.dp), valueRange = WatchPrefs.PITCH_MIN..WatchPrefs.PITCH_MAX)
            SpeedRound(Lucide.Plus) { set(pitch + WatchPrefs.PITCH_STEP) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, v) in listOf("0.5" to 0.5f, "0.75" to 0.75f, tr(TextKey.Normal) to 1f, "1.25" to 1.25f, "1.5" to 1.5f)) {
                val on = pitch == v
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp))
                        .background(if (on) NanColors.Text else NanColors.adaptive(Color(0xFF3A3A3A), Color(0xFFE8E8E8)))
                        .clickable { set(v) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, color = if (on) NanColors.OnSolid else NanColors.Text)
                }
            }
        }
    }
}

@Composable
private fun SpeedRound(icon: ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(NanColors.adaptive(Color(0xFF3A3A3A), Color(0xFFE8E8E8))).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint = NanColors.Text)
    }
}

internal fun activeCaption(tracks: List<CaptionTrack>): CaptionTrack? {
    val key = WatchPrefs.captionKey ?: return null
    return ShortsCaptions.pick(tracks, key) ?: ShortsCaptions.defaultTrack(tracks)
}

@Composable
private fun remember2() = remember { MutableInteractionSource() }

@Composable
private fun SheetRow(entry: SheetEntry) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = entry.onClick).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            Icon(entry.icon, null, Modifier.size(entry.iconSize), tint = NanColors.Text)
        }
        Spacer(Modifier.width(10.dp))
        Text(entry.label, fontSize = 15.5.sp, color = NanColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (entry.value != null) {
            Spacer(Modifier.width(12.dp))
            Text(entry.value, fontSize = 13.5.sp, color = NanColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 170.dp))
        }
        if (entry.toggle != null) {
            Spacer(Modifier.width(12.dp))
            Box(Modifier.padding(end = 6.dp)) { SheetSwitch(entry.toggle, entry.onClick) }
        }
        if (entry.chevron) {
            Icon(Lucide.ChevronRight, null, Modifier.size(17.dp), tint = NanColors.TextSecondary)
        }
    }
}

@Composable
private fun SheetSwitch(checked: Boolean, onToggle: () -> Unit) {
    val t by animateFloatAsState(if (checked) 1f else 0f, tween(150), label = "sheetSwitch")
    Box(
        Modifier.size(37.dp, 22.dp).clip(RoundedCornerShape(11.dp))
            .background(lerp(NanColors.adaptive(Color(0xFF7A7A7A), Color(0xFF8A8A8A)), NanColors.adaptive(Color(0xFFE6E6E6), Color(0xFF606060)), t))
            .toggleable(value = checked, role = Role.Switch, interactionSource = remember2(), indication = null) { onToggle() }
    ) {
        Box(Modifier.align(Alignment.CenterStart).offset(x = 2.dp + 15.dp * t).size(18.dp).clip(CircleShape).background(NanColors.Surface))
    }
}

@Composable
private fun SheetHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(Lucide.ArrowLeft, null, Modifier.size(24.dp), tint = NanColors.Text)
        }
        Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = NanColors.Text)
    }
}

@Composable
private fun SheetChoiceRow(choice: SheetChoice) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = choice.onPick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (choice.selected) Icon(Lucide.Check, null, Modifier.size(22.dp), tint = NanColors.Text)
        }
        Spacer(Modifier.width(20.dp))
        Text(choice.label, fontSize = 15.5.sp, color = NanColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
