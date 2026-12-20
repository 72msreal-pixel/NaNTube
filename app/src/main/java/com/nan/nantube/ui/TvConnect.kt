package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nan.nantube.data.TvPlayback
import com.nan.nantube.data.TvStore
import com.nan.nantube.data.VideoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val FieldBlue @Composable @ReadOnlyComposable get() = NanColors.adaptive(Color(0xFF8AB4F8), Color(0xFF065FD4))

object TvScreen {
    var open by mutableStateOf(false)
        private set
    var video by mutableStateOf<VideoItem?>(null)
        private set

    fun show(video: VideoItem? = null) {
        this.video = video
        open = true
    }

    fun close() {
        open = false
        video = null
    }
}

@Composable
fun TvConnectScreen() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val video = TvScreen.video
    val paired = TvStore.paired
    var useCode by remember { mutableStateOf(paired == null) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val ready = !busy && (!useCode || code.length == 12)

    BackHandler { if (!busy) TvScreen.close() }

    fun launchTv(block: suspend () -> Unit, done: String) {
        busy = true
        error = null
        scope.launch {
            try {
                block()
                Toast.makeText(context, done, Toast.LENGTH_SHORT).show()
                TvScreen.close()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.shortMessage ?: tr(TextKey.CannotConnectToTvCheckTheTv)
            } finally {
                busy = false
            }
        }
    }

    fun submit() {
        if (!ready) return
        if (useCode) {
            launchTv({
                val tv = TvPlayback.pair(code)
                TvStore.save(tv)
                if (video != null) TvPlayback.playOn(tv, video.id)
            }, if (video != null) tr(TextKey.TheBroadcastCommandHasBeenSentTo) else tr(TextKey.ConnectedTo0, TvStore.paired?.name ?: "TV"))
        } else if (video != null && paired != null) {
            launchTv({ TvPlayback.playOn(paired, video.id) }, tr(TextKey.TheBroadcastCommandHasBeenSentTo))
        }
    }

    Column(Modifier.overlayScreen()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(enabled = !busy) { TvScreen.close() },
                contentAlignment = Alignment.Center
            ) { Icon(IconArrowLeft, tr(TextKey.ComeBack), Modifier.size(24.dp)) }
            Text(
                if (video != null) tr(TextKey.PlayOnAnotherDevice) else tr(TextKey.AddDevice),
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 20.dp)
            )
        }

        Column(
            Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!useCode && paired != null) {
                Text(
                    if (video != null) tr(TextKey.PlayThisVideoOn0, paired.name) else tr(TextKey.ConnectingTo0, paired.name),
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
                Spacer(Modifier.height(20.dp))
                if (video != null) {
                    PillButton(if (busy) tr(TextKey.Sending) else tr(TextKey.Play), enabled = ready) { submit() }
                    Text(
                        tr(TextKey.UseAnotherTvCode),
                        fontSize = 15.sp,
                        color = NanColors.Blue,
                        modifier = Modifier.padding(top = 12.dp).clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !busy) { useCode = true; error = null }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                } else {
                    PillButton(tr(TextKey.Disconnect), enabled = true) {
                        TvStore.clear()
                        TvScreen.close()
                    }
                }
            } else {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.filter { ch -> ch in '0'..'9' }.take(12) },
                    label = { Text(tr(TextKey.EnterTvCode)) },
                    singleLine = true,
                    enabled = !busy,
                    textStyle = TextStyle(fontSize = 18.sp, color = NanColors.Text),
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FieldBlue,
                        unfocusedBorderColor = NanColors.Divider,
                        focusedLabelColor = FieldBlue,
                        unfocusedLabelColor = NanColors.TextSecondary,
                        cursorColor = FieldBlue
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth(0.5f).focusRequester(focus)
                )
                Spacer(Modifier.height(20.dp))
                PillButton(
                    if (busy) tr(TextKey.Connecting) else if (video != null) tr(TextKey.Play) else tr(TextKey.More),
                    enabled = ready
                ) { submit() }
            }
            error?.let {
                Text(
                    it,
                    fontSize = 13.sp,
                    color = NanColors.TextSoft,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 12.dp)
                )
            }
        }

        if (useCode || paired == null) {
            HorizontalDivider(color = NanColors.Surface)
            Column(Modifier.padding(horizontal = 16.dp, vertical = 20.dp)) {
                Text(tr(TextKey.HowToGetTvCode), fontSize = 18.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(16.dp))
                val textColor = NanColors.Text
                val style = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, color = NanColors.TextSoft)
                Text(tr(TextKey.Text1OpenTheYoutubeAppOnTv), style = style)
                Text(tr(TextKey.Text2GoToSettings), style = style)
                Text(
                    buildAnnotatedString {
                        append(tr(TextKey.Text3ScrollDownToTheSection))
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = textColor)) { append(tr(TextKey.LinkByTvCode)) }
                        append(tr(TextKey.ABlueTvCodeWillAppearOn))
                    },
                    style = style
                )
                Text(tr(TextKey.Text4EnterThatCodeInTheBox), style = style)
            }
        } else {
            HorizontalDivider(color = NanColors.Surface)
        }
    }
}

@Composable
private fun PillButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(44.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) NanColors.Blue else NanColors.Divider)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (enabled) NanColors.OnSolid else Color(0xFF777777))
    }
}
