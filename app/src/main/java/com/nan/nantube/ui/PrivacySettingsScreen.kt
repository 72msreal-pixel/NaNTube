package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.PrivacyPrefs
import com.nan.nantube.data.SavedComments
import com.nan.nantube.data.SearchHistory
import com.nan.nantube.data.ShortsSeen
import com.nan.nantube.data.WatchPositions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class ClearItem(val title: String, val message: String, val run: suspend () -> Unit)

private class WebLink(val title: String, val subtitle: String, val url: String)

private val webLinks get() = listOf(
    WebLink(tr(TextKey.YoutubePrivacySettings), tr(TextKey.ManageWhoCanSeeYourSubscriptionsAnd), "https://www.youtube.com/account_privacy"),
    WebLink(tr(TextKey.DataAndPrivacy), tr(TextKey.CheckTheDataYourGoogleAccountIs), "https://myaccount.google.com/data-and-privacy")
)

@Composable
fun PrivacySettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = AccountStore.selected
    var web by remember { mutableStateOf<WebLink?>(null) }
    var pending by remember { mutableStateOf<ClearItem?>(null) }

    web?.let {
        WebPageScreen(it.title, googleUrl(it.url)) { web = null }
        return
    }
    BackHandler(onBack = onBack)

    val clearItems = listOfNotNull(
        ClearItem(tr(TextKey.DeleteSearchLogsOnTheDevice), tr(TextKey.KeywordsSearchedOnThisDeviceWillBe)) {
            SearchHistory.clear(context, account?.id)
        },
        account?.let {
            ClearItem(tr(TextKey.DeleteYourAccountSSearchLog), tr(TextKey.YoutubeSearchLogsIn0WillBe, it.email ?: tr(TextKey.ThisAccount))) {
                SearchHistory.clearAccount(it)
            }
        },
        ClearItem(tr(TextKey.DeleteUnfinishedViewingPosition), tr(TextKey.TheVideoWillPlayBackFromThe)) {
            WatchPositions.clear(context, account)
        },
        ClearItem(tr(TextKey.DeleteTheListOfViewedShorts), tr(TextKey.ViewedShortsMayReappearInTheFeed)) {
            ShortsSeen.clear()
        },
        ClearItem(tr(TextKey.DeleteSavedComments), tr(TextKey.AllCommentsYouHaveSavedWillBe)) {
            SavedComments.clear(account)
        }
    )

    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(tr(TextKey.Privacy), onBack)
        Column(Modifier.verticalScroll(rememberScrollState())) {
            YtSwitchRow(
                title = tr(TextKey.IncognitoMode),
                subtitle = tr(TextKey.EnteringIncognitoModeWillNotSaveYour),
                checked = PrivacyPrefs.incognito,
                onCheckedChange = PrivacyPrefs::updateIncognito
            )
            YtSectionDivider()
            YtSectionHeader(tr(TextKey.DeleteData))
            clearItems.forEach { item -> YtClickRow(item.title, item.message) { pending = item } }
            YtSectionDivider()
            YtSectionHeader(tr(TextKey.ManagementOnYoutube))
            webLinks.forEach { link -> YtClickRow(link.title, link.subtitle) { web = link } }
        }
    }

    pending?.let { item ->
        ConfirmDialog(
            title = item.title,
            message = item.message,
            confirm = tr(TextKey.Erase),
            onCancel = { pending = null }
        ) {
            pending = null
            scope.launch {
                val done = runCatching { withContext(Dispatchers.IO) { item.run() } }.isSuccess
                Toast.makeText(context, if (done) tr(TextKey.Deleted) else tr(TextKey.CannotBeDeleted), Toast.LENGTH_SHORT).show()
            }
        }
    }
}
