package com.nan.nantube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

fun Modifier.blockTouchThrough(): Modifier = pointerInput(Unit) { detectTapGestures { } }

@Composable
fun Modifier.overlayScreen(): Modifier =
    fillMaxSize().background(NanColors.Background).blockTouchThrough().statusBarsPadding()
