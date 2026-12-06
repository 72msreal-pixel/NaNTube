package com.nan.nantube.data.storage

import com.nan.nantube.data.VideoItem
import org.json.JSONObject

internal object VideoJson {
    fun encode(v: VideoItem) = JSONObject()
        .put("id", v.id).put("title", v.title).put("short", v.isShort)
        .put("reelParams", v.reelParams).put("reelPlayerParams", v.reelPlayerParams)
        .put("channel", v.channel ?: JSONObject.NULL).put("duration", v.duration ?: JSONObject.NULL)
        .put("views", v.views ?: JSONObject.NULL).put("avatar", v.avatar ?: JSONObject.NULL)
        .put("music", v.music).put("channelId", v.channelId ?: JSONObject.NULL)
        .put("published", v.published ?: JSONObject.NULL).put("upcoming", v.upcoming ?: JSONObject.NULL)
        .put("live", v.live).put("artUrl", v.artUrl ?: JSONObject.NULL)
        .put("progress", v.progress.toDouble())

    private fun JSONObject.text(k: String): String? = optString(k).takeIf { it.isNotBlank() && it != "null" }

    fun decode(o: JSONObject?): VideoItem? {
        o ?: return null
        val id = o.text("id") ?: return null
        val title = o.text("title") ?: return null
        return VideoItem(
            id = id, title = title, channel = o.text("channel"), duration = o.text("duration"), views = o.text("views"), isShort = o.optBoolean("short"),
            progress = o.optDouble("progress", 0.0).toFloat(), avatar = o.text("avatar"), music = o.optBoolean("music"),
            channelId = o.text("channelId"), published = o.text("published"), upcoming = o.text("upcoming"),
            live = o.optBoolean("live"), artUrl = o.text("artUrl"),
            reelParams = o.text("reelParams"), reelPlayerParams = o.text("reelPlayerParams")
        )
    }
}
