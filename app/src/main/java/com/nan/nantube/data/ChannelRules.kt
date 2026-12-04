package com.nan.nantube.data

import org.json.JSONObject

data class ChannelRules(
    val message: String?,
    val rules: List<String>,
    val ownerName: String? = null,
    val ownerHandle: String? = null,
    val ownerAvatar: String? = null
)

/**
 * Reads `channelGuidelinesBottomSheetModel.data` from an ANDROID-client comments page:
 * `welcomeMessage.content`, `channelGuidelines[].content` and the channel owner fields.
 */
object ChannelRulesParser {
    fun find(root: JSONObject): ChannelRules? {
        for (model in findAllKeys(root, "channelGuidelinesBottomSheetModel")) {
            val data = model.optJSONObject("data") ?: continue
            val list = data.optJSONArray("channelGuidelines") ?: continue
            val rules = (0 until list.length()).mapNotNull { content(list.opt(it)) }
            if (rules.isEmpty()) continue
            return ChannelRules(
                message = content(data.opt("welcomeMessage")),
                rules = rules,
                ownerName = clean(data.optString("channelOwnerDisplayName")),
                ownerHandle = clean(data.optString("channelOwnerDisplayHandle")),
                ownerAvatar = clean(data.optString("channelOwnerAvatarUrl"))
            )
        }
        return null
    }

    private fun clean(text: String?): String? = text?.trim()?.takeIf { it.isNotEmpty() }

    private fun content(node: Any?): String? = when (node) {
        is JSONObject -> clean(node.optString("content"))
        is String -> clean(node)
        else -> null
    }
}
