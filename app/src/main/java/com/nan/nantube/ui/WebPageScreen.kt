package com.nan.nantube.ui

import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

internal fun WebView.useBrowserProfile() {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.userAgentString = WebSettings.getDefaultUserAgent(context).replace("; wv", "")
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
}

@Composable
fun WebPageScreen(title: String, url: String, onBack: () -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    BottomBarState.HideWhileShown()
    BackHandler {
        val w = web
        if (w != null && w.canGoBack()) w.goBack() else onBack()
    }
    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(title, onBack)
        AndroidView(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(-1, -1)
                    useBrowserProfile()
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme != "https"
                    }
                    web = this
                    loadUrl(url)
                }
            },
            onRelease = {
                it.stopLoading()
                it.destroy()
                if (web === it) web = null
            }
        )
    }
}
