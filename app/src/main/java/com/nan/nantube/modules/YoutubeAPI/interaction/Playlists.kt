package com.nan.nantube.data

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import org.json.JSONArray
import org.json.JSONObject

data class PlaylistOption(
    val id: String,
    val title: String,
    val privacy: String?,
    val saved: Boolean,
    val cover: String? = null
) {
    val privacyLabel: String?
        get() = when (privacy?.uppercase()) {
            "PRIVATE" -> tr(TextKey.Private)
            "PUBLIC" -> tr(TextKey.Public)
            "UNLISTED" -> tr(TextKey.NotPublic)
            else -> privacy
        }
}

object PlaylistRepository {
    const val WATCH_LATER = "WL"

    const val LIKED = "LL"

    const val SOUNDS = "SE"

    suspend fun options(account: Account?, videoId: String): List<PlaylistOption> {
        val all = rawOptions(account, videoId)
        val sounds = all.firstOrNull { isSoundsList(it) } ?: PlaylistOption(SOUNDS, tr(TextKey.Sound), "PRIVATE", false)
        val rest = all.filterNot { isSoundsList(it) }
        val watchLater = rest.firstOrNull()?.takeIf { it.id == WATCH_LATER }
        return if (watchLater != null) listOf(watchLater, sounds) + rest.drop(1) else listOf(sounds) + rest
    }

    private fun isSoundsList(option: PlaylistOption): Boolean =
        option.id == SOUNDS || option.title.trim().equals("Âm thanh", ignoreCase = true)

    private suspend fun rawOptions(account: Account?, videoId: String): List<PlaylistOption> {
        requireNotNull(account) { tr(TextKey.PleaseLogInToSaveVideos) }
        val withFlag = JSONObject()
            .put("videoIds", JSONArray().put(videoId))
            .put("excludeWatchLater", false)
        val plain = JSONObject().put("videoIds", JSONArray().put(videoId))
        val first = try {
            parseOptions(InnerTube.callAny("playlist/get_add_to_playlist", withFlag, account))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: AuthRejected) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (first.isNotEmpty()) return first
        return parseOptions(InnerTube.callAny("playlist/get_add_to_playlist", plain, account))
    }

    suspend fun addToWatchLater(account: Account?, videoId: String) {
        val all = options(account, videoId)
        val watchLater = all.firstOrNull { it.id == WATCH_LATER } ?: all.firstOrNull()
        if (watchLater?.saved == true) return
        add(account, watchLater?.id ?: WATCH_LATER, videoId)
    }

    suspend fun add(account: Account?, playlistId: String, videoId: String) =
        edit(
            account, playlistId,
            JSONObject().put("action", "ACTION_ADD_VIDEO").put("addedVideoId", videoId)
        )

    suspend fun unlike(account: Account?, videoId: String) {
        requireNotNull(account) { tr(TextKey.PleaseLogInToUnlikeVideos) }
        try {
            val body = JSONObject().put("target", JSONObject().put("videoId", videoId))
            val json = InnerTube.callAny("like/removelike", body, account)
            json.optJSONObject("error")?.let { error(it.optString("message").ifBlank { tr(TextKey.YoutubeCannotUnlikeVideos) }) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            remove(account, LIKED, videoId)
        }
    }

    suspend fun remove(account: Account?, playlistId: String, videoId: String) =
        edit(
            account, playlistId,
            JSONObject().put("action", "ACTION_REMOVE_VIDEO_BY_VIDEO_ID").put("removedVideoId", videoId)
        )

    private suspend fun edit(account: Account?, playlistId: String, action: JSONObject) {
        requireNotNull(account) { tr(TextKey.PleaseLogInToSaveVideos) }
        val body = JSONObject().put("playlistId", playlistId).put("actions", JSONArray().put(action))
        val json = InnerTube.callAny("browse/edit_playlist", body, account)
        val status = json.optString("status")
        if (status.isNotBlank() && status != "STATUS_SUCCEEDED") {
            throw Exception(tr(TextKey.YoutubeFailsToUpdatePlaylists))
        }
    }

    private fun parseOptions(root: JSONObject): List<PlaylistOption> {
        val out = LinkedHashMap<String, PlaylistOption>()
        for (r in findAllKeys(root, "playlistAddToOptionRenderer")) {
            val id = r.optString("playlistId")
            val title = ytText(r.opt("title"))
            if (id.isBlank() || title == null) continue
            out[id] = PlaylistOption(
                id, title,
                r.optString("privacy").ifBlank { null },
                r.optString("containsSelectedVideos") == "ALL"
            )
        }
        if (out.isEmpty()) {
            for (vm in findAllKeys(root, "listItemViewModel")) {
                val id = findKey(vm, "playlistEditEndpoint")?.optString("playlistId").orEmpty()
                val title = ytText(vm.opt("title"))
                if (id.isBlank() || title == null) continue
                out[id] = PlaylistOption(id, title, ytText(vm.opt("subtitle")), isToggled(vm))
            }
        }
        return out.values.toList()
    }

    private fun isToggled(node: Any?): Boolean {
        when (node) {
            is JSONObject -> {
                if (node.optBoolean("isToggled", false)) return true
                val keys = node.keys()
                while (keys.hasNext()) if (isToggled(node.opt(keys.next()))) return true
            }
            is JSONArray -> for (i in 0 until node.length()) if (isToggled(node.opt(i))) return true
        }
        return false
    }
}
