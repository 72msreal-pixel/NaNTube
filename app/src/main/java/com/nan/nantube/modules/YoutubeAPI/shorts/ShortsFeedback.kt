package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import org.json.JSONArray
import org.json.JSONObject

object ShortsFeedback {
    enum class Kind { NOT_INTERESTED, DONT_RECOMMEND_CHANNEL }

    suspend fun send(account: Account?, video: VideoItem, kind: Kind) {
        checkNotNull(account) { tr(TextKey.LoginRequired) }
        val root = InnerTube.mtReelDetails(video.id, video.reelParams)
        val tokens = menuTokens(root)
        val token = tokens.getOrNull(kind.ordinal)
            ?: error(tr(TextKey.YoutubeDoesnTOfferThisActionFor))
        val code = InnerTube.mtFeedback(account, token)
        if (code !in 200..299) error(tr(TextKey.YoutubeRejectedThisActionHttp0, code))
    }

    private fun menuTokens(root: JSONObject): List<String> {
        val items = root.optJSONObject("overlay")?.optJSONObject("reelPlayerOverlayRenderer")
            ?.optJSONObject("menu")?.optJSONObject("menuRenderer")?.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until items.length()) {
            tokenOf(items.optJSONObject(i)?.optJSONObject("menuServiceItemRenderer"))?.let { out.add(it) }
        }
        return out
    }

    private fun tokenOf(item: JSONObject?): String? {
        item ?: return null
        item.optJSONObject("serviceEndpoint")?.optJSONObject("feedbackEndpoint")?.optString("feedbackToken")
            ?.takeIf { it.isNotBlank() }?.let { return it }
        return first(item.optJSONObject("command"))
    }

    private fun first(node: Any?): String? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("feedbackEndpoint")?.optString("feedbackToken")?.takeIf { it.isNotBlank() }?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) first(node.opt(keys.next()))?.let { return it }
            }
            is JSONArray -> for (i in 0 until node.length()) first(node.opt(i))?.let { return it }
        }
        return null
    }
}
