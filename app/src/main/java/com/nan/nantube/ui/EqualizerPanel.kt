package com.nan.nantube.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCw
import com.nan.nantube.data.AudioEq
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt

internal fun equalizerSummary(): String = when {
    !AudioEq.enabled -> tr(TextKey.TurnOff)
    AudioEq.preset >= 0 && AudioEq.presetName.isNotEmpty() -> AudioEq.presetName
    else -> tr(TextKey.EqCustom)
}

private fun frequencyLabel(millihertz: Int): String {
    val hz = millihertz / 1000f
    return if (hz >= 1000) "${java.text.DecimalFormat("0.#").format(hz / 1000f)} kHz" else "${hz.roundToInt()} Hz"
}

private fun levelLabel(millibels: Int) = String.format(Locale.getDefault(), "%+.1f dB", millibels / 100f)

/** Bộ chỉnh âm: công tắc, tinh chỉnh tai nghe (AutoEq), preset của thiết bị và các dải tần. Dùng chung cho video và short. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.EqualizerPanel() {
    val context = LocalContext.current
    remember { AudioEq.ensure(context) }
    var picker by remember { mutableStateOf(false) }
    if (picker) {
        HeadphonePicker { picker = false }
        return
    }
    var bands by remember { mutableStateOf(AudioEq.bands(context)) }
    fun refresh() { bands = AudioEq.bands(context) }

    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
        NanSwitchRow(tr(TextKey.UseEqualizer), null, AudioEq.enabled) { AudioEq.updateEnabled(it); refresh() }

        Row(
            Modifier.fillMaxWidth().clickable { picker = true }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr(TextKey.HeadphoneTuning), fontSize = 16.sp, color = NanColors.Text)
                Text(
                    AudioEq.headphone.ifEmpty { tr(TextKey.HeadphoneTuningOff) },
                    fontSize = 13.sp, color = NanColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(Lucide.ChevronRight, null, Modifier.size(20.dp), tint = NanColors.TextSecondary)
        }

        val b = bands
        if (b == null) {
            Text(tr(TextKey.EqUnavailable), fontSize = 14.sp, color = NanColors.TextSecondary, modifier = Modifier.padding(16.dp))
            return@Column
        }

        val presetIndex = AudioEq.preset.takeIf { it in b.presets.indices } ?: AudioEq.CUSTOM
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            b.presets.forEachIndexed { i, name ->
                EqChip(name, presetIndex == i) { AudioEq.setPreset(i, name); refresh() }
            }
            EqChip(tr(TextKey.EqCustom), presetIndex == AudioEq.CUSTOM) {
                AudioEq.setCustomLevels(b.levels.copyOf()); refresh()
            }
        }

        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(TextKey.EqBands), fontSize = 16.sp, fontWeight = FontWeight.Medium, color = NanColors.Text, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable { AudioEq.toggleVertical() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Lucide.RotateCw, tr(TextKey.EqToggleLayout), Modifier.size(22.dp).graphicsLayer { rotationZ = if (AudioEq.vertical) 90f else 0f }, tint = NanColors.Text)
            }
        }

        val levels = remember(b) { mutableStateListOf<Int>().apply { addAll(b.levels.map { it.toInt() }) } }
        fun change(index: Int, value: Float) {
            levels[index] = value.roundToInt().coerceIn(b.minLevel, b.maxLevel)
            AudioEq.setCustomLevels(ShortArray(levels.size) { levels[it].toShort() })
        }

        if (AudioEq.vertical) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                for (i in levels.indices) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(levelLabel(levels[i]), fontSize = 11.sp, color = NanColors.TextSecondary, maxLines = 1)
                        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                            NanSlider(
                                levels[i].toFloat(), { change(i, it) },
                                Modifier.requiredWidth(200.dp).graphicsLayer { rotationZ = -90f },
                                valueRange = b.minLevel.toFloat()..b.maxLevel.toFloat()
                            )
                        }
                        Text(frequencyLabel(b.frequencies[i]), fontSize = 12.sp, color = NanColors.Text, maxLines = 1)
                    }
                }
            }
        } else {
            for (i in levels.indices) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(frequencyLabel(b.frequencies[i]), fontSize = 14.sp, color = NanColors.Text, modifier = Modifier.weight(1f))
                        Text(levelLabel(levels[i]), fontSize = 13.sp, color = NanColors.TextSecondary)
                    }
                    NanSlider(
                        levels[i].toFloat(), { change(i, it) },
                        Modifier.fillMaxWidth(),
                        valueRange = b.minLevel.toFloat()..b.maxLevel.toFloat()
                    )
                }
            }
        }

        Text(
            tr(TextKey.EqReset),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = NanColors.Text,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().clickable {
                AudioEq.setCustomLevels(ShortArray(b.levels.size)); refresh()
            }.padding(horizontal = 20.dp, vertical = 14.dp)
        )
    }
}

@Composable
private fun EqChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) NanColors.Solid else NanColors.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, color = if (selected) NanColors.OnSolid else NanColors.Text)
    }
}

private class HeadphoneEntry(val name: String, val path: String, val source: String) {
    val search = "$name $source".lowercase(Locale.ROOT)
}

private const val AUTOEQ_BASE = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results/"
private const val INDEX_MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000
private val INDEX_LINE = Regex("^- \\[(.+)]\\(\\./(.+)\\) by (.+)$", RegexOption.MULTILINE)

private fun fetchText(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.connectTimeout = 15_000
    connection.readTimeout = 30_000
    try {
        if (connection.responseCode != HttpURLConnection.HTTP_OK) throw java.io.IOException("HTTP ${connection.responseCode}")
        return connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
    } finally {
        connection.disconnect()
    }
}

/** Chỉ mục AutoEq (~9k tai nghe, ~850 KB) lưu 2 tuần; tải lỗi thì dùng bản cũ. */
private fun loadHeadphoneIndex(context: Context): List<HeadphoneEntry> {
    val file = File(context.filesDir, "autoeq_index.md")
    var text: String? = null
    if (!file.exists() || System.currentTimeMillis() - file.lastModified() > INDEX_MAX_AGE_MS) {
        text = runCatching { fetchText(AUTOEQ_BASE + "INDEX.md").also { file.writeText(it) } }.getOrNull()
    }
    if (text == null && file.exists()) text = runCatching { file.readText() }.getOrNull()
    return text?.let { t -> INDEX_LINE.findAll(t).map { HeadphoneEntry(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }.toList() }.orEmpty()
}

@Composable
private fun ColumnScope.HeadphonePicker(onClose: () -> Unit) {
    BackHandler { onClose() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var all by remember { mutableStateOf<List<HeadphoneEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(tr(TextKey.EqLoadingHeadphones)) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val entries = withContext(Dispatchers.IO) { loadHeadphoneIndex(context) }
        all = entries
        status = if (entries.isEmpty()) tr(TextKey.EqHeadphoneFailed) else null
    }

    val words = query.lowercase(Locale.ROOT).trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val shown = remember(all, query) {
        all.orEmpty().asSequence().filter { e -> words.all { e.search.contains(it) } }.take(300).toList()
    }

    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
            Icon(Lucide.ArrowLeft, null, Modifier.size(24.dp), tint = NanColors.Text)
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(tr(TextKey.HeadphoneTuning), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = NanColors.Text)
            Text("AutoEq · github.com/jaakkopasanen/AutoEq", fontSize = 12.sp, color = NanColors.TextSecondary)
        }
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(10.dp))
            .background(NanColors.Surface).padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        if (query.isEmpty()) Text(tr(TextKey.EqSearchHeadphone), fontSize = 15.sp, color = NanColors.TextSecondary)
        BasicTextField(
            query, { query = it }, singleLine = true,
            textStyle = TextStyle(color = NanColors.Text, fontSize = 15.sp),
            cursorBrush = SolidColor(NanColors.Text),
            modifier = Modifier.fillMaxWidth()
        )
    }
    status?.let { Text(it, fontSize = 14.sp, color = NanColors.TextSecondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }

    LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
        if (AudioEq.headphone.isNotEmpty() && words.isEmpty()) item {
            Text(
                tr(TextKey.EqHeadphoneOff), fontSize = 16.sp, color = NanColors.Blue,
                modifier = Modifier.fillMaxWidth().clickable { AudioEq.clearHeadphone(context); onClose() }.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
        items(shown) { e ->
            Column(
                Modifier.fillMaxWidth().clickable(enabled = !busy) {
                    busy = true
                    status = tr(TextKey.EqFetching, e.name)
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                val file = e.path.substringAfterLast('/')
                                AudioEq.setHeadphone(context.applicationContext, e.name, fetchText("$AUTOEQ_BASE${e.path}/$file%20ParametricEQ.txt"))
                            }.getOrDefault(false)
                        }
                        busy = false
                        if (ok) {
                            Toast.makeText(context, tr(TextKey.EqHeadphoneApplied, e.name), Toast.LENGTH_SHORT).show()
                            onClose()
                        } else status = tr(TextKey.EqHeadphoneFailed)
                    }
                }.padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(e.name, fontSize = 16.sp, color = NanColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tr(TextKey.EqHeadphoneBy, e.source), fontSize = 13.sp, color = NanColors.TextSecondary, maxLines = 1)
            }
        }
    }
}
