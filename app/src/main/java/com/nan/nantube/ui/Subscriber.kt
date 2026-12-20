package com.nan.nantube.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.nan.nantube.data.Account
import com.nan.nantube.data.ChannelSubscriptions
import com.nan.nantube.data.SearchResult
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class Subscriber(
    private val context: Context,
    private val scope: CoroutineScope,
    private val account: Account?,
    private val effect: TapEffectState
) {
    var busy by mutableStateOf(false)
        private set

    fun set(channel: SearchResult.Channel, subscribe: Boolean) {
        if (account == null) return toast(tr(TextKey.PleaseLogInToSubscribeToThe))
        if (busy) return
        busy = true
        scope.launch {
            try {
                ChannelSubscriptions.set(account, channel, subscribe)
                if (subscribe) effect.play()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(e.shortMessage ?: tr(TextKey.RegistrationStatusCannotBeChanged))
            } finally {
                busy = false
            }
        }
    }

    private fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

@Composable
internal fun rememberSubscriber(account: Account?, effect: TapEffectState): Subscriber {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(account?.id, effect) { Subscriber(context, scope, account, effect) }
}
