package com.nan.nantube.ui

import com.nan.nantube.data.WatchPrefs
import com.nan.nantube.ui.general.PlayerStats
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Settings
import com.nan.nantube.data.AudioChoice
import com.nan.nantube.data.CaptionTrack
import com.nan.nantube.data.ShortsCaptions

object ShortsChrome {
    var menuRequest by mutableStateOf(false)

    var clean by mutableStateOf(false)

    var captionKey by mutableStateOf<String?>(null)

    fun reset() {
        menuRequest = false
        clean = false
    }
}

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

internal val PipIcon: ImageVector by lazy {
    lucide(
        "ShortsPip",
        "M21 9V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v10c0 1.1.9 2 2 2h4",
        "M14 13h6a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2h-6a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2z"
    )
}

private val DescriptionIcon: ImageVector by lazy { lucide("ShortsDescription", "M21 6H3", "M15 12H3", "M17 18H3") }
private val CleanScreenIcon: ImageVector by lazy { lucide("ShortsClean", "M15 3h6v6", "M9 21H3v-6", "M21 3l-7 7", "M3 21l7-7") }
private val RestoreScreenIcon: ImageVector by lazy { lucide("ShortsRestore", "M4 14h6v6", "M20 10h-6V4", "M14 10l7-7", "M3 21l7-7") }
private val CaptionsIcon: ImageVector by lazy {
    lucide(
        "ShortsCaptions",
        "M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z",
        "M10.5 10a2 2 0 1 0 0 4",
        "M16.5 10a2 2 0 1 0 0 4"
    )
}
private val TranscriptIcon: ImageVector by lazy {
    lucide("ShortsTranscript", "M3 6h.01", "M3 12h.01", "M3 18h.01", "M8 6h13", "M8 12h13", "M8 18h13")
}
private val AudioTrackIcon: ImageVector by lazy {
    lucide("ShortsAudioTrack", "M2 10v3", "M6 6v11", "M10 3v18", "M14 8v7", "M18 5v13", "M22 10v3")
}
private val SpeedIcon: ImageVector by lazy { lucide("ShortsSpeed", "m12 14 4-4", "M3.34 19a10 10 0 1 1 17.32 0") }
private val AutoScrollIcon: ImageVector by lazy { lucide("ShortsAutoScroll", "m7 6 5 5 5-5", "m7 13 5 5 5-5") }
private val NotInterestedIcon: ImageVector by lazy { lucide("ShortsNotInterested", "M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0z", "M4.9 4.9l14.2 14.2") }
private val DontRecommendIcon: ImageVector by lazy { lucide("ShortsDontRecommend", "M2 12a10 10 0 1 0 20 0a10 10 0 1 0-20 0z", "M15 9l-6 6", "M9 9l6 6") }

private enum class MenuPage(private val textKey: TextKey?) {
    Main(null),
    Quality(TextKey.Quality),
    Captions(TextKey.Caption),
    Audio(TextKey.AudioVersion),
    Speed(TextKey.PlaybackSpeed),
    Pitch(TextKey.VoiceChanger),
    Equalizer(TextKey.Equalizer);

    val title: String get() = textKey?.let { tr(it) } ?: ""
}

private fun MenuPage.parent() = MenuPage.Main

private class MenuEntry(
    val icon: ImageVector,
    val label: String,
    val value: String? = null,
    val chevron: Boolean = false,
    val onClick: () -> Unit
)

private class Choice(val label: String, val selected: Boolean, val onPick: () -> Unit)

private class SubPage(val choices: List<Choice>, val note: String? = null, val link: MenuEntry? = null)

private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

private fun speedLabel(speed: Float) = if (speed == 1f) tr(TextKey.Normal) else "${speed.toString().removeSuffix(".0")}x"

@Composable
fun ColumnScope.ShortsMenuContent(
    tracks: List<CaptionTrack>,
    qualities: List<Int>,
    playingQuality: Int?,
    audios: List<AudioChoice>,
    playingAudio: String?,
    onDescription: () -> Unit,
    onTranscript: () -> Unit,
    onClean: () -> Unit,
    onDownload: () -> Unit,
    onPip: () -> Unit,
    onNotInterested: () -> Unit,
    onDontRecommend: () -> Unit,
    onDismiss: () -> Unit
) {
    var page by remember { mutableStateOf(MenuPage.Main) }
    BackHandler { if (page == MenuPage.Main) onDismiss() else page = page.parent() }

    val auto = tr(TextKey.Automatic) + (playingQuality?.let { " (${it}p)" } ?: "")
    val selectedTrack = ShortsCaptions.pick(tracks, ShortsChrome.captionKey)
    val selectedAudio = audios.firstOrNull { it.key == playingAudio }
        ?: audios.firstOrNull { it.key == ShortsPool.audioKey }
        ?: audios.firstOrNull()

    val entries = listOfNotNull(
        MenuEntry(DescriptionIcon, tr(TextKey.DescriptionInformation), onClick = onDescription),
        MenuEntry(AudioTrackIcon, tr(TextKey.AudioVersion), selectedAudio?.label ?: tr(TextKey.Default), true) { page = MenuPage.Audio },
        MenuEntry(TranscriptIcon, tr(TextKey.Record), onClick = onTranscript),
        MenuEntry(CleanScreenIcon, tr(TextKey.CleanTheScreen), onClick = onClean),
        MenuEntry(CaptionsIcon, tr(TextKey.Caption), selectedTrack?.label ?: tr(TextKey.TurnOff), true) { page = MenuPage.Captions },
        MenuEntry(SpeedIcon, tr(TextKey.PlaybackSpeed), speedLabel(ShortsPool.speed), true) { page = MenuPage.Speed },
        MenuEntry(AudioTrackIcon, tr(TextKey.Equalizer), equalizerSummary(), true) { page = MenuPage.Equalizer },
        MenuEntry(AudioTrackIcon, tr(TextKey.VoiceChanger), pitchShort(WatchPrefs.pitch), true) { page = MenuPage.Pitch },
        MenuEntry(Lucide.Settings, tr(TextKey.Quality), ShortsPool.quality?.let { "${it}p" } ?: auto, true) { page = MenuPage.Quality },
        MenuEntry(AutoScrollIcon, tr(TextKey.AutomaticSwipe), if (ShortsPool.autoScroll) tr(TextKey.TurnOn) else tr(TextKey.TurnOff)) {
            ShortsPool.selectAutoScroll(!ShortsPool.autoScroll)
        },
        MenuEntry(Lucide.Info, tr(TextKey.DetailedStatistics), if (PlayerStats.visible) tr(TextKey.TurnOn) else tr(TextKey.TurnOff), onClick = PlayerStats::toggle)
            .takeIf { PlayerStats.available },
        MenuEntry(YtDownload, tr(TextKey.Download), onClick = onDownload),
        MenuEntry(PipIcon, tr(TextKey.PictureWithinPicture), onClick = onPip),
        MenuEntry(NotInterestedIcon, tr(TextKey.NotInterested), onClick = onNotInterested),
        MenuEntry(DontRecommendIcon, tr(TextKey.DoNotRecommendThisChannel), onClick = onDontRecommend)
    )

    val sub = when (page) {
        MenuPage.Main -> null
        MenuPage.Quality -> {
            val chosen = ShortsPool.quality?.let { q -> qualities.minByOrNull { kotlin.math.abs(it - q) } }
            SubPage(
                choices = listOf(Choice(auto, ShortsPool.quality == null) { ShortsPool.selectQuality(null); onDismiss() }) +
                    qualities.map { q -> Choice("${q}p", chosen == q) { ShortsPool.selectQuality(q); onDismiss() } },
                note = if (qualities.isEmpty()) tr(TextKey.ThisVideoHasOnlyOneQualityLevel) else null
            )
        }
        MenuPage.Captions -> SubPage(
            choices = listOf(Choice(tr(TextKey.TurnOff), selectedTrack == null) { ShortsChrome.captionKey = null; onDismiss() }) +
                tracks.map { track -> Choice(track.label, selectedTrack?.key == track.key) { ShortsChrome.captionKey = track.key; onDismiss() } },
            note = if (tracks.isEmpty()) tr(TextKey.ThisVideoHasNoSubtitles) else null
        )
        MenuPage.Audio -> SubPage(
            choices = audios.mapIndexed { i, a -> Choice(a.label, selectedAudio?.key == a.key) { ShortsPool.selectAudio(if (i == 0) null else a.key); onDismiss() } },
            note = if (audios.size < 2) tr(TextKey.ThisVideoOnlyHasAnAudioTrack) else null
        )
        MenuPage.Pitch, MenuPage.Equalizer -> SubPage(emptyList())
        MenuPage.Speed -> SubPage(SPEEDS.map { speed -> Choice(speedLabel(speed), ShortsPool.speed == speed) { ShortsPool.selectSpeed(speed); onDismiss() } })
    }

    if (sub != null) SubHeader(page.title) { page = page.parent() }
    if (page == MenuPage.Equalizer) EqualizerPanel() else LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = WindowInsets.navigationBars.asPaddingValues()) {
        if (sub == null) {
            items(entries) { OptionRow(it) }
        } else if (page == MenuPage.Pitch) {
            item { PitchPicker(WatchPrefs.pitch) { ShortsPool.selectPitch(it) } }
        } else {
            items(sub.choices) { ChoiceRow(it) }
            sub.note?.let { note -> item { PanelNote(note) } }
            sub.link?.let { link -> item { OptionRow(link) } }
        }
    }
}

@Composable
private fun OptionRow(entry: MenuEntry) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = entry.onClick).padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(entry.icon, null, Modifier.size(24.dp), tint = NanColors.Text)
        Spacer(Modifier.width(20.dp))
        Text(entry.label, fontSize = 17.sp, color = NanColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (entry.value != null) {
            Spacer(Modifier.width(12.dp))
            Text(entry.value, fontSize = 15.sp, color = NanColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp))
        }
        if (entry.chevron) {
            Spacer(Modifier.width(8.dp))
            Icon(Lucide.ChevronRight, null, Modifier.size(20.dp), tint = NanColors.TextSecondary)
        }
    }
}

@Composable
private fun SubHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(Lucide.ArrowLeft, null, Modifier.size(24.dp), tint = NanColors.Text)
        }
        Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = NanColors.Text)
    }
}

@Composable
private fun ChoiceRow(choice: Choice) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = choice.onPick).padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (choice.selected) Icon(Lucide.Check, null, Modifier.size(22.dp), tint = NanColors.Text)
        }
        Spacer(Modifier.width(20.dp))
        Text(choice.label, fontSize = 17.sp, color = NanColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun CleanRestoreButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(48.dp).clip(CircleShape).background(Color(0x80303030)).plainClickable(onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(RestoreScreenIcon, null, Modifier.size(24.dp), tint = Color.White)
    }
}

@Composable
fun CaptionOverlay(text: String, modifier: Modifier = Modifier, small: Boolean = false) {
    Text(
        text,
        color = Color.White,
        fontSize = if (small) 10.sp else 15.sp,
        lineHeight = if (small) 13.sp else 20.sp,
        textAlign = TextAlign.Center,
        modifier = modifier.background(Color(0xB3000000), RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}
