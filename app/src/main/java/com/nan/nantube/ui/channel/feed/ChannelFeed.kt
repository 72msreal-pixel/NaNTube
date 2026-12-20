package com.nan.nantube.ui.channel.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nan.nantube.data.ChannelPage
import com.nan.nantube.data.ChannelRepository
import com.nan.nantube.data.HistoryChip
import com.nan.nantube.data.Paged
import com.nan.nantube.data.VideoItem
import com.nan.nantube.ui.PagedFeed

internal class ChannelFeed(
    private val params: String,
    emptyMessage: String? = null,
    private val paramsOf: (ChannelPage) -> String? = { null },
    private val available: (ChannelPage) -> Boolean = { true }
) {
    var chips by mutableStateOf<List<HistoryChip>>(emptyList())
        private set
    var sortTitle by mutableStateOf<String?>(null)
        private set
    private var picked by mutableIntStateOf(-1)
    private var sorted by mutableIntStateOf(0)
    val selected: Int get() = if (picked < 0) sorted else picked
    private var channel: ChannelPage? = null

    val paged = PagedFeed<VideoItem>(
        first = { _, token -> fetch(token.ifEmpty { null }) },
        more = { _, token -> fetch(token) },
        keyOf = { it.id },
        emptyMessage = emptyMessage
    )

    fun open(page: ChannelPage) {
        channel = page
        load()
    }

    fun select(index: Int) {
        picked = index
        load()
    }

    private fun load() = paged.load(null, chips.getOrNull(picked)?.token.orEmpty())

    private suspend fun fetch(token: String?): Paged<VideoItem> {
        val owner = checkNotNull(channel)
        if (!available(owner)) return Paged(emptyList(), null)
        val tabParams = paramsOf(owner) ?: params
        if (tabParams.isEmpty() && token == null) return Paged(emptyList(), null)
        val page = ChannelRepository.tab(owner, tabParams, token)
        if (token == null) {
            chips = page.chips
            sortTitle = page.sortTitle
            sorted = page.sorted
        }
        return Paged(page.items, page.continuation)
    }
}
