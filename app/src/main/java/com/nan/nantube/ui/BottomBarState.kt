package com.nan.nantube.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object BottomBarState {
    var hidden by mutableStateOf(false)
        private set

    @Composable
    fun HideWhileShown() {
        DisposableEffect(Unit) {
            hidden = true
            onDispose { hidden = false }
        }
    }
}
