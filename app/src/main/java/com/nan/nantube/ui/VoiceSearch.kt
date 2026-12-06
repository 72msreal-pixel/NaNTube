package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nan.nantube.data.withSpeechLanguage
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Settings

private val TOGGLE_HEIGHT = 36.dp
private val TOGGLE_PAD_H = 12.dp
private val TOGGLE_ICON = 16.dp
private val TOGGLE_TEXT = 14.sp

private val MIC_SIZE = 80.dp
private val MIC_AREA = 180.dp
private val MIC_BOTTOM = 75.dp

@Composable
fun VoiceSearchOverlay(onResult: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var heard by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var level by remember { mutableStateOf(0f) }

    val recognizer = remember { SpeechRecognizer.createSpeechRecognizer(context) }
    val intent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            .withSpeechLanguage()
    }

    fun start() {
        heard = ""
        message = null
        level = 0f
        listening = true
        try {
            recognizer.startListening(intent)
        } catch (_: Exception) {
            listening = false
            message = tr(TextKey.TheVoiceRecognitionFeatureCannotBeEnabled)
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else message = tr(TextKey.PleaseGrantMicrophonePermissionToNantubeTo)
    }

    DisposableEffect(recognizer) {
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { level = 0f }
            override fun onError(error: Int) {
                listening = false
                level = 0f
                message = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                        tr(TextKey.DidnTHearAnythingTapTheMicrophone)
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        tr(TextKey.NoNetworkConnectionTapTheMicrophoneTo)
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        tr(TextKey.PleaseGrantMicrophonePermissionToNantubeTo)
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> tr(TextKey.TheVoiceReceiverIsBusyTapThe)
                    else -> tr(TextKey.HavenTReceivedVoiceYetTapThe)
                }
            }
            override fun onResults(results: Bundle?) {
                listening = false
                level = 0f
                val said = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (said.isNullOrBlank()) message = tr(TextKey.DidnTHearAnythingTapTheMicrophone) else onResult(said)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    ?.takeIf { it.isNotBlank() }?.let { heard = it }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose {
            try {
                recognizer.cancel()
            } catch (_: Exception) {
            }
            recognizer.destroy()
        }
    }

    fun startWithPermission() {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(Unit) { startWithPermission() }
    BackHandler(onBack = onClose)

    val voice by animateFloatAsState(level, tween(150, easing = LinearOutSlowInEasing), label = "voice")
    val ripple by rememberInfiniteTransition(label = "ripple")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Restart), label = "ripple")

    Box(
        Modifier
            .overlayScreen()
            .navigationBarsPadding()
    ) {
        Box(Modifier.fillMaxWidth().height(64.dp)) {
            Box(
                Modifier.align(Alignment.CenterStart).padding(start = 8.dp).size(48.dp).clip(CircleShape).clickable(onClick = onClose),
                contentAlignment = Alignment.Center
            ) { Icon(IconClose, tr(TextKey.Close), Modifier.size(26.dp)) }

            Row(
                Modifier.align(Alignment.Center).height(TOGGLE_HEIGHT)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(NanColors.adaptive(Color(0xFF2B2B2B), Color(0xFFEFEFEF))),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.height(TOGGLE_HEIGHT).clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                        .background(NanColors.Solid).padding(horizontal = TOGGLE_PAD_H),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(IconMic, null, Modifier.size(TOGGLE_ICON), tint = NanColors.OnSolid)
                    Spacer(Modifier.width(5.dp))
                    Text(tr(TextKey.Voice), color = NanColors.OnSolid, fontSize = TOGGLE_TEXT, fontWeight = FontWeight.Medium)
                }
                Row(
                    Modifier.height(TOGGLE_HEIGHT).clickable {
                        Toast.makeText(context, tr(TextKey.NantubeDoesNotYetSupportSongRecognition), Toast.LENGTH_SHORT).show()
                    }.padding(horizontal = TOGGLE_PAD_H),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SoundBars(Modifier.size(TOGGLE_ICON))
                    Spacer(Modifier.width(5.dp))
                    Text("Bài hát", fontSize = TOGGLE_TEXT, fontWeight = FontWeight.Medium)
                }
            }

            Box(
                Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(48.dp).clip(CircleShape).clickable {
                    try {
                        context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                        Toast.makeText(context, tr(TextKey.TheDeviceCannotOpenTheVoiceSettings), Toast.LENGTH_SHORT).show()
                    }
                },
                contentAlignment = Alignment.Center
            ) { Icon(Lucide.Settings, tr(TextKey.VoiceSettings), Modifier.size(26.dp)) }
        }

        val shown = heard.ifBlank { message ?: if (listening) tr(TextKey.Listening) else "" }
        Text(
            shown,
            fontSize = 28.sp,
            lineHeight = 36.sp,
            color = if (heard.isBlank() && message != null) NanColors.TextSoft else NanColors.Text,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 20.dp, end = 20.dp, top = 150.dp)
        )

        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = MIC_BOTTOM).size(MIC_AREA),
            contentAlignment = Alignment.Center
        ) {
            if (listening) {
                val colors = NanColors
                Canvas(Modifier.fillMaxSize()) {
                    val c = center
                    val r0 = MIC_SIZE.toPx() / 2f
                    if (voice > 0.04f) drawCircle(colors.adaptive(Color(0xFF2C2B2B), Color(0xFFE7E7E7)), r0 * (1f + 1.2f * voice), c)
                    val quiet = 1f - (voice / 0.25f).coerceIn(0f, 1f)
                    if (quiet > 0f) {
                        val e = LinearOutSlowInEasing.transform(ripple)
                        drawCircle(
                            colors.Text.copy(alpha = (0.4f * (1f - ripple) + 0.04f) * quiet),
                            r0 * (1.05f + 1.1f * e), c, style = Stroke(1.dp.toPx())
                        )
                    }
                }
            }
            Box(
                Modifier.size(MIC_SIZE).clip(CircleShape)
                    .background(if (listening) Color(0xFFE5003A) else NanColors.Surface)
                    .clickable { if (listening) recognizer.stopListening() else startWithPermission() },
                contentAlignment = Alignment.Center
            ) { Icon(IconMic, tr(TextKey.Microphone), Modifier.size(36.dp), tint = if (listening) Color.White else NanColors.Text) }
        }

        VoiceFace(Modifier.align(Alignment.BottomEnd).padding(end = 26.dp, bottom = 114.dp))
    }
}

@Composable
private fun SoundBars(modifier: Modifier) {
    val tint = NanColors.Text
    Canvas(modifier) {
        val heights = listOf(0.3f, 0.65f, 1f, 0.55f, 0.25f)
        val gap = size.width / heights.size
        val stroke = size.width * 0.11f
        heights.forEachIndexed { i, h ->
            val x = gap * (i + 0.5f)
            val half = size.height * h / 2f
            drawLine(tint, Offset(x, size.height / 2f - half), Offset(x, size.height / 2f + half), stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun VoiceFace(modifier: Modifier) {
    val gray = NanColors.adaptive(Color(0xFF8E8E8E), Color(0xFF737373))
    Canvas(modifier.size(width = 90.dp, height = 102.dp)) {
        val w = size.width
        val h = size.height
        val line = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        drawPath(
            Path().apply {
                moveTo(w * 0.02f, h * 0.18f)
                lineTo(w * 0.02f, h * 0.45f)
                cubicTo(w * 0.02f, h * 0.80f, w * 0.30f, h * 0.99f, w * 0.64f, h * 0.99f)
            },
            gray, style = line
        )
        drawCircle(gray, 3.6.dp.toPx(), Offset(w * 0.22f, h * 0.32f))
        drawCircle(gray, 3.6.dp.toPx(), Offset(w * 0.88f, h * 0.24f))
        drawArc(gray, 200f, 140f, false, Offset(w * 0.08f, h * 0.06f), Size(w * 0.28f, h * 0.2f), style = line)
        drawArc(gray, 200f, 140f, false, Offset(w * 0.72f, h * 0.0f), Size(w * 0.28f, h * 0.17f), style = line)
        drawPath(
            Path().apply {
                moveTo(w * 0.50f, h * 0.38f)
                lineTo(w * 0.44f, h * 0.56f)
                lineTo(w * 0.52f, h * 0.56f)
            },
            gray, style = line
        )
        drawArc(gray, 20f, 120f, false, Offset(w * 0.40f, h * 0.60f), Size(w * 0.34f, h * 0.14f), style = line)
    }
}
