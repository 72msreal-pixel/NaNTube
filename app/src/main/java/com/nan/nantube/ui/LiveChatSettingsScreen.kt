package com.nan.nantube.ui

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.nan.nantube.data.AccountStore
import com.nan.nantube.data.LiveChatPrefs

@Composable
fun LiveChatSettingsScreen(onBack: () -> Unit) {
    LaunchedEffect(AccountStore.selected?.id) { LiveChatPrefs.bind(AccountStore.selected) }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        YtSettingsTopBar(tr(TextKey.LiveChat), onBack)
        YtSwitchRow(tr(TextKey.PinMessage), tr(TextKey.ShowPinnedMessagesAtTheTopOf), LiveChatPrefs.showPinned, LiveChatPrefs::updatePinned)
        YtSwitchRow(tr(TextKey.SurveyTable), tr(TextKey.ShowPollsInChatBox), LiveChatPrefs.showPoll, LiveChatPrefs::updatePoll)
        YtSwitchRow(tr(TextKey.XpAndLeaderboards), tr(TextKey.ShowYourXpScoreAndFanRankings), LiveChatPrefs.showXp, LiveChatPrefs::updateXp)
    }
}
