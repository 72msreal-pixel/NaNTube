package com.nan.nantube.data

class ChannelPage(
    val id: String,
    val name: String,
    val handle: String?,
    val stats: String?,
    val avatar: String?,
    val banner: String?,
    val description: String?,
    val linkSummary: String?,
    val verified: Boolean,
    val shelves: List<ChannelShelf>,
    val aboutToken: String?,
    val tabs: Set<String>,
    val tabParams: Map<String, String> = emptyMap(),
    val live: Boolean = false
) {
    val postsParams: String? get() = tabParams["posts"] ?: tabParams["community"]
    val hasPosts: Boolean get() = tabs.isEmpty() || "posts" in tabs || "community" in tabs
    val hasPlaylists: Boolean get() = tabs.isEmpty() || "playlists" in tabs
    val programParams: String? get() = tabParams["shows"] ?: tabParams["podcasts"]
        ?: tabParams.entries.firstOrNull { it.key !in KNOWN_TABS }?.value
    val hasLive: Boolean get() = "streams" in tabs
    val hasPrograms: Boolean get() = tabs.any { it in PROGRAM_TABS }
    val url: String get() = "https://www.youtube.com/channel/$id"
}

private val PROGRAM_TABS = setOf("shows", "podcasts")

private val KNOWN_TABS = setOf(
    "featured", "home", "videos", "shorts", "streams", "live", "playlists", "community", "posts",
    "about", "search", "store", "releases", "courses", "channels", "membership", "join"
)

enum class ShelfLayout { FEATURED, CAROUSEL, LIST, SHORTS }

class ChannelShelf(val title: String?, val videos: List<VideoItem>, val layout: ShelfLayout)

class ChannelLink(val title: String, val text: String, val url: String, val icon: String?)

class ChannelAbout(
    val description: String?,
    val links: List<ChannelLink>,
    val url: String?,
    val country: String?,
    val joined: String?,
    val views: String?
)

class ChannelTabPage(
    val items: List<VideoItem>,
    val continuation: String?,
    val chips: List<HistoryChip>,
    val sortTitle: String?,
    val sorted: Int
)
